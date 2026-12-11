package com.tuncode.springai.application.model.enums;

/**
 * Why a model-proposed search plan was refused before reaching the database.
 */
public enum EnumQueryPlanViolation {
    INVALID_FILTER,
    INVALID_NUMERIC_VALUE,
    MONETARY_VALUE_OUT_OF_RANGE,
    INVALID_TEXT_VALUE,
    DUPLICATE_FILTER,
    DUPLICATE_VALUE,
    CONTRADICTORY_FILTERS,
    DUPLICATE_SORT_FIELD,
    RESULT_WINDOW_EXCEEDED
}
