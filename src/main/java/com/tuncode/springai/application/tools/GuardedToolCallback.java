package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.enums.EnumBudgetViolation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.Arrays;

/**
 * Centralized cross-cutting tool execution rules, so individual tool methods do not repeat them.
 */
@Slf4j
@RequiredArgsConstructor
public final class GuardedToolCallback implements ToolCallback {

    private final ToolCallback delegate;

    // Wraps every callback of the given tool objects (e.g. classes with {@code @Tool} methods).
    public static ToolCallbackProvider from(Object... toolObjects) {
        return ToolCallbackProvider.from(wrap(ToolCallbacks.from(toolObjects)));
    }

    public static ToolCallback[] wrap(ToolCallback... callbacks) {
        return Arrays.stream(callbacks).map(GuardedToolCallback::new).toArray(ToolCallback[]::new);
    }

    private static long millis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        throw new ExecutionBudgetExceededException(EnumBudgetViolation.INVALID_STATE);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        String tool = delegate.getToolDefinition().name();
        ExecutionBudget budget = resolveBudget(toolContext);

        budget.beforeToolCall(); // counts exactly once; deadline and sticky violation are checked here too

        long start = System.nanoTime();
        try {
            String result = delegate.call(toolInput, toolContext);
            budget.checkActive();
            log.info("Tool executed. Execution: {}, Tool: {}, Outcome: SUCCESS, Duration: {} ms",
                    budget.getExecutionId(), tool, millis(start));
            return result;
        } catch (RuntimeException exception) {
            log.warn("Tool failed. Execution: {}, Tool: {}, Outcome: {}, Duration: {} ms",
                    budget.getExecutionId(), tool, exception.getClass().getSimpleName(), millis(start));
            throw exception;
        }
    }

    private ExecutionBudget resolveBudget(ToolContext toolContext) {
        try {
            return ExecutionBudget.resolve(toolContext == null ? null : toolContext.getContext());
        } catch (IllegalStateException exception) {
            log.warn("Tool blocked: execution budget missing from ToolContext. Tool: {}", delegate.getToolDefinition().name());
            throw new ExecutionBudgetExceededException(EnumBudgetViolation.INVALID_STATE);
        }
    }
}
