package com.tuncode.springai.application.service;

import com.tuncode.springai.application.config.OutputPolicy;
import com.tuncode.springai.application.config.ToolResultPolicy;
import com.tuncode.springai.application.exception.OutputRejectedException;
import com.tuncode.springai.application.model.AnswerPlan;
import com.tuncode.springai.application.model.ExecutionEvidence;
import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.model.LawsuitSearchResult;
import com.tuncode.springai.application.model.enums.EnumAnswerType;
import com.tuncode.springai.application.model.enums.EnumDisplayField;
import com.tuncode.springai.application.model.enums.EnumOutputViolation;
import org.springframework.stereotype.Component;
import tools.jackson.core.StreamReadConstraints;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Owns the final response contract: the JSON schema given to the model, the strict parsing of what comes back
 * and the deterministic comparison with the evidence of the current execution.
 * It does not prove that the model chose the right query filters.
 */
@Component
public class GroundednessValidator {

    private static final String SEARCH_TOOL = "search_lawsuits";
    private static final Set<String> ROOT_FIELDS =
            Set.of("answerType", "evidenceId", "records", "totalElements", "hasNext");

    private final OutputPolicy policy;
    private final Set<String> restrictedFields;
    private final Set<String> recordFields;
    private final JsonMapper strictMapper;
    private final String outputSchema;

    public GroundednessValidator(OutputPolicy policy, ToolResultPolicy toolResultPolicy) {
        this.policy = policy;
        this.restrictedFields = toolResultPolicy.getDefinition().tools().get(SEARCH_TOOL).restrictedFields()
                .stream().map(GroundednessValidator::canonical).collect(Collectors.toUnmodifiableSet());
        Set<String> fields = new LinkedHashSet<>();
        fields.add("id");
        policy.getDefinition().allowedDisplayFields().forEach(field -> fields.add(field.getJsonName()));
        this.recordFields = Collections.unmodifiableSet(fields);
        this.strictMapper = JsonMapper.builder(JsonFactory.builder()
                        .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                        .streamReadConstraints(StreamReadConstraints.builder()
                                .maxNestingDepth(4)
                                .maxStringLength(toolResultPolicy.getDefinition().maxStringLength())
                                .build())
                        .build())
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();
        this.outputSchema = buildSchema();
    }

