package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.InjectionClassification;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/**
 * Asks a tool-less model whether untrusted text tries to instruct an AI.
 */
@Component
@RequiredArgsConstructor
public class InjectionClassifier {

    private final @Qualifier("injectionChatClient") ChatClient injectionChatClient;
    private final JsonMapper jsonMapper;

    public boolean isInjection(List<String> maskedTexts, ExecutionBudget budget) {
        // GOES TO LLM via injectionChatClient: a JSON array of masked strings, counted in the same request budget.
        // COMES FROM LLM: {"injection": true|false}
        InjectionClassification classification = injectionChatClient
                .prompt()
                .messages(new UserMessage(jsonMapper.writeValueAsString(maskedTexts)))
                .advisors(advisor -> advisor.param(ExecutionBudget.CONTEXT_KEY, budget))
                .call()
                .entity(InjectionClassification.class);

        if (classification == null || classification.injection() == null) {
            throw new IllegalStateException("Injection classifier returned an invalid response.");
        }
        return classification.injection();
    }
}
