package com.tuncode.springai.application.service;

import com.tuncode.springai.application.config.GuardRailPolicy;
import com.tuncode.springai.application.config.PromptGuardRail;
import com.tuncode.springai.application.model.ChatResponse;
import com.tuncode.springai.application.model.GuardrailDecision;
import com.tuncode.springai.application.model.IntentClassification;
import com.tuncode.springai.application.service.port.in.AiChatPort;
import com.tuncode.springai.application.tools.LawsuitBasicToolCallingTools;
import com.tuncode.springai.application.tools.LawsuitDynamicToolCallingTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class AiChatService implements AiChatPort {

    private final ChatClient chatClient;
    private final PromptGuardRail promptGuardRail;
    private final GuardRailPolicy guardRailPolicy;
    private final LawsuitBasicToolCallingTools lawsuitBasicToolCallingTools;
    private final LawsuitDynamicToolCallingTools lawsuitDynamicToolCallingTools;

    public AiChatService(@Qualifier("lawsuitChatClient") ChatClient chatClient, PromptGuardRail promptGuardRail,
                         GuardRailPolicy guardRailPolicy, LawsuitBasicToolCallingTools lawsuitBasicToolCallingTools,
                         LawsuitDynamicToolCallingTools lawsuitDynamicToolCallingTools) {
        this.chatClient = chatClient;
        this.promptGuardRail = promptGuardRail;
        this.guardRailPolicy = guardRailPolicy;
        this.lawsuitBasicToolCallingTools = lawsuitBasicToolCallingTools;
        this.lawsuitDynamicToolCallingTools = lawsuitDynamicToolCallingTools;
    }

    /**
     * Sends the user prompt to the model together with the tools.
     */
    @Override
    public ChatResponse chat(String userPrompt) {
        log.info("User prompt: {}", userPrompt);
        IntentClassification classification;

        try {
            classification = promptGuardRail.classify(userPrompt); // classify the user prompt (intent classification, not enough system prompt for guard)
        } catch (RuntimeException exception) {
            log.warn("Intent Classification failed:{}", exception.getClass().getSimpleName());
            return new ChatResponse("İsteğiniz şuanda güvenli bir şekilde işlenemiyor...");
        }

        GuardrailDecision decision = guardRailPolicy.evaluate(classification);
        log.info("Intent: {}, Allowed:{}, Requested Count:{}, Reason:{}",
                classification == null ? null : classification.intent(),
                decision.allowed(),
                classification == null ? null : classification.requestedRecordCount(),
                classification == null ? null : classification.reason());

        if (!decision.allowed())
            return new ChatResponse(decision.message());

        String answer = switch (classification.intent()) {
            case LAWSUIT_SEARCH -> chatClient
                    .prompt()
                    .user(userPrompt)
                    .tools(lawsuitDynamicToolCallingTools)
                    .call()
                    .content();
            case GENERAL_QUESTION -> chatClient
                    .prompt()
                    .user(userPrompt)
                    .call()
                    .content();

            default -> "İsteğiniz işleme alınamadı.";
        };

//        ArrayList<Object> tools = new ArrayList<>();
//        tools.add(lawsuitBasicToolCallingTools);
//        tools.add(lawsuitDynamicToolCallingTools);

        return new ChatResponse(answer);
    }
}
