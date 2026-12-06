package com.tuncode.springai.application.service;

import com.tuncode.springai.application.config.ExecutionBudgetPolicy;
import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.model.ChatResponse;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.enums.EnumBudgetViolation;
import com.tuncode.springai.application.service.port.in.AiChatPort;
import com.tuncode.springai.application.tools.GuardedToolCallback;
import com.tuncode.springai.application.tools.LawsuitDynamicToolCallingTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@Slf4j
public class AiChatService implements AiChatPort {

    private final ChatClient chatClient;
    private final ExecutionBudgetPolicy executionBudgetPolicy;
    private final LawsuitDynamicToolCallingTools lawsuitDynamicToolCallingTools;

    public AiChatService(@Qualifier("lawsuitChatClient") ChatClient chatClient,
                         ExecutionBudgetPolicy executionBudgetPolicy,
                         LawsuitDynamicToolCallingTools lawsuitDynamicToolCallingTools) {
        this.chatClient = chatClient;
        this.executionBudgetPolicy = executionBudgetPolicy;
        this.lawsuitDynamicToolCallingTools = lawsuitDynamicToolCallingTools;
    }

    @Override
    public ChatResponse chat(String userPrompt) {
        ExecutionBudget budget = executionBudgetPolicy.createBudget(); // one budget per user request
        try {
            String answer = chatClient
                    .prompt()
                    .user(userPrompt)
                    .advisors(advisor -> advisor.param(ExecutionBudget.CONTEXT_KEY, budget))
                    .toolCallbacks(GuardedToolCallback.from(lawsuitDynamicToolCallingTools))
                    .toolContext(Map.of(ExecutionBudget.CONTEXT_KEY, budget))
                    .call()
                    .content();
            return new ChatResponse(answer);
        } catch (RuntimeException exception) {
            var violation = findViolation(exception);
            if (violation != null)
                return new ChatResponse(violation.getUserMessage());
            throw exception;
        } finally {
            log.info("Execution finished: {}", budget.snapshot());
        }
    }

    private EnumBudgetViolation findViolation(Throwable throwable) {
        for (Throwable t = throwable; t != null; t = t.getCause()) {
            if (t instanceof ExecutionBudgetExceededException e) return e.getViolation();
        }
        return null;
    }
}
