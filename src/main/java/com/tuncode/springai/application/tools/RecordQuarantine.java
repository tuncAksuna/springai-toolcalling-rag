package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.exception.ToolResultRejectedException;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition.ToolRule;
import com.tuncode.springai.application.model.enums.EnumSuspiciousRecordAction;
import com.tuncode.springai.application.model.enums.EnumToolResultViolation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

/**
 * Removes flagged records from one parsed tool result. One instance per approval, never shared.
 * Too many flagged records, or any flagged text outside the records, still rejects the whole result.
 */
final class RecordQuarantine {

    private final ArrayNode records;
    private final String recordsField;
    private final int originalCount;
    private final double maxRatio;
    private int quarantined;

    private RecordQuarantine(ArrayNode records, String recordsField, double maxRatio) {
        this.records = records;
        this.recordsField = recordsField;
        this.originalCount = records == null ? 0 : records.size();
        this.maxRatio = maxRatio;
    }

    // Called after the schema check; a non-array records field is still rejected here.
    static RecordQuarantine of(JsonNode root, ToolRule rule) {
        if (rule.onSuspiciousRecord() != EnumSuspiciousRecordAction.QUARANTINE)
            return new RecordQuarantine(null, null, 0);
        if (!(root.get(rule.recordsField()) instanceof ArrayNode array))
            throw new ToolResultRejectedException(EnumToolResultViolation.INVALID_TOOL_RESULT_SCHEMA);
        return new RecordQuarantine(array, rule.recordsField(), rule.maxQuarantineRatio());
    }

    private static ToolResultRejectedException suspicious() {
        return new ToolResultRejectedException(EnumToolResultViolation.SUSPICIOUS_TOOL_RESULT_CONTENT);
    }

    boolean enabled() {
        return records != null;
    }

    List<JsonNode> records() {
        return records == null ? List.of() : StreamSupport.stream(records.spliterator(), false).toList();
    }

    // Copy of the result without the records, so the remaining text can be screened as a whole.
    JsonNode outsideRecords(JsonNode root) {
        JsonNode copy = root.deepCopy();
        if (enabled() && copy instanceof ObjectNode object) object.remove(recordsField);
        return copy;
    }

    // Indexes are positions in the current records array; the ratio is measured against the original size.
    void quarantine(Collection<Integer> indexes) {
        if (indexes.isEmpty()) return;
        if (!enabled()) throw suspicious();
        indexes.stream().distinct().sorted(Comparator.reverseOrder()).forEach(index -> records.remove((int) index));
        quarantined += (int) indexes.stream().distinct().count();
        if (quarantined > maxRatio * originalCount) throw suspicious();
    }

    int count() {
        return quarantined;
    }
}
