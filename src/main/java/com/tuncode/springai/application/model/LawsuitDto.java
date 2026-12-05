package com.tuncode.springai.application.model;

import java.math.BigDecimal;

public record LawsuitDto(
        Long id,
        String fileNo,
        String topic,
        BigDecimal amount,
        BigDecimal finalizedAmount,
        BigDecimal paidAmount
) {
}
