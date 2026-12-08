package com.tuncode.springai.application.exception;

import com.tuncode.springai.application.model.enums.EnumToolResultViolation;
import lombok.Getter;

@Getter
public class ToolResultRejectedException extends RuntimeException {

    private final EnumToolResultViolation violation;

    public ToolResultRejectedException(EnumToolResultViolation violation) {
        super("Tool result rejected: " + violation);
        this.violation = violation;
    }

    public String getUserMessage() {
        return violation.getValue();
    }
}
