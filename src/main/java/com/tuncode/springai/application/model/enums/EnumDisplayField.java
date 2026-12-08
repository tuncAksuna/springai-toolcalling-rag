package com.tuncode.springai.application.model.enums;

import com.tuncode.springai.application.model.LawsuitDto;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.function.Function;

/**
 * Closed list of record fields that can be shown to the user. Values always come from the DTO.
 */
@Getter
@AllArgsConstructor
public enum EnumDisplayField {

    FILE_NO("fileNo", "Dosya No", false, LawsuitDto::fileNo),
    TOPIC("topic", "Konu", false, LawsuitDto::topic),
    AMOUNT("amount", "Dava Tutarı", true, LawsuitDto::amount),
    FINALIZED_AMOUNT("finalizedAmount", "Kesinleşen Tutar", true, LawsuitDto::finalizedAmount),
    PAID_AMOUNT("paidAmount", "Ödenen Tutar", true, LawsuitDto::paidAmount);

    private final String jsonName;
    private final String label;
    private final boolean monetary;
    private final Function<LawsuitDto, Object> extractor;
}
