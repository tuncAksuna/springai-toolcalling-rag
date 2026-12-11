package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumScreeningStatus;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Validated tool results of ONE user request. Never a Spring bean, never shared between requests.
 * It proves that the shown data came from an approved tool result, not that the model chose the right filters.
 */
@RequiredArgsConstructor
public class ExecutionEvidence {

    public static final String CONTEXT_KEY = "ai.execution.evidence";

    private final String executionId;
    private final int maxEntries;
    private final List<Entry> entries = new ArrayList<>();
    private int sequence;
    private boolean executionInFlight;
    private Integer requestedRecordCount;

    public static ExecutionEvidence resolve(Map<String, Object> context) {
        if (context != null && context.get(CONTEXT_KEY) instanceof ExecutionEvidence evidence) return evidence;
        throw new IllegalStateException("Execution evidence is missing from the context.");
    }

    // Atomic check-and-set: only one search may run, and none after a verified one (also for concurrent callers).
    public synchronized boolean tryBeginExecution() {
        if (executionInFlight || hasVerified()) return false;
        executionInFlight = true;
        return true;
    }

    public synchronized void endExecution() {
        executionInFlight = false;
    }

    // Record count the user asked for, set by the input guardrail from the classification; null when not stated.
    public synchronized void setRequestedRecordCount(Integer requestedRecordCount) {
        this.requestedRecordCount = requestedRecordCount;
    }

    public synchronized Integer requestedRecordCount() {
        return requestedRecordCount;
    }

    // Issued by the backend before approval, so the id can be part of the payload the model sees.
    public synchronized String generateId() {
        return executionId + ":ev-" + (++sequence);
    }

    // Only for results that passed the tool result guardrail (the masked copy, never the raw or a rejected result).
    // arguments = the query the model asked for; it is kept for traceability and never logged.
    public synchronized void recordVerified(String evidenceId, String toolName, String approvedResult,
                                            String arguments, Provenance provenance) {
        add(new Entry(evidenceId, toolName, Status.VERIFIED, approvedResult, arguments, provenance));
    }

    // A failed call keeps no content and no exception text.
    public synchronized void recordFailure(String toolName, boolean invalidRequest) {
        add(new Entry(generateId(), toolName, invalidRequest ? Status.INVALID_REQUEST : Status.FAILED,
                null, null, null));
    }

    public synchronized boolean hasVerified() {
        return entries.stream().anyMatch(entry -> entry.status() == Status.VERIFIED);
    }

    public synchronized List<Entry> entries() {
        return List.copyOf(entries);
    }

    public synchronized Optional<Entry> find(String evidenceId) {
        return entries.stream().filter(entry -> entry.evidenceId().equals(evidenceId)).findFirst();
    }

    private void add(Entry entry) {
        if (entries.size() >= maxEntries) throw new IllegalStateException("Evidence limit exceeded.");
        entries.add(entry);
    }

    public enum Status {VERIFIED, INVALID_REQUEST, FAILED}

    /**
     * Where a verified result came from and which policies approved it. The framework exposes no tool call id,
     * so the evidence id issued by the backend is the invocation reference.
     */
    public record Provenance(String executionId, String toolResultPolicyVersion, String injectionPolicyVersion,
                             EnumScreeningStatus screening, int quarantinedRecords, Instant verifiedAt) {
    }

    public record Entry(String evidenceId, String toolName, Status status, String result, String arguments,
                        Provenance provenance) {
        @Override
        public String toString() {
            return "Entry[" + evidenceId + ", " + toolName + ", " + status + "]";
        }
    }
}
