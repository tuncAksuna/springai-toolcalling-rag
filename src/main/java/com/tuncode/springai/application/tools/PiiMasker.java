package com.tuncode.springai.application.tools;

import com.tuncode.springai.application.util.IdentifierChecksums;
import com.tuncode.springai.application.util.UnicodeText;

import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Masks structured identifiers before text is sent to the model provider.
 * Limitation: names, addresses, health data, professional secrets and contextual personal data are NOT detected.
 */
public final class PiiMasker {

    // The order matters: longer identifiers first, so a shorter rule does not split them.
    // Card and national id numbers need a valid checksum, so amounts such as 10000000000 TL stay readable.
    private static final Rule[] RULES = {
            rule("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.\\p{L}{2,}", "[EMAIL]", null),
            rule("(?i)\\bTR\\d{2}(?:[ -]?\\d){22}(?!\\d)", "[IBAN]", null),
            rule("(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)", "[CARD]", IdentifierChecksums::luhn),
            rule("(?<!\\d)(?:(?:\\+90|0090|0)[ .-]?\\(?[2-5]\\d{2}|\\(?5\\d{2})\\)?[ .-]?\\d{3}[ .-]?\\d{2}[ .-]?\\d{2}(?!\\d)",
                    "[PHONE]", null),
            rule("(?<!\\d)[1-9]\\d{10}(?!\\d)", "[NATIONAL_ID]", IdentifierChecksums::nationalId)
    };

    private PiiMasker() {
    }

    private static Rule rule(String regex, String replacement, Predicate<String> checksum) {
        return new Rule(Pattern.compile(regex), replacement, checksum);
    }

    public static String mask(String text) {
        String masked = text;
        for (Rule rule : RULES) {
            masked = rule.pattern().matcher(masked).replaceAll(match ->
                    rule.checksum() == null || rule.checksum().test(match.group())
                            ? rule.replacement() : Matcher.quoteReplacement(match.group()));
        }
        return masked;
    }

    // Business text keeps NFC; NFKC is used only if it reveals an identifier hidden in compatibility forms (e.g. fullwidth digits).
    public static String maskEffective(String text) {
        String business = UnicodeText.business(text);
        String compatible = UnicodeText.nfkc(business);
        if (!compatible.equals(business)) {
            String maskedCompatible = mask(compatible);
            if (!maskedCompatible.equals(compatible)) return maskedCompatible;
        }
        return mask(business);
    }

    private record Rule(Pattern pattern, String replacement, Predicate<String> checksum) {
    }
}
