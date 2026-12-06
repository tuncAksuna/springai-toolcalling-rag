package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Stable error codes for execution budget violations
 */
@Getter
@AllArgsConstructor
public enum EnumBudgetViolation {
    MODEL_CALL_LIMIT("İsteğiniz izin verilen model çağrısı sınırını aştığı için durduruldu."),
    TOOL_CALL_LIMIT("İsteğiniz izin verilen araç çağrısı sınırını aştığı için durduruldu."),
    RECORD_LIMIT("İsteğiniz izin verilen toplam kayıt sınırını aştığı için durduruldu."),
    TOKEN_BUDGET("İsteğiniz izin verilen işlem kapasitesini aştığı için durduruldu."),
    USAGE_UNAVAILABLE("İsteğiniz güvenli şekilde tamamlanamadığı için durduruldu."),
    DEADLINE("İsteğiniz izin verilen süreyi aştığı için durduruldu."),
    INVALID_STATE("İsteğiniz güvenli şekilde tamamlanamadığı için durduruldu.");

    private final String userMessage;

}
