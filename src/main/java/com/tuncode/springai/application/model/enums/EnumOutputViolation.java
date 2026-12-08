package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Reasons why a final answer is blocked. The value is shown to the end user.
 */
@Getter
@AllArgsConstructor
public enum EnumOutputViolation {

    MISSING_EVIDENCE("Sorunuz bir dava sorgusuna dönüştürülemedi. Lütfen aradığınız kriteri daha açık yazın "
            + "(örneğin dosya numarası, konu veya tutar aralığı)."),
    UNKNOWN_EVIDENCE_REFERENCE("Cevabın dayandığı sorgu sonucu doğrulanamadı. Lütfen sorgunuzu tekrar gönderin."),
    UNKNOWN_RECORD_REFERENCE("Cevapta sorgu sonucunda bulunmayan bir dava kaydı tespit edildiği için "
            + "sonuç gösterilmedi. Lütfen sorgunuzu tekrar gönderin."),
    INCONSISTENT_RESULT_COUNT("Cevaptaki kayıt sayısı sorgu sonucuyla uyuşmadığı için sonuç gösterilmedi. "
            + "Lütfen sorgunuzu tekrar gönderin."),
    RESTRICTED_OUTPUT_FIELD("Cevapta gösterilmesine izin verilmeyen bir bilgi bulunduğu için sonuç gösterilmedi."),
    INVALID_OUTPUT_SCHEMA("Sorgu sonucu işlenirken bir sorun oluştu ve cevap hazırlanamadı. "
            + "Sorun devam ederse sistem yöneticinize başvurun."),
    DUPLICATE_RECORD_REFERENCE("Cevapta aynı dava kaydı birden fazla kez yer aldığı için sonuç gösterilmedi. "
            + "Lütfen sorgunuzu tekrar gönderin."),
    MONETARY_VALUE_MISMATCH("Cevaptaki bir tutar kayıttaki tutarla uyuşmadığı için sonuç gösterilmedi. "
            + "Lütfen sorgunuzu tekrar gönderin."),
    RECORD_VALUE_MISMATCH("Cevaptaki bir dava bilgisi kayıttakiyle uyuşmadığı için sonuç gösterilmedi. "
            + "Lütfen sorgunuzu tekrar gönderin."),
    INCOMPLETE_OUTPUT("Cevap eksik olduğu için sonuç gösterilmedi. Lütfen sorgunuzu tekrar gönderin."),
    INCONSISTENT_PAGINATION("Cevaptaki sayfalama bilgisi sorgu sonucuyla uyuşmadığı için sonuç gösterilmedi. "
            + "Lütfen sorgunuzu tekrar gönderin."),
    UNSUPPORTED_OUTPUT_CLAIM("Cevapta sorgu sonucuna dayanmayan bir bilgi bulunduğu için sonuç gösterilmedi."),
    TRUNCATED_MODEL_RESPONSE("Cevap tamamlanamadan kesildi. Lütfen daha az kayıt isteyin veya filtreleri daraltın."),
    OUTPUT_SIZE_LIMIT_EXCEEDED("Sonuç tek cevapta gösterilemeyecek kadar büyük. Lütfen daha az kayıt isteyin "
            + "veya filtreleri daraltın."),
    UNAUTHORIZED_TOOL_CALL("İstek, izin verilmeyen bir işlem denemesi içerdiği için durduruldu. "
            + "Lütfen sorgunuzu tekrar gönderin.");

    private final String value;
}
