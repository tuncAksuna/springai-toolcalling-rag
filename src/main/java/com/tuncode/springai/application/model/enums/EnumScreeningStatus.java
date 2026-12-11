package com.tuncode.springai.application.model.enums;

/**
 * How an approved tool result was screened for injection. Passing a screen is not proof that the content is safe.
 */
public enum EnumScreeningStatus {
    NOT_CONFIGURED,
    DETERMINISTIC_PASSED,
    DETERMINISTIC_AND_SEMANTIC_PASSED
}
