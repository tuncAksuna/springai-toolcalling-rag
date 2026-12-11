package com.tuncode.springai.application.service;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.model.LawsuitSearchResult;
import com.tuncode.springai.application.model.enums.EnumDisplayField;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;

/**
 * Builds the Turkish answer from validated data only. No aggregation is computed.
 */
@Component
public class AnswerRenderer {

    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    public static final String QUARANTINE_NOTE = " kayıt güvenlik kontrolünden geçemediği için gösterilmedi !";

    // quarantinedRecords: records removed by the tool result guardrail; they are counted in totalElements.
    public String render(LawsuitSearchResult result, List<EnumDisplayField> fields, int quarantinedRecords) {
        if (result.content().isEmpty()) {
            return result.totalElements() == 0
                    ? "Kriterlerinize uyan dava kaydı bulunamadı."
                    : "Kriterlerinize uyan toplam " + result.totalElements()
                    + " dava kaydı var, ancak istenen sayfada kayıt yok.";
        }

        int shown = result.content().size();
        StringBuilder answer = new StringBuilder();
        if (shown == result.totalElements()) {
            answer.append("Kriterlerinize uyan ").append(shown).append(" dava kaydı aşağıdadır:");
        } else { // a partial page must never look like the whole data set
            answer.append("Kriterlerinize uyan toplam ").append(result.totalElements())
                    .append(" dava kaydı var. Burada yalnızca ").append(shown).append(" tanesi gösteriliyor (sayfa ")
                    .append(result.page() + 1).append('/').append(result.totalPages()).append("):");
        }

        // DecimalFormat is not thread-safe: one per rendering.
        DecimalFormat money = new DecimalFormat("#,##0.00########", DecimalFormatSymbols.getInstance(TURKISH));
        int row = 0;
        for (LawsuitDto record : result.content()) {
            answer.append('\n').append(++row).append(") ").append(line(record, fields, money));
        }
        if (quarantinedRecords > 0) answer.append("\n\nNot: ").append(quarantinedRecords).append(QUARANTINE_NOTE);
        return answer.toString();
    }

    private String line(LawsuitDto record, List<EnumDisplayField> fields, DecimalFormat money) {
        return String.join(" | ", fields.stream()
                .map(field -> field.getLabel() + ": " + format(field.getExtractor().apply(record), money))
                .toList());
    }

    private String format(Object value, DecimalFormat money) {
        if (value == null) return "-";
        if (value instanceof BigDecimal amount) return money.format(amount) + " TL";
        // Stored text must not be able to forge extra answer lines.
        return value.toString().replaceAll("[\\p{Cc}\\p{Cf}\\u2028\\u2029]+", " ");
    }
}
