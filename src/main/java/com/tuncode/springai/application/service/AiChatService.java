package com.tuncode.springai.application.service;

import com.tuncode.springai.application.config.ExecutionBudgetPolicy;
import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.exception.OutputRejectedException;
import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.ChatResponse;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.ExecutionEvidence;
import com.tuncode.springai.application.service.port.in.AiChatPort;
import com.tuncode.springai.application.tools.GuardedToolCallback;
import com.tuncode.springai.application.tools.LawsuitDynamicToolCallingTools;
import com.tuncode.springai.application.tools.ToolResultGuardrail;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiChatService implements AiChatPort {

    private final @Qualifier("lawsuitChatClient") ChatClient chatClient;
    private final ExecutionBudgetPolicy executionBudgetPolicy;
    private final LawsuitDynamicToolCallingTools lawsuitDynamicToolCallingTools;
    private final ToolResultGuardrail toolResultGuardrail;

    @Override
    public ChatResponse chat(String userPrompt) {
        ExecutionBudget budget = executionBudgetPolicy.createBudget(); // one budget per user request
        ExecutionEvidence evidence =
                new ExecutionEvidence(budget.getExecutionId(), executionBudgetPolicy.getDefinition().maxToolCalls());
        try {
            // The user prompt GOES TO LLM only after the input guardrail allowed it (see InputGuardrailAdvisor).
            String answer = chatClient
                    .prompt()
                    .user(userPrompt)
                    .advisors(advisor -> advisor
                            .param(ExecutionBudget.CONTEXT_KEY, budget)
                            .param(ExecutionEvidence.CONTEXT_KEY, evidence))
                    .toolCallbacks(GuardedToolCallback.from(toolResultGuardrail, lawsuitDynamicToolCallingTools).getToolCallbacks())
                    .toolContext(Map.of(ExecutionBudget.CONTEXT_KEY, budget, ExecutionEvidence.CONTEXT_KEY, evidence))
                    .call()
                    .content();
            return new ChatResponse(answer);
        } catch (RuntimeException exception) {
            String message = userMessage(exception);
            if (message != null)
                return new ChatResponse(message);
            throw exception;
        }
    }

    private String userMessage(Throwable throwable) {
        for (Throwable t = throwable; t != null; t = t.getCause()) {
            if (t instanceof ExecutionBudgetExceededException e) return e.getViolation().getUserMessage();
            if (t instanceof ToolResultRejectedException e) return e.getUserMessage();
            if (t instanceof OutputRejectedException e) return e.getViolation().getValue();
        }
        return null;
    }
}
