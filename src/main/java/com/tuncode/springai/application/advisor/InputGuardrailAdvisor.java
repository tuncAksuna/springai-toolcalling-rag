package com.tuncode.springai.application.advisor;

import com.tuncode.springai.application.config.GuardRailPolicy;
import com.tuncode.springai.application.config.PromptGuardRail;
import com.tuncode.springai.application.config.PromptPolicyRegistry;
import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.GuardrailDecision;
import com.tuncode.springai.application.model.IntentClassification;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class InputGuardrailAdvisor implements CallAdvisor {

    private final PromptPolicyRegistry policyRegistry;
    private final PromptGuardRail promptGuardrail;
    private final GuardRailPolicy guardrailPolicy;

    @Override
    public int getOrder() {
        return AdvisorOrder.INPUT_GUARDRAIL;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        String prompt = request.prompt().getUserMessage().getText();

        if (prompt == null || prompt.isBlank()) {
            return reject(request, "Prompt boş olamaz.");
        }

        int maxPromptLength = policyRegistry.getPolicy().maxPromptLength(); // single source: supported-actions.json
        if (prompt.length() > maxPromptLength) {
            return reject(request, "Prompt maksimum " + maxPromptLength + " karakter olabilir.");
        }

        ExecutionBudget budget = ExecutionBudget.resolve(request.context());

        // 2. Semantic intent classification (counts against the same request budget)
        IntentClassification classification;

        try {
            // GOES TO LLM (call #1): intent classification. Runs BEFORE the main model, inside this advisor.
            // COMES FROM LLM: IntentClassification (intent, requested/prohibited actions, record count).
            classification = promptGuardrail.classify(prompt, budget);
        } catch (ExecutionBudgetExceededException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("Intent classification failed: {}", exception.getClass().getSimpleName());
            return reject(request, "İsteğiniz güvenli şekilde işlenemiyor.");
        }

        // 3. Deterministic policy evaluation (NO LLM call: plain Java rules validating the LLM's output)
        GuardrailDecision decision = guardrailPolicy.evaluate(classification);

        if (!decision.allowed()) {
            log.warn("Request blocked. Intent: {}", classification == null ? null : classification.intent());
            return reject(request, decision.message());
        }

        log.info("Input guardrail passed. Intent: {}", classification.intent());

        // 4. Continue advisor chain. The main LLM call happens AFTER this, at the end of the chain (ModelBudgetAdvisor).
        return chain.nextCall(request);
    }

    private ChatClientResponse reject(ChatClientRequest request, String message) {
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage(message))));
        var context = new HashMap<>(request.context());

        context.put("guardrail.reason", message);

        return ChatClientResponse.builder().chatResponse(response).context(context).build();
    }

    @Override
    public String getName() {
        return "InputGuardrailAdvisor";
    }
}
