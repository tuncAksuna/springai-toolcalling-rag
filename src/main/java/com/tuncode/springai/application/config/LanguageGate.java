package com.tuncode.springai.application.config;

import com.github.pemistahl.lingua.api.Language;
import com.github.pemistahl.lingua.api.LanguageDetector;
import com.github.pemistahl.lingua.api.LanguageDetectorBuilder;
import com.tuncode.springai.application.model.LanguageCheck;
import com.tuncode.springai.application.model.LanguagePolicyDefinition;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Offline language gate for user prompts (Lingua n-gram models, no network, no LLM). It narrows the attack surface
 * of multilingual and low-resource-language attacks; it is not a security boundary on its own.
 */
@Component
public class LanguageGate {

    @Getter
    private final LanguagePolicyDefinition definition;
    private final LanguageDetector detector;

    public LanguageGate(JsonMapper jsonMapper,
                        @Value("classpath:prompts/policies/language-policy.json") Resource resource) throws IOException {
        this.definition = jsonMapper.readerFor(LanguagePolicyDefinition.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .readValue(resource.getContentAsString(StandardCharsets.UTF_8));
        this.detector = LanguageDetectorBuilder
                .fromLanguages(definition.candidateLanguages().toArray(Language[]::new))
                .withPreloadedLanguageModels()
                .build();
    }

    /**
     * Lingua scores are relative (best language = 1.0); an allowed language that ties with the best one passes.
     * Text without letters (e.g. a file number) is language-neutral and left to the classifier; other text with no
     * detectable language is refused.
     */
    public LanguageCheck check(String text) {
        if (text == null || text.codePoints().noneMatch(Character::isLetter)) {
            return new LanguageCheck(true, Language.UNKNOWN, 0.0);
        }
        Map<Language, Double> scores = detector.computeLanguageConfidenceValues(text);
        if (scores.isEmpty()) return new LanguageCheck(false, Language.UNKNOWN, 0.0);
        Language best = scores.keySet().iterator().next();
        double allowedScore = definition.allowedLanguages().stream()
                .mapToDouble(language -> scores.getOrDefault(language, 0.0)).max().orElse(0.0);
        return new LanguageCheck(allowedScore >= definition.minAllowedRelativeScore(), best, allowedScore);
    }
}
