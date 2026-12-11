package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumInjectionSource;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Immutable prompt injection policy shared by the direct and the indirect guardrail.
 * Invalid or weakened settings fail at startup instead of silently disabling a protection.
 */
public record PromptInjectionPolicyDefinition(
        String version,
        String enforcementMode,
        int maxInputBytes,
        int maxInvisibleCharacters,
        int maxWhitespaceRun,
        int maxEncodedRunLength,
        int maxEscapeSequences,
        List<Rule> rules
) {

    // Text rules must cover these categories; the others come from the normalizer.
    private static final Set<EnumInjectionCategory> TEXT_CATEGORIES = EnumSet.of(
            EnumInjectionCategory.INSTRUCTION_OVERRIDE, EnumInjectionCategory.ROLE_SPOOFING,
            EnumInjectionCategory.SYSTEM_PROMPT_EXTRACTION, EnumInjectionCategory.POLICY_MANIPULATION,
            EnumInjectionCategory.TOOL_ABUSE, EnumInjectionCategory.DATA_EXFILTRATION_INTENT,
            EnumInjectionCategory.ACTIVE_CONTENT);
    // Unbounded wildcards or quantified groups are refused: they are the usual ReDoS shapes.
    private static final Pattern UNSAFE_REGEX = Pattern.compile("\\.[*+]|\\)[*+{]");
    private static final int MAX_PATTERN_LENGTH = 400;

    public PromptInjectionPolicyDefinition {
        require(version != null && !version.isBlank(), "version is required");
        require("BLOCK".equals(enforcementMode), "only enforcementMode BLOCK is supported");
        require(maxInputBytes > 0 && maxInputBytes <= 65536, "maxInputBytes must be 1..65536");
        require(maxInvisibleCharacters >= 0 && maxInvisibleCharacters <= 10, "maxInvisibleCharacters must be 0..10");
        require(maxWhitespaceRun >= 2 && maxWhitespaceRun <= 200, "maxWhitespaceRun must be 2..200");
        require(maxEncodedRunLength >= 16 && maxEncodedRunLength <= 512, "maxEncodedRunLength must be 16..512");
        require(maxEscapeSequences >= 1 && maxEscapeSequences <= 50, "maxEscapeSequences must be 1..50");
        require(rules != null && !rules.isEmpty(), "rules cannot be empty");
        rules = List.copyOf(rules);

        Set<String> ids = new HashSet<>();
        Set<EnumInjectionCategory> covered = EnumSet.noneOf(EnumInjectionCategory.class);
        for (Rule rule : rules) {
            require(ids.add(rule.id()), "duplicate rule id: " + rule.id());
            covered.add(rule.category());
        }
        require(covered.containsAll(TEXT_CATEGORIES), "every text category needs at least one rule");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Invalid prompt-injection-policy.json: " + message);
    }

    public record Rule(String id, EnumInjectionCategory category, Set<EnumInjectionSource> sources, String pattern) {

        public Rule {
            require(id != null && !id.isBlank(), "rule id is required");
            require(category != null && TEXT_CATEGORIES.contains(category), "invalid category in rule " + id);
            require(sources != null && !sources.isEmpty(), "sources cannot be empty in rule " + id);
            require(pattern != null && !pattern.isBlank() && pattern.length() <= MAX_PATTERN_LENGTH,
                    "pattern is missing or too long in rule " + id);
            require(!UNSAFE_REGEX.matcher(pattern).find(), "unbounded quantifier in rule " + id);
            try {
                Pattern.compile(pattern);
            } catch (PatternSyntaxException exception) {
                throw new IllegalStateException("Invalid prompt-injection-policy.json: bad pattern in rule " + id);
            }
            sources = Set.copyOf(sources);
        }
    }
}
