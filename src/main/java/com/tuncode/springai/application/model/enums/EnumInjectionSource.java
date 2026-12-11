package com.tuncode.springai.application.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum EnumInjectionSource {

    USER_PROMPT("Kullanıcı girdisi"),
    TOOL_RESULT("Araç sonucu");

    private final String value;
}
