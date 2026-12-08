package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.enums.EnumBudgetViolation;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.Arrays;
import java.util.Objects;

/**
 * Centralized cross-cutting tool execution rules, so individual tool methods do not repeat them.
 */
@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class GuardedToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final ToolResultGuardrail resultGuardrail;

    // Wraps every callback of the given tool objects (e.g. classes with {@code @Tool} methods).
    public static ToolCallbackProvider from(ToolResultGuardrail resultGuardrail, Object... toolObjects) {
        return ToolCallbackProvider.from(wrap(resultGuardrail, ToolCallbacks.from(toolObjects)));
    }

    public static ToolCallback[] wrap(ToolResultGuardrail resultGuardrail, ToolCallback... callbacks) {
        Objects.requireNonNull(resultGuardrail);
        return Arrays.stream(callbacks)
                .map(callback -> new GuardedToolCallback(callback, resultGuardrail))
                .toArray(ToolCallback[]::new);
    }

    private static long millis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    @NotNull
    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @NotNull
    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @NotNull
    @Override
    public String call(@NotNull String toolInput) {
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
            resultGuardrail.validate(tool, result, budget);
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
