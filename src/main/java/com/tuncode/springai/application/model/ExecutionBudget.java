package com.tuncode.springai.application.model;

import com.tuncode.springai.application.exception.ExecutionBudgetExceededException;
import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.enums.EnumBudgetViolation;
import com.tuncode.springai.application.model.enums.EnumToolResultViolation;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Request-scoped execution budget. A new instance is created for every user request (never a Spring bean).
 * The remaining budget is maxTotalTokens - consumedTokens - reservedTokens.
 */
public final class ExecutionBudget {

    public static final String CONTEXT_KEY = "ai.execution.budget";

    private final String executionId = UUID.randomUUID().toString();
    private final ExecutionBudgetDefinition definition;
    private final long startedAtNanos = System.nanoTime();
    private final long deadlineNanos;

    private int modelCalls;
    private int toolCalls;
    private int reservedRecords;
    private int returnedRecords;
    private long inputTokens;
    private long outputTokens;
    private long consumedTokens;
    private long reservedTokens;
    private EnumBudgetViolation violation;
    private EnumToolResultViolation toolResultViolation; // security termination, kept apart from budget violations

    public ExecutionBudget(ExecutionBudgetDefinition definition) {
        this.definition = Objects.requireNonNull(definition);
        this.deadlineNanos = startedAtNanos + Duration.ofSeconds(definition.timeoutSeconds()).toNanos();
    }

    // Resolves the per-request budget from an Advisor or Tool context. Fail-closed when absent.
    public static ExecutionBudget resolve(Map<String, Object> context) {
        Object value = context == null ? null : context.get(CONTEXT_KEY);
        if (value instanceof ExecutionBudget budget) {
            return budget;
        }
        throw new IllegalStateException("Execution budget is missing from context.");
    }

    // ------------------------------------- model calls ----------------------------------------------------------- //

    // Preemptive step. Validates deadline and model call limit, computes the effective output token limit and
    // reserves (estimatedInput + effectiveOutput) tokens. Counts one logical model call.
    public synchronized ModelReservation reserveModelCall(int estimatedInputTokens) {
        checkActive();
        if (estimatedInputTokens < 0) {
            throw exceed(EnumBudgetViolation.INVALID_STATE);
        }
        if (modelCalls >= definition.maxModelCalls()) {
            throw exceed(EnumBudgetViolation.MODEL_CALL_LIMIT);
        }
        long remaining = definition.maxTotalTokens() - consumedTokens - reservedTokens;
        long effectiveOutput = Math.min(definition.maxOutputTokens(),
                remaining - estimatedInputTokens - definition.tokenSafetyMargin());
        if (effectiveOutput < definition.minOutputTokens()) {
            throw exceed(EnumBudgetViolation.TOKEN_BUDGET);
        }
        modelCalls++;
        int reserved = Math.toIntExact(estimatedInputTokens + effectiveOutput);
        reservedTokens += reserved;
        return new ModelReservation(estimatedInputTokens, (int) effectiveOutput, reserved);
    }

    // Reactive step. Releases the reservation and records the provider-reported usage.
    public synchronized void completeModelCall(ModelReservation reservation, Integer promptTokens,
                                               Integer completionTokens, Integer totalTokens) {
        releaseReservation(reservation);
        boolean usable = promptTokens != null && completionTokens != null && totalTokens != null
                && promptTokens >= 0 && completionTokens >= 0 && totalTokens > 0;
        if (!usable) {
            consumedTokens += reservation.reservedTokens();
            throw exceed(EnumBudgetViolation.USAGE_UNAVAILABLE);
        }
        inputTokens += promptTokens;
        outputTokens += completionTokens;
        consumedTokens += totalTokens;
        if (consumedTokens > definition.maxTotalTokens()) {
            throw exceed(EnumBudgetViolation.TOKEN_BUDGET);
        }
        checkActive();
    }

    // The provider call failed and the real usage is unknown. The reservation is charged as consumed
    // (conservative); the budget is deliberately NOT restored. No violation is raised by itself.
    public synchronized void failModelCall(ModelReservation reservation) {
        releaseReservation(reservation);
        consumedTokens += reservation.reservedTokens();
    }

    private void releaseReservation(ModelReservation reservation) {
        if (reservation == null || reservation.reservedTokens() > reservedTokens) {
            throw exceed(EnumBudgetViolation.INVALID_STATE);
        }
        reservedTokens -= reservation.reservedTokens();
    }

    // ---------------------------------------------- tool calls and records ---------------------------------------- //

    public synchronized void beforeToolCall() {
        checkActive();
        if (toolCalls >= definition.maxToolCalls()) {
            throw exceed(EnumBudgetViolation.TOOL_CALL_LIMIT);
        }
        toolCalls++;
    }

    public synchronized void reserveRecords(int count) {
        checkActive();
        if (count < 1) throw exceed(EnumBudgetViolation.INVALID_STATE);
        int remaining = definition.maxTotalRecords() - returnedRecords - reservedRecords;
        if (count > remaining) {
            throw exceed(EnumBudgetViolation.RECORD_LIMIT);
        }
        reservedRecords += count;
    }

    public synchronized void completeRecords(int reserved, int actual) {
        if (reserved < 1 || reserved > reservedRecords || actual < 0 || actual > reserved) {
            throw exceed(EnumBudgetViolation.INVALID_STATE);
        }
        reservedRecords -= reserved;
        returnedRecords += actual;
        checkActive();
    }

    public synchronized void releaseRecords(int count) {
        if (count < 1 || count > reservedRecords) {
            throw exceed(EnumBudgetViolation.INVALID_STATE);
        }
        reservedRecords -= count;
    }

    // A blocked tool result terminates this execution. The first violation is kept.
    public synchronized ToolResultRejectedException rejectToolResult(EnumToolResultViolation reason) {
        if (toolResultViolation == null) toolResultViolation = reason;
        return new ToolResultRejectedException(toolResultViolation);
    }

    // Sticky violation + cooperative deadline. Does not cancel in-flight HTTP/JDBC work.
    public synchronized void checkActive() {
        if (toolResultViolation != null) throw new ToolResultRejectedException(toolResultViolation);
        if (violation != null) throw new ExecutionBudgetExceededException(violation);
        if (System.nanoTime() - deadlineNanos >= 0) throw exceed(EnumBudgetViolation.DEADLINE);
    }

    private ExecutionBudgetExceededException exceed(EnumBudgetViolation reason) {
        if (violation == null) violation = reason;
        return new ExecutionBudgetExceededException(violation);
    }

    public String getExecutionId() {
        return executionId;
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(
                executionId,
                modelCalls,
                toolCalls,
                returnedRecords,
                reservedRecords,
                inputTokens,
                outputTokens,
                consumedTokens,
                reservedTokens,
                Math.max(0, definition.maxTotalTokens() - consumedTokens - reservedTokens),
                (System.nanoTime() - startedAtNanos) / 1_000_000,
                violation,
                toolResultViolation);
    }

    public record ModelReservation(int estimatedInputTokens, int maxOutputTokens, int reservedTokens) {
    }

    public record Snapshot(
            String executionId,
            int modelCalls,
            int toolCalls,
            int returnedRecords,
            int reservedRecords,
            long inputTokens,
            long outputTokens,
            long totalTokens,
            long reservedTokens,
            long remainingTokens,
            long elapsedMillis,
            EnumBudgetViolation violation,
            EnumToolResultViolation toolResultViolation
    ) {
    }
}
