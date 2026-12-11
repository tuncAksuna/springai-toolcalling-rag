package com.tuncode.springai.application.model;

import com.github.pemistahl.lingua.api.Language;

import java.util.Set;

/**
 * Immutable user prompt language policy. A language outside candidateLanguages is mapped to its closest candidate,
 * so the candidate list must keep the languages most likely to be confused with the allowed ones.
 */
public record LanguagePolicyDefinition(
        String version,
        Set<Language> allowedLanguages,
        Set<Language> candidateLanguages,
        double minAllowedRelativeScore
) {

    public LanguagePolicyDefinition {
        require(version != null && !version.isBlank(), "version is required");
        require(allowedLanguages != null && !allowedLanguages.isEmpty(), "allowedLanguages cannot be empty");
        require(candidateLanguages != null && candidateLanguages.size() >= 2, "candidateLanguages needs at least 2");
        require(!allowedLanguages.contains(Language.UNKNOWN) && !candidateLanguages.contains(Language.UNKNOWN),
                "UNKNOWN is not a language");
        require(candidateLanguages.containsAll(allowedLanguages), "allowedLanguages must be candidates");
        require(!allowedLanguages.containsAll(candidateLanguages), "at least one candidate must be disallowed");
        require(minAllowedRelativeScore >= 0.5 && minAllowedRelativeScore <= 1.0,
                "minAllowedRelativeScore must be 0.5..1.0");
        allowedLanguages = Set.copyOf(allowedLanguages);
        candidateLanguages = Set.copyOf(candidateLanguages);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Invalid language-policy.json: " + message);
    }
}
