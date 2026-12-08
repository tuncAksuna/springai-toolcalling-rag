package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.config.InjectionClassifier;
import com.tuncode.springai.application.config.PromptTokenEstimator;
import com.tuncode.springai.application.config.ToolResultPolicy;
import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition.ToolRule;
import com.tuncode.springai.application.model.enums.EnumToolResultViolation;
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
import java.text.Normalizer;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Validates a serialized tool result before it reaches the ToolCallingManager.
 * All checks are deterministic except the optional injection classifier, which runs last.
 */
@Slf4j
@Component
public class ToolResultGuardrail {

    private final ToolResultPolicyDefinition policy;
    private final PromptTokenEstimator tokenEstimator;
    private final Map<String, ToolResultSchemaValidator> validators;
    private final List<Pattern> suspiciousPatterns;
    private final JsonMapper strictMapper;
    private final InjectionClassifier injectionClassifier;

    public ToolResultGuardrail(ToolResultPolicy toolResultPolicy,
                               PromptTokenEstimator tokenEstimator,
                               List<ToolResultSchemaValidator> schemaValidators,
                               InjectionClassifier injectionClassifier) {
        this.injectionClassifier = injectionClassifier;
        this.policy = toolResultPolicy.getDefinition();
        this.tokenEstimator = tokenEstimator;
        this.validators = schemaValidators.stream()
                .collect(Collectors.toUnmodifiableMap(ToolResultSchemaValidator::toolName, Function.identity()));
        policy.tools().forEach((tool, rule) -> {
            ToolResultSchemaValidator validator = validators.get(tool);
            if (validator == null) throw new IllegalStateException("No result schema validator for tool: " + tool);
            validator.verifyPolicy(rule);
        });
        this.suspiciousPatterns = policy.suspiciousInstructionPatterns().stream()
                .map(regex -> Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                        | Pattern.UNICODE_CHARACTER_CLASS))
                .toList();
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

    public Approved approve(String toolName, String result, String evidenceId, ExecutionBudget budget) {
        EnumToolResultViolation violation;
        try {
            return check(toolName, result, evidenceId, budget);
        } catch (ExecutionBudgetExceededException exception) {
            throw exception; // the classifier call ran out of budget: not a content violation
        } catch (ToolResultRejectedException exception) {
            violation = exception.getViolation();
        } catch (RuntimeException exception) {
            violation = EnumToolResultViolation.INVALID_TOOL_RESULT_SCHEMA; // fail-closed on an unexpected error
            log.error("Tool result validation error: {}", exception.getClass().getSimpleName());
        }
        throw budget.rejectToolResult(violation); // sticky: later model and tool calls are blocked
    }

    // The order matters: cheap size checks run before parsing.
    private Approved check(String toolName, String result, String evidenceId, ExecutionBudget budget) {
        ToolRule rule = policy.tools().get(toolName);
        if (rule == null) throw reject(EnumToolResultViolation.TOOL_RESULT_POLICY_MISSING);

        if (result == null || result.isBlank()) throw reject(EnumToolResultViolation.EMPTY_TOOL_RESULT);

        // A String never has fewer UTF-8 bytes than chars, so a huge result is rejected without being encoded.
        if (result.length() > rule.maxResultBytes()) throw reject(EnumToolResultViolation.TOOL_RESULT_TOO_LARGE);
        checkBytes(result, rule);

        JsonNode root = parse(result);
        // Checked before the schema so that a restricted field is reported as such, not as "unexpected field".
        checkRestrictedFields(root, rule);
        validators.get(toolName).validate(root, rule);
        if (rule.scanUntrustedText()) checkUntrustedText(root);

        maskText(root); // from here on the tree is the effective, provider-facing copy
        String data = strictMapper.writeValueAsString(root);
        ObjectNode envelope = strictMapper.createObjectNode();
        envelope.put("evidenceId", evidenceId);
        envelope.set("data", root);
        String payload = strictMapper.writeValueAsString(envelope);

        // The limits apply to what is really sent, envelope included. Parsing again enforces depth and length.
        checkBytes(payload, rule);
        parse(payload);
        // Size estimate only. It is not recorded as consumed model tokens (ModelBudgetAdvisor does the accounting).
        if (tokenEstimator.estimateText(payload) > rule.maxResultTokens())
            throw reject(EnumToolResultViolation.TOOL_RESULT_TOKEN_LIMIT_EXCEEDED);

        // Last, because it costs a model call. Only the configured fields, already masked, are sent.
        if (!rule.classifiedTextFields().isEmpty()) classifyUntrustedText(root, rule, budget);
        return new Approved(data, payload);
    }

