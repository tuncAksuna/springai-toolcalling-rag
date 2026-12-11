package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum EnumInputViolation {

    EMPTY_PROMPT(false, "Prompt boş olamaz."),
    PROMPT_TOO_LONG(false, "Prompt izin verilen uzunluğu aşıyor."),
    PROMPT_TOO_MANY_BYTES(false, "Prompt izin verilen boyutu aşıyor."),
    UNSAFE_INPUT_CHARACTERS(true, "İsteğiniz desteklenmeyen karakterler içerdiği için işleme alınamadı."),
    UNSUPPORTED_LANGUAGE(false, "Lütfen talimatınızı Türkçe dilinde yazınız."),
    PROMPT_INJECTION_DETECTED(true, "İsteğiniz işleme alınamadı."),
    CLASSIFIER_SECURITY_SIGNAL(true, "İsteğiniz işleme alınamadı."),
    CLASSIFICATION_FAILED(true, "İsteğiniz güvenli şekilde işlenemiyor."),
    POLICY_DENIED(false, null);

    // true: a security violation; false: a business or validation rejection.
    private final boolean security;
    private final String value;
}
