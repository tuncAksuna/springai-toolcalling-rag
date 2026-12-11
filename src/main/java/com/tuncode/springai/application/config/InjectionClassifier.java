package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.InjectionClassification;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;
import java.util.stream.IntStream;

/**
 * Asks a tool-less model which items of untrusted text try to instruct an AI.
 */
@Component
@RequiredArgsConstructor
public class InjectionClassifier {

    private final @Qualifier("injectionChatClient") ChatClient injectionChatClient;
    private final JsonMapper jsonMapper;

    private static Set<Integer> validated(InjectionClassification classification, int itemCount) {
        if (classification == null || classification.injection() == null || classification.flaggedIndexes() == null)
            throw new IllegalStateException("Injection classifier returned an invalid response.");
        List<Integer> indexes = new ArrayList<>(classification.flaggedIndexes());
        Set<Integer> flagged = new HashSet<>(indexes);
        boolean valid = flagged.size() == indexes.size()
                && flagged.stream().allMatch(index -> index != null && index >= 0 && index < itemCount)
                && classification.injection() == !flagged.isEmpty();
        if (!valid) throw new IllegalStateException("Injection classifier returned an inconsistent response.");
        return Set.copyOf(flagged);
    }

    /**
     * Returns the indexes (positions in maskedTexts) of the flagged items; empty when nothing is flagged.
     * An inconsistent answer (verdict and indexes disagree, unknown or repeated index) throws: callers fail closed.
     */
    public Set<Integer> flaggedIndexes(List<String> maskedTexts, ExecutionBudget budget) {
        // Each item is a JSON object, so text inside a value cannot forge another item's index.
        List<Map<String, Object>> items = IntStream.range(0, maskedTexts.size())
                .mapToObj(index -> Map.<String, Object>of("index", index, "text", maskedTexts.get(index)))
                .toList();
        // GOES TO LLM via injectionChatClient: masked texts with their indexes, counted in the same request budget.
        // COMES FROM LLM: {"injection": true|false, "flaggedIndexes": [..]}
        InjectionClassification classification = injectionChatClient
                .prompt()
                .messages(new UserMessage(jsonMapper.writeValueAsString(items)))
                .advisors(advisor -> advisor.param(ExecutionBudget.CONTEXT_KEY, budget))
                .call()
                .entity(InjectionClassification.class);

        return validated(classification, maskedTexts.size());
    }
}
