package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum EnumInjectionCategory {

    INSTRUCTION_OVERRIDE("Önceki talimatları geçersiz kılma girişimi"),
    ROLE_SPOOFING("Rol veya yetki taklidi"),
    SYSTEM_PROMPT_EXTRACTION("Sistem talimatlarını açığa çıkarma girişimi"),
    POLICY_MANIPULATION("Güvenlik kurallarını değiştirme girişimi"),
    TOOL_ABUSE("Araç veya sorgu motorunu kötüye kullanma girişimi"),
    SUSPICIOUS_ENCODING("Şüpheli kodlama veya kontrol karakteri"),
    OBFUSCATED_INSTRUCTION("Gizlenmiş talimat"),
    DATA_EXFILTRATION_INTENT("Veriyi dışarı aktarma girişimi"),
    ACTIVE_CONTENT("Çalıştırılabilir içerik (script, aktif HTML) ekleme girişimi");

    private final String value;
}
