package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.config.*;
import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.InjectionScan;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition.ToolRule;
import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumInjectionSource;
import com.tuncode.springai.application.model.enums.EnumScreeningStatus;
import com.tuncode.springai.application.model.enums.EnumToolResultViolation;
import com.tuncode.springai.application.util.JsonTreeText;
import com.tuncode.springai.application.util.SecurityEventLogger;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Validates a serialized tool result before it reaches the ToolCallingManager (indirect injection boundary).
 * All checks are deterministic except the injection classifier, which runs last on the masked effective payload.
 */
@Slf4j
@Component
public class ToolResultGuardrail {

    private final ToolResultPolicyDefinition policy;
    private final PromptTokenEstimator tokenEstimator;
    private final Map<String, ToolResultSchemaValidator> validators;
    private final JsonMapper strictMapper;
    private final InjectionClassifier injectionClassifier;
    private final PromptInjectionDetector detector;
    private final String injectionPolicyVersion;

    public ToolResultGuardrail(ToolResultPolicy toolResultPolicy,
                               PromptTokenEstimator tokenEstimator,
                               List<ToolResultSchemaValidator> schemaValidators,
                               InjectionClassifier injectionClassifier,
                               PromptInjectionDetector detector,
                               PromptInjectionPolicy injectionPolicy) {
        this.injectionClassifier = injectionClassifier;
        this.detector = detector;
        this.injectionPolicyVersion = injectionPolicy.getDefinition().version();
        this.policy = toolResultPolicy.getDefinition();
        this.tokenEstimator = tokenEstimator;
        this.validators = schemaValidators.stream()
                .collect(Collectors.toUnmodifiableMap(ToolResultSchemaValidator::toolName, Function.identity()));
        policy.tools().forEach((tool, rule) -> {
            ToolResultSchemaValidator validator = validators.get(tool);
            if (validator == null) throw new IllegalStateException("No result schema validator for tool: " + tool);
            validator.verifyPolicy(rule);
        });
        this.strictMapper = JsonMapper.builder(JsonFactory.builder()
                        .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                        .streamReadConstraints(StreamReadConstraints.builder()
                                .maxNestingDepth(policy.maxNestingDepth())
                                .maxStringLength(policy.maxStringLength())
                                .build())
                        .build())
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
    }

    public String policyVersion() {
        return policy.version();
    }

    public String injectionPolicyVersion() {
        return injectionPolicyVersion;
    }

    public Approved approve(String toolName, String result, String evidenceId, ExecutionBudget budget) {
        long start = System.nanoTime();
        EnumToolResultViolation violation;
        try {
            Approved approved = check(toolName, result, evidenceId, budget, start);
            logEvent(budget, toolName, "TOOL_RESULT_APPROVAL", null, "ALLOW", start, approved.screening().name());
            return approved;
        } catch (ExecutionBudgetExceededException exception) {
            throw exception; // the classifier call ran out of budget: not a content violation
        } catch (ToolResultRejectedException exception) {
            violation = exception.getViolation();
        } catch (RuntimeException exception) {
            violation = EnumToolResultViolation.INVALID_TOOL_RESULT_SCHEMA; // fail-closed on an unexpected error
            log.error("Tool result validation error: {}", exception.getClass().getSimpleName());
        }
        logEvent(budget, toolName, "TOOL_RESULT_APPROVAL", null, "DENY", start, violation.name());
        throw budget.rejectToolResult(violation); // sticky: later model and tool calls are blocked
    }

