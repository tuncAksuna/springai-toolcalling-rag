package com.tuncode.springai.application.exception;

import com.tuncode.springai.application.model.enums.EnumQueryPlanViolation;
import lombok.Getter;

/**
 * A search plan refused before the database. It is an invalid request, so the model may correct it and retry
 * within the tool call budget; the message carries only the violation code, never a filter value.
 */
@Getter
public class QueryPlanRejectedException extends IllegalArgumentException {

    private final EnumQueryPlanViolation violation;

    public QueryPlanRejectedException(EnumQueryPlanViolation violation) {
        super("Invalid search plan: " + violation.name());
        this.violation = violation;
    }
}
