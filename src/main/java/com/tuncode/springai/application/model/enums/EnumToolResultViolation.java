package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Security violations of a tool result. The value is shown to the end user.
 */
@Getter
@AllArgsConstructor
public enum EnumToolResultViolation {

    TOOL_RESULT_POLICY_MISSING("Bu sorgu için güvenlik kuralı tanımlı olmadığından sonuç gösterilemiyor."),
    EMPTY_TOOL_RESULT("Sorgu servisinden yanıt alınamadı. Lütfen tekrar deneyin."),

    TOOL_RESULT_TOO_LARGE("""
            Sorgu sonucu izin verilen veri boyutunu aştığı için gösterilemiyor.
            Lütfen daha az kayıt isteyin veya filtreyi daraltın."""),

    TOOL_RESULT_TOKEN_LIMIT_EXCEEDED("""
            Sorgu sonucu izin verilen token sınırını aştığı için gösterilemiyor.
            Lütfen daha az kayıt isteyin veya filtreyi daraltın."""),

    INVALID_TOOL_RESULT_JSON("Sorgu sonucu okunamadığı için gösterilemiyor. Geçersiz Format..."),
    INVALID_TOOL_RESULT_SCHEMA("Sorgu sonucu beklenen yapıda olmadığı için gösterilemiyor."),
    RESTRICTED_TOOL_RESULT_FIELD("Sorgu sonucu erişime kapalı bilgi içerdiği için gösterilemiyor."),
    SUSPICIOUS_TOOL_RESULT_CONTENT("Sorgu sonucu güvenlik kontrolünden geçemediği için gösterilemiyor."),
    INJECTION_CLASSIFIER_FAILED("Güvenlik kontrolü şu anda tamamlanamadı. Lütfen daha sonra tekrar deneyin.");

    private final String value;
}
