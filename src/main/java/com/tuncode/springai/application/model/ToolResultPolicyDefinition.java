package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumSuspiciousRecordAction;

import java.util.Map;
import java.util.Set;

/**
 * Immutable tool result policy. Invalid values fail at startup.
 */
public record ToolResultPolicyDefinition(
        String version,
        String defaultAction,
        boolean rejectUnknownTools,
        int maxNestingDepth,
        int maxStringLength,
        Map<String, ToolRule> tools
) {
    // Injection patterns live only in prompt-injection-policy.json, shared with the direct guardrail (no drift).

    public ToolResultPolicyDefinition {
        require(version != null && !version.isBlank(), "version is required");
        require("BLOCK".equals(defaultAction), "only defaultAction BLOCK is supported");
        require(rejectUnknownTools, "rejectUnknownTools must be true");
        require(maxNestingDepth > 0, "maxNestingDepth must be positive");
        require(maxStringLength > 0, "maxStringLength must be positive");
        require(tools != null && !tools.isEmpty(), "tools cannot be empty");
        tools = Map.copyOf(tools);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Invalid tool-result-policy.json: " + message);
    }

    public record ToolRule(
            String contentType,
            int maxResultBytes,
            int maxResultTokens,
            Set<String> allowedRootFields,
            Set<String> allowedRecordFields,
            Set<String> restrictedFields,
            boolean scanUntrustedText,
            Set<String> classifiedTextFields,
            EnumSuspiciousRecordAction onSuspiciousRecord,
            String recordsField,
            Double maxQuarantineRatio
    ) {

        public ToolRule {
            onSuspiciousRecord = onSuspiciousRecord == null ? EnumSuspiciousRecordAction.BLOCK : onSuspiciousRecord;
            if (onSuspiciousRecord == EnumSuspiciousRecordAction.QUARANTINE) {
                require(scanUntrustedText, "QUARANTINE requires scanUntrustedText");
                require(recordsField != null && allowedRootFields != null && allowedRootFields.contains(recordsField),
                        "QUARANTINE requires recordsField, one of the allowed root fields");
                require(maxQuarantineRatio != null && maxQuarantineRatio > 0 && maxQuarantineRatio < 1,
                        "maxQuarantineRatio must be between 0 and 1 (exclusive)");
            }
            require("JSON".equals(contentType), "only contentType JSON is supported");
            require(maxResultBytes > 0, "maxResultBytes must be positive");
            require(maxResultTokens > 0, "maxResultTokens must be positive");
            require(allowedRootFields != null && !allowedRootFields.isEmpty(), "allowedRootFields cannot be empty");
            require(allowedRecordFields != null && !allowedRecordFields.isEmpty(), "allowedRecordFields cannot be empty");
            require(restrictedFields != null, "restrictedFields is required");
            allowedRootFields = Set.copyOf(allowedRootFields);
            allowedRecordFields = Set.copyOf(allowedRecordFields);
            restrictedFields = Set.copyOf(restrictedFields);
            require(classifiedTextFields != null && allowedRecordFields.containsAll(classifiedTextFields),
                    "classifiedTextFields must be a list of allowed record fields");
            classifiedTextFields = Set.copyOf(classifiedTextFields);
            for (String restricted : restrictedFields) {
                require(!allowedRootFields.contains(restricted) && !allowedRecordFields.contains(restricted),
                        "field is both allowed and restricted: " + restricted);
            }
        }
    }
}
