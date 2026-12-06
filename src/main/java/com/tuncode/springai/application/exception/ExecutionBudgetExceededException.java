package com.tuncode.springai.application.exception;

import com.tuncode.springai.application.model.enums.EnumBudgetViolation;

public class ExecutionBudgetExceededException extends RuntimeException {

    private final EnumBudgetViolation violation;

    public ExecutionBudgetExceededException(EnumBudgetViolation violation) {
        super(violation.name());
        this.violation = violation;
    }

    public EnumBudgetViolation getViolation() {
        return violation;
    }
}
