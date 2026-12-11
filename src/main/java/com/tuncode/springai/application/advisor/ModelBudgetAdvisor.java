package com.tuncode.springai.application.advisor;

import com.tuncode.springai.application.config.PromptTokenEstimator;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.util.ModelOptions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class ModelBudgetAdvisor implements CallAdvisor {

    private final PromptTokenEstimator tokenEstimator;
    private final ModelOptions modelOptions;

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
        ChatClientRequest limited = withLimits(request, reservation.maxOutputTokens(), budget);

        ChatClientResponse response;
        try {
            // GOES TO LLM: the actual provider call (intent client: classification, lawsuit client: main/tool-loop call).
            // COMES FROM LLM: the response is available right after this line.
            response = chain.nextCall(limited);
        } catch (RuntimeException exception) {
            budget.failModelCall(reservation);
            budget.checkActive(); // a timeout caused by the deadline is reported as DEADLINE
            throw exception;
        }

        // AFTER LLM REQUEST: reconcile with the provider-reported usage of THIS call only (never cumulative).
        Usage usage = response.chatResponse() == null ? null : response.chatResponse().getMetadata().getUsage();
        Integer prompt = usage == null ? null : usage.getPromptTokens();
        Integer completion = usage == null ? null : usage.getCompletionTokens();
        Integer total = usage == null ? null : usage.getTotalTokens();
        log.info("""
                Model called successfully with executionId={}, estimatedInputTokens={},´maxOutputTokens={}, 
                actualTokens={}""", budget.getExecutionId(), estimatedInput, reservation.maxOutputTokens(), total);
        budget.completeModelCall(reservation, prompt, completion, total);

        return response;
    }

    private ChatClientRequest withLimits(ChatClientRequest request, int maxOutputTokens, ExecutionBudget budget) {
        Prompt prompt = request.prompt();
        ChatOptions current = prompt.getOptions();
        ChatOptions.Builder<?> builder = current == null ? ChatOptions.builder() : current.mutate();
        ChatOptions limited = builder.maxTokens(maxOutputTokens).build();
        if (limited instanceof OpenAiChatOptions openAi) {
            // Newer OpenAI models reject max_tokens with 400; max_completion_tokens works for all.
            var openAiBuilder = modelOptions.adapt(openAi).mutate().maxTokens(null).maxCompletionTokens(maxOutputTokens);
            Duration remaining = budget.remainingTime();
            Duration configured = openAi.getTimeout();
            if (configured == null || remaining.compareTo(configured) < 0) {
                openAiBuilder.timeout(remaining);
            }
            limited = openAiBuilder.build();
        }
        return request.mutate().prompt(prompt.mutate().chatOptions(limited).build()).build();
    }

    @Override
    public String getName() {
        return "ModelBudgetAdvisor";
    }

}
