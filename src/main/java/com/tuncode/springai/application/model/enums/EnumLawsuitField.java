package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

/**
 * Whitelist Fields of Lawsuit.
 * LLM only uses these fields.
 */
@Getter
@AllArgsConstructor
public enum EnumLawsuitField {

    ID("id", Long.class),

    FILE_NO("fileNo", String.class),

    TOPIC("topic", String.class),

    AMOUNT("amount", BigDecimal.class),

    FINALIZED_AMOUNT("finalizedAmount", BigDecimal.class),

    PAID_AMOUNT("paidAmount", BigDecimal.class);

    private final String propertyName;
    private final Class<?> javaType;

}
