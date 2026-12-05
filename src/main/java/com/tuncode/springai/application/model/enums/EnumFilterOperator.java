package com.tuncode.springai.application.model.enums;

/**
 * The LLM will convert natural language expressions into these operators for "Dynamic Tool Calling"
 */
public enum EnumFilterOperator {

    EQUALS,
    NOT_EQUALS,
    GREATER_THAN,
    GREATER_THAN_OR_EQUALS,
    LESS_THAN,
    LESS_THAN_OR_EQUALS,
    BETWEEN,
    CONTAINS,
    STARTS_WITH,
    ENDS_WITH,
    IN,
    IS_NULL,
    IS_NOT_NULL
}