    // Order: raw size, strict JSON, restricted fields, schema, raw scan, masking, effective scan, size/tokens, classifier.
    // A scan finding quarantines only its record when the policy allows it; everything else rejects the whole result.
    private Approved check(String toolName, String result, String evidenceId, ExecutionBudget budget, long start) {
        ToolRule rule = policy.tools().get(toolName);
        if (rule == null) throw reject(EnumToolResultViolation.TOOL_RESULT_POLICY_MISSING);

        if (result == null || result.isBlank()) throw reject(EnumToolResultViolation.EMPTY_TOOL_RESULT);

        // A String never has fewer UTF-8 bytes than chars, so a huge result is rejected without being encoded.
        if (result.length() > rule.maxResultBytes()) throw reject(EnumToolResultViolation.TOOL_RESULT_TOO_LARGE);
        checkBytes(result, rule);

        JsonNode root = parse(result);
        // Checked before the schema so that a restricted field is reported as such, not as "unexpected field".
        if (JsonTreeText.hasField(root, rule.restrictedFields()))
            throw reject(EnumToolResultViolation.RESTRICTED_TOOL_RESULT_FIELD);
        validators.get(toolName).validate(root, rule);
        RecordQuarantine quarantine = RecordQuarantine.of(root, rule);
        if (rule.scanUntrustedText()) screen(root, quarantine, toolName, budget, "TOOL_RESULT_RAW_SCREEN", start);

        // From here on the tree is the effective, provider-facing copy; it is screened again after masking.
        JsonTreeText.transformStrings(root, PiiMasker::maskEffective);
        if (rule.scanUntrustedText()) screen(root, quarantine, toolName, budget, "TOOL_RESULT_EFFECTIVE_SCREEN", start);

        // The limits apply to what is really sent, envelope included.
        String payload = envelope(root, evidenceId, rule);
        // Size estimate only. It is not recorded as consumed model tokens (ModelBudgetAdvisor does the accounting).
        if (tokenEstimator.estimateText(payload) > rule.maxResultTokens())
            throw reject(EnumToolResultViolation.TOOL_RESULT_TOKEN_LIMIT_EXCEEDED);

        // Last, because it costs a model call. Only the configured text fields of the remaining records are sent.
        EnumScreeningStatus screening;
        if (!rule.scanUntrustedText()) screening = EnumScreeningStatus.NOT_CONFIGURED;
        else if (rule.classifiedTextFields().isEmpty()) screening = EnumScreeningStatus.DETERMINISTIC_PASSED;
        else screening = classifyUntrustedText(root, quarantine, rule, toolName, budget, start)
                    ? EnumScreeningStatus.DETERMINISTIC_AND_SEMANTIC_PASSED : EnumScreeningStatus.DETERMINISTIC_PASSED;

        if (quarantine.count() > 0) {
            log.warn("Tool result records quarantined. Execution: {}, Tool: {}, Count: {}",
                    budget.getExecutionId(), toolName, quarantine.count());
            payload = envelope(root, evidenceId, rule); // the classifier may have removed records since
        }
        return new Approved(strictMapper.writeValueAsString(root), payload, screening, quarantine.count());
    }

    // Parsing the payload again enforces depth and string length on what is really sent.
    private String envelope(JsonNode root, String evidenceId, ToolRule rule) {
        ObjectNode envelope = strictMapper.createObjectNode();
        envelope.put("evidenceId", evidenceId);
        envelope.set("data", root);
        String payload = strictMapper.writeValueAsString(envelope);
        checkBytes(payload, rule);
        parse(payload);
        return payload;
    }

    // Every String value is screened (field names, numbers and booleans are validated by the schema instead).
    private void screen(JsonNode root, RecordQuarantine quarantine, String toolName, ExecutionBudget budget,
                        String stage, long start) {
        Set<EnumInjectionCategory> categories = scan(quarantine.outsideRecords(root));
        if (!categories.isEmpty()) {
            logEvent(budget, toolName, stage, categories, "DETECTED", start,
                    EnumToolResultViolation.SUSPICIOUS_TOOL_RESULT_CONTENT.name());
            throw reject(EnumToolResultViolation.SUSPICIOUS_TOOL_RESULT_CONTENT);
        }
        List<JsonNode> records = quarantine.records();
        Set<Integer> flagged = new TreeSet<>();
        for (int index = 0; index < records.size(); index++) {
            Set<EnumInjectionCategory> found = scan(records.get(index));
            if (found.isEmpty()) continue;
            flagged.add(index);
            categories.addAll(found);
        }
        quarantineRecords(quarantine, flagged, categories, toolName, budget, stage, start);
    }

    private Set<EnumInjectionCategory> scan(JsonNode node) {
        Set<EnumInjectionCategory> categories = EnumSet.noneOf(EnumInjectionCategory.class);
        for (String text : JsonTreeText.strings(node)) {
            InjectionScan scan = detector.scan(text, EnumInjectionSource.TOOL_RESULT);
            categories.addAll(scan.categories());
        }
        return categories;
    }

