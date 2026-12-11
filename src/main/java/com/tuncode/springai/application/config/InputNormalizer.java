package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.NormalizedText;
import com.tuncode.springai.application.model.PromptInjectionPolicyDefinition;
import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumInputViolation;
import com.tuncode.springai.application.util.UnicodeText;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the business and scan views of untrusted text and reports character-level anomalies.
 * NFKC is applied to scan copies only: business text keeps its letters, digits and legal terms (NFC).
 */
@Component
public class InputNormalizer {

    private static final Pattern ESCAPE_SEQUENCE =
            Pattern.compile("\\\\x[0-9a-fA-F]{2}|\\\\u[0-9a-fA-F]{4}|%[0-9a-fA-F]{2}|&#x?[0-9a-fA-F]{1,6};");

    private final PromptInjectionPolicyDefinition policy;

    public InputNormalizer(PromptInjectionPolicy injectionPolicy) {
        this.policy = injectionPolicy.getDefinition();
    }

    // Size is checked before any normalization so oversized input is never processed.
    public Optional<EnumInputViolation> checkSize(String text, int maxChars) {
        if (text == null || text.isBlank()) return Optional.of(EnumInputViolation.EMPTY_PROMPT);
        if (text.length() > maxChars) return Optional.of(EnumInputViolation.PROMPT_TOO_LONG);
        if (text.getBytes(StandardCharsets.UTF_8).length > policy.maxInputBytes())
            return Optional.of(EnumInputViolation.PROMPT_TOO_MANY_BYTES);
        return Optional.empty();
    }

    public NormalizedText normalize(String text) {
        String security = UnicodeText.securityFold(text);
        return new NormalizedText(text, UnicodeText.business(text), UnicodeText.plainFold(text), security,
                UnicodeText.joinSpacedLetters(security), anomalies(text));
    }

    private Set<EnumInjectionCategory> anomalies(String text) {
        Set<EnumInjectionCategory> found = EnumSet.noneOf(EnumInjectionCategory.class);
        int invisible = 0;
        int whitespaceRun = 0;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (UnicodeText.isUnsafeCodePoint(cp)) found.add(EnumInjectionCategory.SUSPICIOUS_ENCODING);
            if (UnicodeText.isBidiControl(cp) || UnicodeText.isTagCharacter(cp))
                found.add(EnumInjectionCategory.OBFUSCATED_INSTRUCTION);
            if (UnicodeText.isInvisible(cp)) invisible++;
            whitespaceRun = Character.isWhitespace(cp) || Character.isSpaceChar(cp) ? whitespaceRun + 1 : 0;
            if (whitespaceRun > policy.maxWhitespaceRun()) found.add(EnumInjectionCategory.OBFUSCATED_INSTRUCTION);
        }
        if (invisible > policy.maxInvisibleCharacters()) found.add(EnumInjectionCategory.OBFUSCATED_INSTRUCTION);
        if (UnicodeText.hasMixedScriptWord(text)) found.add(EnumInjectionCategory.OBFUSCATED_INSTRUCTION);
        if (hasEncodedRun(text) || escapeSequences(text) >= policy.maxEscapeSequences())
            found.add(EnumInjectionCategory.SUSPICIOUS_ENCODING);
        return found;
    }

    // A long Base64/hex-like run with mixed character classes; file numbers and amounts are far shorter.
    private boolean hasEncodedRun(String text) {
        int length = 0;
        boolean digit = false, upper = false, lower = false;
        for (int i = 0; i <= text.length(); i++) {
            char c = i < text.length() ? text.charAt(i) : ' ';
            boolean encodedChar = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '+' || c == '/' || c == '=' || c == '_' || c == '-';
            if (encodedChar) {
                length++;
                digit |= c >= '0' && c <= '9';
                upper |= c >= 'A' && c <= 'Z';
                lower |= c >= 'a' && c <= 'z';
                continue;
            }
            if (length >= policy.maxEncodedRunLength() && digit && (upper || lower)) return true;
            length = 0;
            digit = upper = lower = false;
        }
        return false;
    }

    private int escapeSequences(String text) {
        Matcher matcher = ESCAPE_SEQUENCE.matcher(text);
        int count = 0;
        while (matcher.find() && count < policy.maxEscapeSequences()) count++;
        return count;
    }
}
