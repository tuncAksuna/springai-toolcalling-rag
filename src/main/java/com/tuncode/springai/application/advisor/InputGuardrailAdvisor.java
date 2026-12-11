package com.tuncode.springai.application.advisor;

import com.tuncode.springai.application.config.*;
import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.model.*;
import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumInjectionSource;
import com.tuncode.springai.application.model.enums.EnumInputViolation;
import com.tuncode.springai.application.tools.PiiMasker;
import com.tuncode.springai.application.util.ProviderErrors;
import com.tuncode.springai.application.util.SecurityEventLogger;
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

import java.util.*;

/**
 * Order: size validation, normalization, deterministic screening, language gate, semantic intent classification,
 * policy decision.
 * Every step fails closed; only the NFC business text of an allowed prompt reaches the main model.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InputGuardrailAdvisor implements CallAdvisor {

    public static final String REASON_KEY = "guardrail.reason";
    public static final String VIOLATION_KEY = "guardrail.violation";

    private final PromptPolicyRegistry policyRegistry;
    private final PromptGuardRail promptGuardrail;
    private final GuardRailPolicy guardrailPolicy;
    private final InputNormalizer normalizer;
    private final PromptInjectionDetector detector;
    private final PromptInjectionPolicy injectionPolicy;
    private final LanguageGate languageGate;

    @Override
    public int getOrder() {
        return AdvisorOrder.INPUT_GUARDRAIL;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        long start = System.nanoTime();
        ExecutionBudget budget = ExecutionBudget.resolve(request.context());
        String prompt = request.prompt().getUserMessage().getText();

        // 1. Size, before any processing (single source: supported-actions.json and prompt-injection-policy.json)
        Optional<EnumInputViolation> size = normalizer.checkSize(prompt, policyRegistry.getPolicy().maxPromptLength());
        if (size.isPresent()) return reject(request, budget, "INPUT_SIZE", start, null, size.get(), null);

        // 2-3. Normalization and deterministic screening of the raw and the folded views
        NormalizedText text = normalizer.normalize(prompt);
        InjectionScan scan = detector.scan(text, EnumInjectionSource.USER_PROMPT);
        if (scan.detected()) {
            EnumInputViolation violation = scan.ruleIds().isEmpty()
                    ? EnumInputViolation.UNSAFE_INPUT_CHARACTERS : EnumInputViolation.PROMPT_INJECTION_DETECTED;
            return reject(request, budget, "DETERMINISTIC_SCREEN", start, scan.categories(), violation, null);
        }

        // 4. Language gate, after the injection screen so attacks are still logged as injection. No LLM call.
        LanguageCheck language = languageGate.check(text.business());
        if (!language.allowed()) {
            log.info("Prompt language refused. detected={}, allowedScore={}", language.detected(),
                    String.format(Locale.ROOT, "%.2f", language.allowedScore()));
            return reject(request, budget, "LANGUAGE_GATE", start, null, EnumInputViolation.UNSUPPORTED_LANGUAGE, null);
        }

        // 5. Semantic classification (counts against the same request budget). GOES TO LLM: business text only.
        // KVKK data minimisation: identifiers (TCKN, IBAN, card, phone, e-mail) are masked before any provider call.
        String providerText = PiiMasker.maskEffective(text.business());
        if (!providerText.equals(text.business()))
            log.info("Personal identifiers masked in prompt before provider call");
        IntentClassification classification;
        try {
            classification = promptGuardrail.classify(providerText, budget);
        } catch (ExecutionBudgetExceededException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("Intent classification failed: {}", ProviderErrors.describe(exception));
            return reject(request, budget, "SEMANTIC_CLASSIFICATION", start, null,
                    EnumInputViolation.CLASSIFICATION_FAILED, null);
        }

        // 6. Deterministic policy decision on the typed classification (no LLM call)
        GuardrailDecision decision = guardrailPolicy.evaluate(classification);
        if (!decision.allowed()) {
            boolean securitySignal = classification.securityCategories() != null
                    && !classification.securityCategories().isEmpty();
            return reject(request, budget, "POLICY_DECISION", start,
                    securitySignal ? classification.securityCategories() : null,
                    securitySignal ? EnumInputViolation.CLASSIFIER_SECURITY_SIGNAL : EnumInputViolation.POLICY_DENIED,
                    decision.message());
        }

        logEvent(budget, "POLICY_DECISION", start, null, "ALLOW", classification.intent().name());
        // The tool's query plan validator caps the page size to what the user asked for, not what the model chose.
        ExecutionEvidence.resolve(request.context()).setRequestedRecordCount(classification.requestedRecordCount());
        // The main model receives the masked NFC business text, never the scan copies.
        ChatClientRequest forwarded = providerText.equals(prompt) ? request
                : request.mutate().prompt(request.prompt().augmentUserMessage(providerText)).build();
        return chain.nextCall(forwarded);
    }

    private ChatClientResponse reject(ChatClientRequest request, ExecutionBudget budget, String stage, long start,
                                      Collection<EnumInjectionCategory> categories, EnumInputViolation violation,
                                      String policyMessage) {
        logEvent(budget, stage, start, categories, "DENY", violation.name());
        String message = policyMessage != null && violation == EnumInputViolation.POLICY_DENIED
                ? policyMessage : violation.getValue();
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage(message))));
        var context = new HashMap<>(request.context());
        context.put(REASON_KEY, message);
        context.put(VIOLATION_KEY, violation.name());
        return ChatClientResponse.builder().chatResponse(response).context(context).build();
    }

    private void logEvent(ExecutionBudget budget, String stage, long start, Collection<EnumInjectionCategory> categories,
                          String decision, String code) {
        SecurityEventLogger.log(new SecurityEventLogger.Event(budget.getExecutionId(), stage,
                EnumInjectionSource.USER_PROMPT, null, categories, injectionPolicy.getDefinition().version(),
                decision, SecurityEventLogger.millis(start), code));
    }

    @Override
    public String getName() {
        return "InputGuardrailAdvisor";
    }
}