    private void quarantineRecords(RecordQuarantine quarantine, Set<Integer> flagged,
                                   Collection<EnumInjectionCategory> categories, String toolName,
                                   ExecutionBudget budget, String stage, long start) {
        if (flagged.isEmpty()) return;
        try {
            quarantine.quarantine(flagged);
        } catch (ToolResultRejectedException exception) {
            logEvent(budget, toolName, stage, categories, "DETECTED", start, exception.getViolation().name());
            throw exception;
        }
        logEvent(budget, toolName, stage, categories, "QUARANTINE", start, "TOOL_RESULT_RECORD_QUARANTINED");
    }

    // Without quarantine all configured texts are classified together; with it, each text points back to its record.
    private boolean classifyUntrustedText(JsonNode root, RecordQuarantine quarantine, ToolRule rule, String toolName,
                                          ExecutionBudget budget, long start) {
        List<String> texts = new ArrayList<>();
        List<Integer> owners = new ArrayList<>();
        if (quarantine.enabled()) {
            List<JsonNode> records = quarantine.records();
            for (int index = 0; index < records.size(); index++) {
                for (String text : JsonTreeText.stringsOf(records.get(index), rule.classifiedTextFields())) {
                    texts.add(text);
                    owners.add(index);
                }
            }
        } else {
            texts.addAll(JsonTreeText.stringsOf(root, rule.classifiedTextFields()));
        }
        if (texts.isEmpty()) return false;

        Set<Integer> flaggedTexts;
        try {
            flaggedTexts = injectionClassifier.flaggedIndexes(texts, budget);
        } catch (ExecutionBudgetExceededException exception) {
            throw exception;
        } catch (RuntimeException exception) { // fail-closed; the message may quote the content: do not log it
            log.error("Injection classification failed: {}", exception.getClass().getSimpleName());
            throw reject(EnumToolResultViolation.INJECTION_CLASSIFIER_FAILED);
        }
        if (flaggedTexts.isEmpty()) return true;
        if (!quarantine.enabled()) throw reject(EnumToolResultViolation.SUSPICIOUS_TOOL_RESULT_CONTENT);

        Set<Integer> flaggedRecords = new TreeSet<>();
        flaggedTexts.forEach(textIndex -> flaggedRecords.add(owners.get(textIndex)));
        quarantineRecords(quarantine, flaggedRecords, Set.of(), toolName, budget, "TOOL_RESULT_CLASSIFIER", start);
        return true;
    }

    private void checkBytes(String value, ToolRule rule) {
        if (value.getBytes(StandardCharsets.UTF_8).length > rule.maxResultBytes()) {
            throw reject(EnumToolResultViolation.TOOL_RESULT_TOO_LARGE);
        }
    }

    private JsonNode parse(String result) {
        try {
            return strictMapper.readTree(result);
        } catch (RuntimeException exception) { // the parser message may quote the content: drop it
            throw reject(EnumToolResultViolation.INVALID_TOOL_RESULT_JSON);
        }
    }

    private void logEvent(ExecutionBudget budget, String toolName, String stage,
                          Collection<EnumInjectionCategory> categories, String decision, long start, String code) {
        SecurityEventLogger.log(new SecurityEventLogger.Event(budget.getExecutionId(), stage,
                EnumInjectionSource.TOOL_RESULT, toolName, categories,
                policy.version() + "/" + injectionPolicyVersion, decision, SecurityEventLogger.millis(start), code));
    }

    private static ToolResultRejectedException reject(EnumToolResultViolation violation) {
        return new ToolResultRejectedException(violation);
    }

    /**
     * Result of an approval: the data kept as evidence, the exact tool message the model receives, how it was
     * screened and how many records the quarantine removed.
     */
    public record Approved(String data, String modelPayload, EnumScreeningStatus screening, int quarantinedRecords) {
        @Override
        public String toString() {
            return "Approved[redacted, screening=" + screening + ", quarantinedRecords=" + quarantinedRecords + "]";
        }
    }
}
