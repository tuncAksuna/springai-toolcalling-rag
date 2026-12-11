package com.tuncode.springai.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * What the configured chat model accepts, declared explicitly instead of guessed from the model name.
 * It must be kept in step with OPENAI_MODEL; a missing value fails at startup.
 *
 * @param reasoning           true for reasoning models (gpt-5 and later, o-series): no custom temperature
 * @param toolReasoningEffort reasoning effort sent with function tools on a reasoning model (default "none")
 */
@ConfigurationProperties(prefix = "app.ai.model")
public record ModelCapabilities(Boolean reasoning, String toolReasoningEffort) {

    public ModelCapabilities {
        if (reasoning == null)
            throw new IllegalStateException("app.ai.model.reasoning is required (set OPENAI_MODEL_REASONING).");
        toolReasoningEffort = toolReasoningEffort == null || toolReasoningEffort.isBlank() ? "none" : toolReasoningEffort;
    }
}
