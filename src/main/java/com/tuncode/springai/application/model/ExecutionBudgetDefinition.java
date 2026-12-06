package com.tuncode.springai.application.model;

import com.knuddels.jtokkit.api.EncodingType;

/**
 * General execution budget definitions. Applies to the entire application and is immutable.
 */
public record ExecutionBudgetDefinition(String version, int maxModelCalls, int maxToolCalls, int maxTotalRecords,
                                        int maxTotalTokens, int maxOutputTokens, int timeoutSeconds,
                                        int minOutputTokens, int tokenSafetyMargin, String tokenEncoding) {

    public ExecutionBudgetDefinition {
        if (version == null || version.isBlank())
            throw new IllegalArgumentException("Execution budget version is required.");

        if (maxModelCalls < 1 || maxToolCalls < 1 || maxTotalRecords < 1 || maxTotalTokens < 1
                || maxOutputTokens < 1 || timeoutSeconds < 1 || minOutputTokens < 1)
            throw new IllegalArgumentException("Execution budget limits must be positive.");

        if (tokenSafetyMargin < 0)
            throw new IllegalArgumentException("Token safety margin cannot be negative.");

        if (maxOutputTokens > maxTotalTokens)
            throw new IllegalArgumentException("Output token limit exceeds total token budget.");

        if (minOutputTokens > maxOutputTokens)
            throw new IllegalArgumentException("Minimum output tokens exceed maximum output tokens.");

        if ((long) minOutputTokens + tokenSafetyMargin >= maxTotalTokens)
            throw new IllegalArgumentException("Minimum output tokens and safety margin leave no room for input.");

        if (tokenEncoding == null || EncodingType.fromName(tokenEncoding).isEmpty())
            throw new IllegalArgumentException("Unknown token encoding: " + tokenEncoding);
    }

    public EncodingType encodingType() {
        return EncodingType.fromName(tokenEncoding).orElseThrow();
    }
}
