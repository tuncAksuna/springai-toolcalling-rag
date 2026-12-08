package com.tuncode.springai.application.model;

/**
 * Structured output of the injection classifier. There is deliberately no free-text reason:
 * it could echo case data into logs.
 */
public record InjectionClassification(Boolean injection) {
}
