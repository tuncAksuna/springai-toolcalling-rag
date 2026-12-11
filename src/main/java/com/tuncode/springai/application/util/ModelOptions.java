package com.tuncode.springai.application.util;

import com.tuncode.springai.application.config.ModelCapabilities;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

/**
 * Adapts request options to what the configured OpenAI model accepts on /v1/chat/completions.
 * Reasoning models reject a custom temperature, and function tools unless reasoning is turned down.
 */
@Component
@RequiredArgsConstructor
public class ModelOptions {

    private final ModelCapabilities capabilities;

    public OpenAiChatOptions adapt(OpenAiChatOptions options) {
        if (!capabilities.reasoning()) return options;
        var builder = options.mutate().temperature(null);
        if (options.getToolCallbacks() != null && !options.getToolCallbacks().isEmpty())
            builder.reasoningEffort(capabilities.toolReasoningEffort());
        return builder.build();
    }
}
