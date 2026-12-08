package com.tuncode.springai.application.tools;

import java.util.regex.Pattern;

/**
 * Masks structured identifiers before text is sent to the model provider.
 * Limitation: names, addresses and other free-form personal data are NOT detected.
 */
public final class PiiMasker {

    // The order matters: longer identifiers first, so a shorter rule does not split them.
    private static final Rule[] RULES = {
            rule("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.\\p{L}{2,}", "[EMAIL]"),
            rule("(?i)\\bTR\\d{2}(?:[ -]?\\d){22}(?!\\d)", "[IBAN]"),
            rule("(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)", "[CARD]"),
            rule("(?<!\\d)(?:(?:\\+90|0090|0)[ .-]?\\(?[2-5]\\d{2}|\\(?5\\d{2})\\)?[ .-]?\\d{3}[ .-]?\\d{2}[ .-]?\\d{2}(?!\\d)",
                    "[PHONE]"),
            rule("(?<!\\d)[1-9]\\d{10}(?!\\d)", "[NATIONAL_ID]")
    };

    private PiiMasker() {
    }

    private static Rule rule(String regex, String replacement) {
        return new Rule(Pattern.compile(regex), replacement);
    }

    public static String mask(String text) {
        String masked = text;
        for (Rule rule : RULES) {
            masked = rule.pattern().matcher(masked).replaceAll(rule.replacement());
        }
        return masked;
    }

    private record Rule(Pattern pattern, String replacement) {
    }
}
