package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.model.LawsuitSearchRequest;
import com.tuncode.springai.application.model.LawsuitSearchResult;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition.ToolRule;
import com.tuncode.springai.application.model.enums.EnumToolResultViolation;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Type, nullability and pagination consistency checks of the search_lawsuits result.
 */
@Component
public class LawsuitSearchResultValidator implements ToolResultSchemaValidator {

    // All fields are required (nullable ones are present as null) and nothing else is allowed.
    private static void requireExactFields(JsonNode node, Set<String> fields) {
        require(node.isObject() && node.size() == fields.size() && fields.stream().allMatch(node::has));
    }

    private static long integer(JsonNode node, long min, long max) {
        require(node.isIntegralNumber() && node.canConvertToLong());
        long value = node.longValue();
        require(value >= min && value <= max);
        return value;
    }

    private static void requireNullOr(JsonNode node, Predicate<JsonNode> type) {
        require(node.isNull() || type.test(node));
    }

    private static void require(boolean condition) {
        if (!condition) throw new ToolResultRejectedException(EnumToolResultViolation.INVALID_TOOL_RESULT_SCHEMA);
    }

    private static Set<String> componentsOf(Class<? extends Record> type) {
        return Arrays.stream(type.getRecordComponents()).map(RecordComponent::getName).collect(Collectors.toSet());
    }

    @Override
    public String toolName() {
        return "search_lawsuits";
    }

    @Override
    public void verifyPolicy(ToolRule rule) {
        // A new DTO field is never whitelisted automatically: startup fails until the policy is reviewed.
        if (!rule.allowedRootFields().equals(componentsOf(LawsuitSearchResult.class))
                || !rule.allowedRecordFields().equals(componentsOf(LawsuitDto.class))) {
            throw new IllegalStateException("tool-result-policy.json does not match the search_lawsuits contract.");
        }
    }

    @Override
    public void validate(JsonNode root, ToolRule rule) {
        requireExactFields(root, rule.allowedRootFields());

        JsonNode content = root.get("content");
        require(content.isArray());
        long totalElements = integer(root.get("totalElements"), 0, Long.MAX_VALUE);
        long totalPages = integer(root.get("totalPages"), 0, Integer.MAX_VALUE);
        long page = integer(root.get("page"), 0, LawsuitSearchRequest.MAX_PAGE);
        long size = integer(root.get("size"), LawsuitSearchRequest.MIN_SIZE, LawsuitSearchRequest.MAX_SIZE);
        JsonNode hasNext = root.get("hasNext");
        require(hasNext.isBoolean());

        require(content.size() <= size);
        require(content.size() <= totalElements);
        require(totalPages == totalElements / size + (totalElements % size == 0 ? 0 : 1));
        require(hasNext.booleanValue() == (page + 1 < totalPages));

        for (JsonNode record : content) {
            validateRecord(record, rule);
        }
    }

    private void validateRecord(JsonNode record, ToolRule rule) {
        requireExactFields(record, rule.allowedRecordFields());
        integer(record.get("id"), 1, Long.MAX_VALUE);
        require(record.get("topic").isString()); // NOT NULL column
        requireNullOr(record.get("fileNo"), JsonNode::isString);
        requireNullOr(record.get("amount"), JsonNode::isNumber);
        requireNullOr(record.get("finalizedAmount"), JsonNode::isNumber);
        requireNullOr(record.get("paidAmount"), JsonNode::isNumber);
    }
}
