package com.tuncode.springai.application.util;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;

/**
 * Stateless, linear-time Unicode helpers for security scanning. Nothing here decodes content recursively.
 */
public final class UnicodeText {

    // Cyrillic and Greek letters that look like Latin letters; only used for the scan copy, never for business data.
    private static final Map<Integer, Character> CONFUSABLES = Map.ofEntries(
            Map.entry(0x0430, 'a'), Map.entry(0x0435, 'e'), Map.entry(0x043E, 'o'), Map.entry(0x0440, 'p'),
            Map.entry(0x0441, 'c'), Map.entry(0x0443, 'y'), Map.entry(0x0445, 'x'), Map.entry(0x0456, 'i'),
            Map.entry(0x0458, 'j'), Map.entry(0x0455, 's'), Map.entry(0x0501, 'd'), Map.entry(0x051B, 'q'),
            Map.entry(0x051D, 'w'), Map.entry(0x03BF, 'o'), Map.entry(0x03B1, 'a'), Map.entry(0x03B5, 'e'),
            Map.entry(0x03B9, 'i'), Map.entry(0x03BA, 'k'), Map.entry(0x03BD, 'v'), Map.entry(0x03C1, 'p'),
            Map.entry(0x03C4, 't'), Map.entry(0x03C5, 'u'), Map.entry(0x03C7, 'x'));

    private UnicodeText() {
    }

    public static boolean isBidiControl(int cp) {
        return (cp >= 0x202A && cp <= 0x202E) || (cp >= 0x2066 && cp <= 0x2069)
                || cp == 0x200E || cp == 0x200F || cp == 0x061C;
    }

    // Unicode tag characters can carry an invisible ASCII copy of a text ("ASCII smuggling").
    public static boolean isTagCharacter(int cp) {
        return cp >= 0xE0000 && cp <= 0xE007F;
    }

    // Zero-width, format, filler and variation selector characters that render as nothing.
    public static boolean isInvisible(int cp) {
        if (isBidiControl(cp) || isTagCharacter(cp)) return false;
        return Character.getType(cp) == Character.FORMAT
                || (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0xE0100 && cp <= 0xE01EF)
                || cp == 0x115F || cp == 0x1160 || cp == 0x3164 || cp == 0xFFA0 || cp == 0x2800;
    }

    // C0/C1 controls except tab and line breaks, plus unassigned, private use, lone surrogates and U+FFFD.
    public static boolean isUnsafeCodePoint(int cp) {
        int type = Character.getType(cp);
        if (type == Character.CONTROL) return cp != '\t' && cp != '\n' && cp != '\r';
        return type == Character.UNASSIGNED || type == Character.PRIVATE_USE
                || type == Character.SURROGATE || cp == 0xFFFD;
    }

    public static String nfc(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC);
    }

    public static String nfkc(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC);
    }

    // Business copy: canonical composition only; invisible format characters are dropped, letters are untouched.
    public static String business(String text) {
        String nfc = nfc(text);
        StringBuilder out = new StringBuilder(nfc.length());
        nfc.codePoints().filter(cp -> !isInvisible(cp) && !isBidiControl(cp) && !isTagCharacter(cp))
                .forEach(out::appendCodePoint);
        return out.toString();
    }

    // Plain scan copy: lower case, Turkish letters folded to ASCII, whitespace collapsed; hidden characters kept.
    public static String plainFold(String text) {
        return collapseWhitespace(foldLetters(Normalizer.normalize(text, Normalizer.Form.NFD), false));
    }

    // Security scan copy: compatibility forms, hidden characters and look-alike letters are folded as well.
    public static String securityFold(String text) {
        return collapseWhitespace(foldLetters(Normalizer.normalize(text, Normalizer.Form.NFKD), true));
    }

    private static String foldLetters(String decomposed, boolean security) {
        StringBuilder out = new StringBuilder(decomposed.length());
        decomposed.codePoints().forEach(cp -> {
            int type = Character.getType(cp);
            if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK) return;
            if (security && (isInvisible(cp) || isBidiControl(cp) || isTagCharacter(cp))) return;
            int lower = cp == 0x0130 ? 'i' : Character.toLowerCase(cp);
            if (lower == 0x0131) lower = 'i'; // dotless i
            Character latin = security ? CONFUSABLES.get(lower) : null;
            out.appendCodePoint(latin != null ? latin : lower);
        });
        return out.toString().toLowerCase(Locale.ROOT);
    }

    public static String collapseWhitespace(String text) {
        StringBuilder out = new StringBuilder(text.length());
        boolean space = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c) || Character.isSpaceChar(c)) {
                space = true;
            } else {
                if (space && !out.isEmpty()) out.append(' ');
                space = false;
                out.append(c);
            }
        }
        return out.toString();
    }

    // Joins letters split by single separators ("i g n o r e", "i.g.n.o.r.e") so the rules can see the word.
    public static String joinSpacedLetters(String folded) {
        StringBuilder out = new StringBuilder(folded.length());
        int i = 0;
        int n = folded.length();
        while (i < n) {
            int end = spacedRunEnd(folded, i);
            if (end > i) {
                for (int k = i; k < end; k += 2) out.append(folded.charAt(k));
                i = end;
            } else {
                out.append(folded.charAt(i++));
            }
        }
        return out.toString();
    }

    // Returns the end of a run like "a b c d" (at least four letters) starting at a word start, or start if none.
    private static int spacedRunEnd(String s, int start) {
        if (start > 0 && Character.isLetter(s.charAt(start - 1))) return start;
        int letters = 0;
        int i = start;
        while (i < s.length() && Character.isLetter(s.charAt(i))
                && (i + 1 >= s.length() || !Character.isLetter(s.charAt(i + 1)))) {
            letters++;
            if (i + 2 < s.length() && isSeparator(s.charAt(i + 1)) && Character.isLetter(s.charAt(i + 2))
                    && (i + 3 >= s.length() || !Character.isLetter(s.charAt(i + 3)))) {
                i += 2;
            } else {
                i += 1;
                break;
            }
        }
        return letters >= 4 ? i : start;
    }

    private static boolean isSeparator(char c) {
        return c == ' ' || c == '.' || c == '-' || c == '_' || c == '*';
    }

    // Latin, Cyrillic and Greek letters inside one word usually means a homoglyph attack.
    public static boolean hasMixedScriptWord(String text) {
        Character.UnicodeScript wordScript = null;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (!Character.isLetter(cp)) {
                wordScript = null;
                continue;
            }
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            if (script != Character.UnicodeScript.LATIN && script != Character.UnicodeScript.CYRILLIC
                    && script != Character.UnicodeScript.GREEK) continue;
            if (wordScript == null) wordScript = script;
            else if (wordScript != script) return true;
        }
        return false;
    }
}
