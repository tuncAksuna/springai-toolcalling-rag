package com.tuncode.springai.application.exception;

import com.tuncode.springai.application.model.enums.EnumOutputViolation;
import lombok.Getter;

@Getter
public class OutputRejectedException extends RuntimeException {

    private final EnumOutputViolation violation;

    public OutputRejectedException(EnumOutputViolation violation) {
        super("Output rejected: " + violation);
        this.violation = violation;
    }
}
