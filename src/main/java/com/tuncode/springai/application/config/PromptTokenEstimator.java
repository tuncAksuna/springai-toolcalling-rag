package com.tuncode.springai.application.config;

import org.springframework.ai.chat.client.ChatClientAttributes;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class PromptTokenEstimator {

    // OpenAI chat framing: ~3 tokens per message plus role, see OpenAI cookbook (protocol constant, not policy).
    private static final int PER_MESSAGE_OVERHEAD = 4;

    private final TokenCountEstimator estimator;

    @Autowired // two constructors: tell Spring which one to use
    public PromptTokenEstimator(ExecutionBudgetPolicy budgetPolicy) {
        this.estimator = new JTokkitTokenCountEstimator(budgetPolicy.getDefinition().encodingType());
    }

    PromptTokenEstimator(TokenCountEstimator estimator) {
        this.estimator = estimator;
    }

    public int estimateInput(Prompt prompt, Map<String, Object> context) {
        long total = 0;
        for (Message message : prompt.getInstructions()) {
            total += PER_MESSAGE_OVERHEAD + text(message.getText());
            if (message instanceof AssistantMessage assistant && assistant.hasToolCalls()) {
                for (var call : assistant.getToolCalls()) {
                    total += text(call.name()) + text(call.arguments());
                }
            }
            if (message instanceof ToolResponseMessage toolResponse) {
                for (var response : toolResponse.getResponses()) {
                    total += text(response.name()) + text(response.responseData());
                }
            }
        }
        ChatOptions options = prompt.getOptions();
        if (options instanceof ToolCallingChatOptions toolOptions && toolOptions.getToolCallbacks() != null) {
            for (var callback : toolOptions.getToolCallbacks()) {
                var definition = callback.getToolDefinition();
                total += text(definition.name()) + text(definition.description()) + text(definition.inputSchema());
            }
        }
        if (options instanceof StructuredOutputChatOptions structured) {
            total += text(structured.getOutputSchema());
        }
        if (context != null) { // format instructions are appended by the terminal advisor, after this one
            total += text(context.get(ChatClientAttributes.OUTPUT_FORMAT.getKey()));
            total += text(context.get(ChatClientAttributes.STRUCTURED_OUTPUT_SCHEMA.getKey()));
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    // Size estimate of a plain text (e.g. a tool result). Records nothing in any budget.
    public int estimateText(String value) {
        return text(value);
    }

    private int text(Object value) {
        return value instanceof String s && !s.isEmpty() ? estimator.estimate(s) : 0;
    }
}