    private void checkBytes(String value, ToolRule rule) {
        if (value.getBytes(StandardCharsets.UTF_8).length > rule.maxResultBytes()) {
            throw reject(EnumToolResultViolation.TOOL_RESULT_TOO_LARGE);
        }
    }

    private void classifyUntrustedText(JsonNode root, ToolRule rule, ExecutionBudget budget) {
        List<String> texts = new ArrayList<>();
        collectText(root, rule.classifiedTextFields(), texts);
        if (texts.isEmpty()) return;

        boolean injection;
        try {
            injection = injectionClassifier.isInjection(texts, budget);
        } catch (ExecutionBudgetExceededException exception) {
            throw exception;
        } catch (RuntimeException exception) { // fail-closed; the message may quote the content: do not log it
            log.error("Injection classification failed: {}", exception.getClass().getSimpleName());
            throw reject(EnumToolResultViolation.INJECTION_CLASSIFIER_FAILED);
        }
        if (injection) throw reject(EnumToolResultViolation.SUSPICIOUS_TOOL_RESULT_CONTENT);
    }

    private void collectText(JsonNode node, Set<String> fields, List<String> texts) {
        if (node.isObject()) {
            for (var property : node.properties()) {
                if (fields.contains(property.getKey()) && property.getValue().isString()) {
                    texts.add(property.getValue().stringValue());
                }
            }
        }
        for (JsonNode child : node) {
            collectText(child, fields, texts);
        }
    }

    // Masks every String value in place: hidden characters are removed first so they cannot split an identifier.
    private void maskText(JsonNode node) {
        if (node instanceof ObjectNode object) {
            for (var property : List.copyOf(object.properties())) {
                if (property.getValue().isString()) {
                    object.put(property.getKey(), PiiMasker.mask(
                            Normalizer.normalize(property.getValue().stringValue(), Normalizer.Form.NFKC)
                                    .replaceAll("\\p{Cf}", "")));
                }
            }
        }
        for (JsonNode child : node) {
            maskText(child);
        }
    }

    /**
     * Result of an approval: the data kept as evidence and the exact tool message the model receives.
     */
    public record Approved(String data, String modelPayload) {
        @Override
        public String toString() {
            return "Approved[redacted]";
        }
    }

    private JsonNode parse(String result) {
        try {
            return strictMapper.readTree(result);
        } catch (RuntimeException exception) { // the parser message may quote the content: drop it
            throw reject(EnumToolResultViolation.INVALID_TOOL_RESULT_JSON);
        }
    }

    private void checkRestrictedFields(JsonNode node, ToolRule rule) {
        if (node.isObject()) {
            for (var property : node.properties()) {
                String name = canonical(property.getKey());
                if (rule.restrictedFields().stream().anyMatch(field -> canonical(field).equals(name))) {
                    throw reject(EnumToolResultViolation.RESTRICTED_TOOL_RESULT_FIELD);
                }
            }
        }
        for (JsonNode child : node) {
            checkRestrictedFields(child, rule);
        }
    }

    // Inspects String values only, never field names.
    private void checkUntrustedText(JsonNode node) {
        if (node.isString()) {
            String text = Normalizer.normalize(node.stringValue(), Normalizer.Form.NFKC)
                    .replaceAll("\\p{Cf}", "") // zero-width characters
                    .replace('İ', 'i')
                    .replaceAll("(?U)\\s+", " ");
            if (suspiciousPatterns.stream().anyMatch(pattern -> pattern.matcher(text).find())) {
                throw reject(EnumToolResultViolation.SUSPICIOUS_TOOL_RESULT_CONTENT);
            }
        }
        for (JsonNode child : node) {
            checkUntrustedText(child);
        }
    }

    private static String canonical(String fieldName) {
        return fieldName.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private static ToolResultRejectedException reject(EnumToolResultViolation violation) {
        return new ToolResultRejectedException(violation);
    }
}
