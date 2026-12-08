package com.tuncode.springai.application.config;

import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.exception.ToolResultRejectedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.ai.tool.resolution.ToolCallbackResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration(proxyBeanMethods = false)
public class ToolExecutionConfig {

    static final String INVALID_REQUEST_MESSAGE =
            "The tool request was invalid. Check the fields, operators, values and limits.";
    static final String FAILURE_MESSAGE = "The tool could not complete the operation.";

    /**
     * The returned text goes to the LLM (or to the user with returnDirect) WITHOUT passing the tool result
     * guardrail. Therefore it is always a fixed backend message, never the exception message.
     */
    @Bean
    public ToolExecutionExceptionProcessor toolExecutionExceptionProcessor() {
        return this::process;
    }

    // No name-based fallback: only callbacks attached to the request can ever be executed.
    @Bean
    public ToolCallbackResolver toolCallbackResolver() {
        return name -> null;
    }

    private String process(ToolExecutionException exception) {
        Throwable cause = exception.getCause();
        if (cause instanceof ExecutionBudgetExceededException budget) throw budget;
        if (cause instanceof ToolResultRejectedException rejected) throw rejected;
        if (cause instanceof Error error) throw error;

        log.warn("Tool error replaced with a safe message. Tool: {}, Type: {}",
                exception.getToolDefinition().name(), cause == null ? null : cause.getClass().getSimpleName());
        return cause instanceof IllegalArgumentException ? INVALID_REQUEST_MESSAGE : FAILURE_MESSAGE;
    }
}
