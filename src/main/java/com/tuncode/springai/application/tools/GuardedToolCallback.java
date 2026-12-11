package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.ExecutionEvidence;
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

import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;

/**
 * Centralized cross-cutting tool execution rules, so individual tool methods do not repeat them.
 */
@Slf4j
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class GuardedToolCallback implements ToolCallback {

    static final String SEARCH_ALREADY_COMPLETED =
            "A search was already completed for this request. Answer using that result.";

    private final ToolCallback delegate;
    private final ToolResultGuardrail resultGuardrail;

    // Wraps every callback of the given tool objects (e.g. classes with {@code @Tool} methods).
    public static ToolCallbackProvider from(ToolResultGuardrail resultGuardrail, Object... toolObjects) {
        return ToolCallbackProvider.from(wrap(resultGuardrail, ToolCallbacks.from(toolObjects)));
    }

    public static ToolCallback[] wrap(ToolResultGuardrail resultGuardrail, ToolCallback... callbacks) {
        Objects.requireNonNull(resultGuardrail);
        return Arrays.stream(callbacks)
                .map(callback -> {
                    // Fail-fast: the supported lifecycle is "approved result -> model -> validated structured answer".
                    if (callback.getToolMetadata().returnDirect())
                        throw new IllegalStateException("Tool must not use returnDirect: " + callback.getToolDefinition().name());
                    return new GuardedToolCallback(callback, resultGuardrail);
                })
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
        // COMES FROM LLM: toolInput is the JSON arguments the model proposed. Untrusted until the tool validates it.
        String tool = delegate.getToolDefinition().name();
        ExecutionBudget budget = resolveBudget(toolContext);
        ExecutionEvidence evidence = resolveEvidence(toolContext);

        budget.beforeToolCall(); // counts exactly once; deadline and sticky violation are checked here too

        // One successful search per request; the atomic guard also refuses a second call while one is running.
        if (!evidence.tryBeginExecution()) {
            log.warn("Extra tool call refused. Execution: {}, Tool: {}", budget.getExecutionId(), tool);
            return SEARCH_ALREADY_COMPLETED;
        }

        long start = System.nanoTime();
        try {
            String result = delegate.call(toolInput, toolContext);
            budget.checkActive();
            String evidenceId = evidence.generateId();
            // The raw result stops here: only the approved, masked copy goes to the model and into the evidence.
            ToolResultGuardrail.Approved approved = resultGuardrail.approve(tool, result, evidenceId, budget);
            evidence.recordVerified(evidenceId, tool, approved.data(), toolInput, new ExecutionEvidence.Provenance(
                    budget.getExecutionId(), resultGuardrail.policyVersion(), resultGuardrail.injectionPolicyVersion(),
                    approved.screening(), approved.quarantinedRecords(), Instant.now()));
            // GOES TO LLM: {evidenceId, data} (approved and masked) is sent to the model on the next turn.
            return approved.modelPayload();
        } catch (RuntimeException exception) {
            log.warn("Tool failed. Execution: {}, Tool: {}, Outcome: {}, Duration: {} ms",
                    budget.getExecutionId(), tool, exception.getClass().getSimpleName(), millis(start));
            // Budget and security terminations end the request; other failures are answered by the output guardrail.
            if (!(exception instanceof ExecutionBudgetExceededException || exception instanceof ToolResultRejectedException))
                evidence.recordFailure(tool, exception.getCause() instanceof IllegalArgumentException);
            throw exception;
        } finally {
            evidence.endExecution();
        }
    }

    private ExecutionEvidence resolveEvidence(ToolContext toolContext) {
        try {
            return ExecutionEvidence.resolve(toolContext.getContext());
        } catch (IllegalStateException exception) {
            log.warn("Tool blocked: execution evidence missing from ToolContext. Tool: {}", delegate.getToolDefinition().name());
            throw new ExecutionBudgetExceededException(EnumBudgetViolation.INVALID_STATE);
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