    private static Map<String, Object> object(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties,
                "required", List.copyOf(properties.keySet()), "additionalProperties", false);
    }

    private static String canonical(String fieldName) {
        return fieldName.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private static void require(boolean condition, EnumOutputViolation violation) {
        if (!condition) throw new OutputRejectedException(violation);
    }

    // JSON schema for OpenAI strict structured output. It guides the model; validate() is what enforces.
    public String outputSchema() {
        return outputSchema;
    }

    // the evidence data the renderer is allowed to show for this model response
    //  "modelOutput" = the LLM's output
    // "evidence" = the current data evidence to send to the LLM model for comparing with the LLM model output
    public LawsuitSearchResult validate(String modelOutput, ExecutionEvidence evidence) {
        // COMES FROM LLM: modelOutput is the model's final answer. It is compared with what the model was sent.
        AnswerPlan plan = parse(modelOutput);

        ExecutionEvidence.Entry entry = evidence.find(plan.evidenceId())
                .orElseThrow(() -> new OutputRejectedException(EnumOutputViolation.UNKNOWN_EVIDENCE_REFERENCE));
        require(SEARCH_TOOL.equals(entry.toolName()), EnumOutputViolation.UNKNOWN_EVIDENCE_REFERENCE);
        require(entry.status() == ExecutionEvidence.Status.VERIFIED, EnumOutputViolation.MISSING_EVIDENCE);

        // GOES TO LLM (earlier): this is a copy of the approved result that was sent to the model.
        // The approved (masked) result, i.e. exactly what the model received. Never the raw tool result.
        LawsuitSearchResult result = strictMapper.readValue(entry.result(), LawsuitSearchResult.class);

        require(plan.totalElements() == result.totalElements(), EnumOutputViolation.INCONSISTENT_RESULT_COUNT);
        require(plan.hasNext() == result.hasNext(), EnumOutputViolation.INCONSISTENT_PAGINATION);

        Map<Long, LawsuitDto> expected = result.content().stream()
                .collect(Collectors.toMap(LawsuitDto::id, Function.identity()));
        Set<Long> seen = new HashSet<>();
        for (LawsuitDto record : plan.records()) {
            require(expected.containsKey(record.id()), EnumOutputViolation.UNKNOWN_RECORD_REFERENCE);
            require(seen.add(record.id()), EnumOutputViolation.DUPLICATE_RECORD_REFERENCE);
            compare(record, expected.get(record.id()));
        }
        require(seen.size() == expected.size(), EnumOutputViolation.INCOMPLETE_OUTPUT);
        require((plan.answerType() == EnumAnswerType.EMPTY_RESULT) == expected.isEmpty(),
                EnumOutputViolation.INCONSISTENT_RESULT_COUNT);
        return result;
    }

    private void compare(LawsuitDto actual, LawsuitDto expected) {
        for (EnumDisplayField field : policy.getDefinition().allowedDisplayFields()) {
            Object a = field.getExtractor().apply(actual);
            Object e = field.getExtractor().apply(expected);
            if (field.isMonetary()) { // compareTo: 7500 and 7500.00 are the same amount
                require(a == null ? e == null : e != null && ((BigDecimal) a).compareTo((BigDecimal) e) == 0,
                        EnumOutputViolation.MONETARY_VALUE_MISMATCH);
            } else {
                require(Objects.equals(a, e), EnumOutputViolation.RECORD_VALUE_MISMATCH);
            }
        }
    }

    // Structure and types are checked on the tree, so that nothing is silently coerced or ignored.
    private AnswerPlan parse(String output) {
        require(output != null && !output.isBlank(), EnumOutputViolation.INVALID_OUTPUT_SCHEMA);
        require(output.length() <= policy.getDefinition().maxOutputCharacters()
                        && output.getBytes(StandardCharsets.UTF_8).length <= policy.getDefinition().maxOutputBytes(),
                EnumOutputViolation.OUTPUT_SIZE_LIMIT_EXCEEDED);

        JsonNode root;
        try {
            root = strictMapper.readTree(output);
        } catch (RuntimeException exception) { // the parser message may quote the content: drop it
            throw new OutputRejectedException(EnumOutputViolation.INVALID_OUTPUT_SCHEMA);
        }
        requireFields(root, ROOT_FIELDS);

        JsonNode type = root.get("answerType");
        EnumAnswerType answerType = policy.getDefinition().allowedResponseTypes().stream()
                .filter(allowed -> type.isString() && allowed.name().equals(type.stringValue()))
                .findFirst()
                .orElseThrow(() -> new OutputRejectedException(EnumOutputViolation.INVALID_OUTPUT_SCHEMA));
        JsonNode evidenceId = root.get("evidenceId");
        require(evidenceId.isString() && !evidenceId.stringValue().isBlank(), EnumOutputViolation.MISSING_EVIDENCE);
        JsonNode total = root.get("totalElements");
        require(total.isIntegralNumber() && total.canConvertToLong()
                        && root.get("hasNext").isBoolean() && root.get("records").isArray(),
                EnumOutputViolation.INVALID_OUTPUT_SCHEMA);

        List<LawsuitDto> records = new ArrayList<>();
        for (JsonNode node : root.get("records")) {
            requireFields(node, recordFields);
            require(node.get("id").isIntegralNumber() && node.get("id").canConvertToLong(),
                    EnumOutputViolation.INVALID_OUTPUT_SCHEMA);
            for (EnumDisplayField field : policy.getDefinition().allowedDisplayFields()) {
                JsonNode value = node.get(field.getJsonName());
                require(value.isNull() || (field.isMonetary() ? value.isNumber() : value.isString()),
                        EnumOutputViolation.INVALID_OUTPUT_SCHEMA);
            }
            records.add(strictMapper.treeToValue(node, LawsuitDto.class));
        }
        return new AnswerPlan(answerType, evidenceId.stringValue(), records,
                total.longValue(), root.get("hasNext").booleanValue());
    }

    private void requireFields(JsonNode node, Set<String> fields) {
        require(node != null && node.isObject(), EnumOutputViolation.INVALID_OUTPUT_SCHEMA);
        for (var property : node.properties()) {
            if (fields.contains(property.getKey())) continue;
            throw new OutputRejectedException(restrictedFields.contains(canonical(property.getKey()))
                    ? EnumOutputViolation.RESTRICTED_OUTPUT_FIELD
                    : EnumOutputViolation.UNSUPPORTED_OUTPUT_CLAIM);
        }
        require(node.size() == fields.size(), EnumOutputViolation.INVALID_OUTPUT_SCHEMA);
    }

    private String buildSchema() {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("id", Map.of("type", "integer"));
        policy.getDefinition().allowedDisplayFields().forEach(field -> record.put(field.getJsonName(),
                Map.of("type", List.of(field.isMonetary() ? "number" : "string", "null"))));

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("answerType", Map.of("type", "string", "enum",
                policy.getDefinition().allowedResponseTypes().stream().map(Enum::name).sorted().toList()));
        root.put("evidenceId", Map.of("type", "string"));
        root.put("records", Map.of("type", "array", "items", object(record)));
        root.put("totalElements", Map.of("type", "integer"));
        root.put("hasNext", Map.of("type", "boolean"));
        return strictMapper.writeValueAsString(object(root));
    }
}
