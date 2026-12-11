package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumInjectionCategory;

import java.util.Set;

public record NormalizedText(String original,
                             String business,
                             String plain,
                             String security,
                             String compact,
                             Set<EnumInjectionCategory> anomalies) {

    public NormalizedText {
        anomalies = Set.copyOf(anomalies);
    }

    @Override
    public String toString() {
        return "NormalizedText[redacted, anomalies=" + anomalies + "]";
    }
}
