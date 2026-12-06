package com.tuncode.springai.application.advisor;

import com.tuncode.springai.application.config.PromptTokenEstimator;
import com.tuncode.springai.application.model.ExecutionBudget;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ModelBudgetAdvisor implements CallAdvisor {

    private final PromptTokenEstimator tokenEstimator;

    @Override
    public int getOrder() {
        return AdvisorOrder.MODEL_BUDGET;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ExecutionBudget budget = ExecutionBudget.resolve(request.context());

        // BEFORE: deadline, call limit, estimation, reservation. A rejection never reaches the provider.
        int estimatedInput = tokenEstimator.estimateInput(request.prompt(), request.context());
        ExecutionBudget.ModelReservation reservation = budget.reserveModelCall(estimatedInput);
        ChatClientRequest limited = withMaxOutputTokens(request, reservation.maxOutputTokens());

        ChatClientResponse response;
        try {
            // GOES TO LLM: the actual provider call (intent client: classification, lawsuit client: main/tool-loop call).
            // COMES FROM LLM: the response is available right after this line.
            response = chain.nextCall(limited);
        } catch (RuntimeException exception) {
            budget.failModelCall(reservation);
            throw exception;
        }

        // AFTER: reconcile with the provider-reported usage of THIS call only (never cumulative).
        Usage usage = response.chatResponse() == null ? null : response.chatResponse().getMetadata().getUsage();
        Integer prompt = usage == null ? null : usage.getPromptTokens();
        Integer completion = usage == null ? null : usage.getCompletionTokens();
        Integer total = usage == null ? null : usage.getTotalTokens();
        budget.completeModelCall(reservation, prompt, completion, total);

        var snapshot = budget.snapshot();
        log.info("Model call completed. Execution: {}, Call: {}, Estimated input: {}, Actual input: {}, "
                        + "Actual output: {}, Output limit: {}, Remaining tokens: {}",
                budget.getExecutionId(), snapshot.modelCalls(), estimatedInput, prompt, completion,
                reservation.maxOutputTokens(), snapshot.remainingTokens());
        return response;
    }

    private ChatClientRequest withMaxOutputTokens(ChatClientRequest request, int maxOutputTokens) {
        Prompt prompt = request.prompt();
        ChatOptions current = prompt.getOptions();
        ChatOptions.Builder<?> builder = current == null ? ChatOptions.builder() : current.mutate();
        ChatOptions limited = builder.maxTokens(maxOutputTokens).build();
        return request.mutate().prompt(prompt.mutate().chatOptions(limited).build()).build();
    }

    @Override
    public String getName() {
        return "ModelBudgetAdvisor";
    }

}
