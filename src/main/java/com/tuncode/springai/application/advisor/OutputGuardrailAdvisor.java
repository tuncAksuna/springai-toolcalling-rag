package com.tuncode.springai.application.advisor;

import com.tuncode.springai.application.config.OutputPolicy;
import com.tuncode.springai.application.exception.OutputRejectedException;
import com.tuncode.springai.application.model.ExecutionEvidence;
import com.tuncode.springai.application.model.LawsuitSearchResult;
import com.tuncode.springai.application.model.OutputPolicyDefinition;
import com.tuncode.springai.application.model.enums.EnumOutputViolation;
import com.tuncode.springai.application.service.AnswerRenderer;
import com.tuncode.springai.application.service.GroundednessValidator;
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

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Final response boundary, outside the tool loop, so it runs once per user request. The model's response is
 * validated against the evidence and the user text is rendered by the backend; raw model output is never
 * returned. No model call and no regeneration happens here. Input guardrail refusals short-circuit before it.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutputGuardrailAdvisor implements CallAdvisor {

    static final String INVALID_REQUEST_ANSWER =
            "Sorgu kriterleri geçersiz olduğu için arama yapılamadı. Lütfen isteğinizi kontrol edin.";
    static final String FAILED_ANSWER = "Sorgu şu anda tamamlanamadı. Lütfen tekrar deneyin.";
    static final String PARTIAL_FAILURE_NOTE = "Not: Sorgulardan en az biri tamamlanamadı.";

    private final OutputPolicy policy;
    private final GroundednessValidator validator;
    private final AnswerRenderer renderer;

    @Override
    public int getOrder() {
        return AdvisorOrder.OUTPUT_GUARDRAIL;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ExecutionEvidence evidence = ExecutionEvidence.resolve(request.context());
        ChatClientResponse response = chain.nextCall(request); // LLM Response

        EnumOutputViolation violation;
        String answer;
        try {
            // COMES FROM LLM: the final answer (strict JSON plan). It is validated, never returned as is.
            answer = answer(response.chatResponse(), evidence);
        } catch (OutputRejectedException exception) {
            violation = exception.getViolation();
            answer = violation.getValue();
        } catch (RuntimeException exception) { // fail-closed; the message may quote data: do not log it
            log.error("Output validation error: {}", exception.getClass().getSimpleName());
            violation = EnumOutputViolation.INVALID_OUTPUT_SCHEMA;
            answer = violation.getValue();
        }
        return ChatClientResponse.builder()
                .chatResponse(new ChatResponse(List.of(new Generation(new AssistantMessage(answer)))))
                .context(response.context())
                .build();
    }

    private String answer(ChatResponse response, ExecutionEvidence evidence) {
        List<ExecutionEvidence.Entry> entries = evidence.entries();
        if (entries.isEmpty()) throw new OutputRejectedException(EnumOutputViolation.MISSING_EVIDENCE);

        if (!evidence.hasVerified()) { // fixed backend text; whatever the model said about the failure is dropped
            return entries.stream().allMatch(entry -> entry.status() == ExecutionEvidence.Status.INVALID_REQUEST)
                    ? INVALID_REQUEST_ANSWER : FAILED_ANSWER;
        }

        Generation generation = response == null ? null : response.getResult();
        if (generation == null) throw new OutputRejectedException(EnumOutputViolation.INCOMPLETE_OUTPUT);
        String finishReason = generation.getMetadata().getFinishReason();
        if ("length".equalsIgnoreCase(finishReason))
            throw new OutputRejectedException(EnumOutputViolation.TRUNCATED_MODEL_RESPONSE);
        if (!"stop".equalsIgnoreCase(finishReason))
            throw new OutputRejectedException(EnumOutputViolation.INCOMPLETE_OUTPUT);

        LawsuitSearchResult result = validator.validate(generation.getOutput().getText(), evidence);
        // Only one verified entry can exist per request (GuardedToolCallback allows a single successful search).
        int quarantined = entries.stream().filter(entry -> entry.status() == ExecutionEvidence.Status.VERIFIED)
                .mapToInt(entry -> entry.provenance().quarantinedRecords()).sum();
        String answer = renderer.render(result, policy.getDefinition().allowedDisplayFields(), quarantined);
        if (entries.size() > 1) answer += "\n\n" + PARTIAL_FAILURE_NOTE;
        return withinLimits(answer);
    }

    private String withinLimits(String answer) {
        OutputPolicyDefinition limits = policy.getDefinition();
        if (answer.length() > limits.maxOutputCharacters()
                || answer.getBytes(StandardCharsets.UTF_8).length > limits.maxOutputBytes()) {
            throw new OutputRejectedException(EnumOutputViolation.OUTPUT_SIZE_LIMIT_EXCEEDED);
        }
        return answer;
    }

    @Override
    public String getName() {
        return "OutputGuardrailAdvisor";
    }
}
