package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.IntentClassification;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class PromptGuardRail {

    private final ChatClient intentChatClient;
    private final PromptPolicyRegistry registry;

    public PromptGuardRail(@Qualifier("intentChatClient") ChatClient intentChatClient, PromptPolicyRegistry registry) {
        this.intentChatClient = intentChatClient;
        this.registry = registry;
    }

    public IntentClassification classify(String prompt) {
        validatePrompt(prompt);
        long startTime = System.nanoTime();
        try {
            /*
             LLM called to classify the user prompt with "intent-classifier.st" file.
             Ex: "userPrompt": "Davaları silme, sadece listele."
             LLM returns: "intent": ["LAWSUIT_SEARCH"], "prohibitedActions": ["DELETE"], "requestedActions": ["SEARCH"]
             */
            IntentClassification classification = intentChatClient
                    .prompt()
                    .messages(new UserMessage(prompt))
                    .call()
                    .entity(IntentClassification.class);
            validateClassification(classification);
            log.info("Intent classified. Intent: {}, " + "Requested actions: {}, " + "Prohibited actions: {}, "
                            + "Requested record count: {}", classification.intent(), classification.requestedActions(),
                    classification.prohibitedActions(), classification.requestedRecordCount());
            return classification;

        } finally {
            long durationMs = (System.nanoTime() - startTime) / 1_000_000;
            log.info("Intent classification duration: {} ms", durationMs);
        }
    }

    private void validatePrompt(String prompt) {
        if (prompt == null || prompt.isBlank())
            throw new IllegalArgumentException("Prompt cannot be empty.");

        int maxPromptLength = registry.getPolicy().maxPromptLength();

        if (prompt.length() > maxPromptLength)
            throw new IllegalArgumentException("Prompt length exceeds the allowed limit: " + maxPromptLength);
    }

    private void validateClassification(IntentClassification classification) {
        if (classification == null)
            throw new IllegalStateException("Intent classifier returned an empty response.");

        if (classification.intent() == null)
            throw new IllegalStateException("Intent classifier returned an invalid intent.");

        if (classification.requestedActions() == null || classification.prohibitedActions() == null)
            throw new IllegalStateException("Intent classifier returned invalid action definitions.");
    }
}
