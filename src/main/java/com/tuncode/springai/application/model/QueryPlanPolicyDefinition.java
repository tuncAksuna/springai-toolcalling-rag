package com.tuncode.springai.application.model;

import java.math.BigDecimal;

/**
 * Limits for the search plan the model proposes, loaded from query-plan-policy.json at startup (fail-fast).
 *
 * @param maxResultWindow                 highest (page + 1) * size; deep paging is refused
 * @param minPartialTextLength            minimum value length for CONTAINS and ENDS_WITH (leading wildcard)
 * @param maxTextLength                   maximum length of a text filter value
 * @param maxNumericLength                maximum characters of a numeric value (checked before parsing)
 * @param maxMonetaryValue                highest monetary filter value
 * @param maxMonetaryScale                maximum decimal places of a monetary value
 * @param limitSizeToRequestedRecordCount page size is lowered to the record count the user asked for
 */
public record QueryPlanPolicyDefinition(
        String version,
        Integer maxResultWindow,
        Integer minPartialTextLength,
        Integer maxTextLength,
        Integer maxNumericLength,
        BigDecimal maxMonetaryValue,
        Integer maxMonetaryScale,
        Boolean limitSizeToRequestedRecordCount
) {

    public QueryPlanPolicyDefinition {
        require(version != null && !version.isBlank(), "version is required");
        require(maxResultWindow != null && maxResultWindow >= LawsuitSearchRequest.MAX_SIZE,
                "maxResultWindow must be at least the maximum page size");
        require(minPartialTextLength != null && minPartialTextLength >= 1, "minPartialTextLength must be positive");
        require(maxTextLength != null && maxTextLength >= minPartialTextLength,
                "maxTextLength must be at least minPartialTextLength");
        require(maxNumericLength != null && maxNumericLength > 0 && maxNumericLength <= 40,
                "maxNumericLength must be between 1 and 40");
        require(maxMonetaryValue != null && maxMonetaryValue.signum() > 0, "maxMonetaryValue must be positive");
        require(maxMonetaryScale != null && maxMonetaryScale >= 0 && maxMonetaryScale <= 10,
                "maxMonetaryScale must be between 0 and 10");
        require(limitSizeToRequestedRecordCount != null, "limitSizeToRequestedRecordCount is required");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Invalid query-plan-policy.json: " + message);
    }
}
