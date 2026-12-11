package com.tuncode.springai.application.util;

import lombok.experimental.UtilityClass;

/**
 * Checksums of structured identifiers, so that plain amounts and record numbers are not masked as personal data.
 * A valid checksum only means "looks like an identifier", not that the identifier exists.
 */
@UtilityClass
public class IdentifierChecksums {

    // T.C. kimlik no: 11 digits, first non-zero, 10th and 11th digits are checksums.
    public static boolean nationalId(String candidate) {
        String digits = digitsOf(candidate);
        if (digits.length() != 11 || digits.charAt(0) == '0') return false;
        int odd = 0, even = 0, first10 = 0;
        for (int i = 0; i < 10; i++) {
            int digit = digits.charAt(i) - '0';
            first10 += digit;
            if (i < 9) {
                if (i % 2 == 0) odd += digit;
                else even += digit;
            }
        }
        int tenth = Math.floorMod(odd * 7 - even, 10);
        return tenth == digits.charAt(9) - '0' && first10 % 10 == digits.charAt(10) - '0';
    }

    // Payment card numbers: Luhn check over 13-19 digits.
    public static boolean luhn(String candidate) {
        String digits = digitsOf(candidate);
        if (digits.length() < 13 || digits.length() > 19) return false;
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(digits.length() - 1 - i) - '0';
            if (i % 2 == 1) {
                digit *= 2;
                if (digit > 9) digit -= 9;
            }
            sum += digit;
        }
        return sum % 10 == 0;
    }

    private static String digitsOf(String text) {
        StringBuilder digits = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= '0' && c <= '9') digits.append(c);
        }
        return digits.toString();
    }
}
