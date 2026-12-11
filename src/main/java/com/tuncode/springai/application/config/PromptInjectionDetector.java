package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.InjectionScan;
import com.tuncode.springai.application.model.NormalizedText;
import com.tuncode.springai.application.model.PromptInjectionPolicyDefinition;
import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumInjectionSource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class PromptInjectionDetector {

    private final InputNormalizer normalizer;
    private final List<CompiledRule> rules;

    public PromptInjectionDetector(PromptInjectionPolicy injectionPolicy, InputNormalizer normalizer) {
        this.normalizer = normalizer;
        this.rules = injectionPolicy.getDefinition().rules().stream().map(CompiledRule::of).toList();
    }

    public InjectionScan scan(String untrustedText, EnumInjectionSource source) {
        return scan(normalizer.normalize(untrustedText), source);
    }

    // Rules run on the plain and on the folded views; a hit only in the folded view means hidden text.
    public InjectionScan scan(NormalizedText text, EnumInjectionSource source) {
        Set<EnumInjectionCategory> categories = EnumSet.noneOf(EnumInjectionCategory.class);
        categories.addAll(text.anomalies());
        List<String> ruleIds = new ArrayList<>();
        for (CompiledRule rule : rules) {
            if (!rule.sources().contains(source)) continue;
            boolean plainHit = rule.pattern().matcher(text.plain()).find();
            boolean foldedHit = !plainHit && (rule.pattern().matcher(text.security()).find()
                    || rule.pattern().matcher(text.compact()).find());
            if (!plainHit && !foldedHit) continue;
            categories.add(rule.category());
            if (foldedHit) categories.add(EnumInjectionCategory.OBFUSCATED_INSTRUCTION);
            ruleIds.add(rule.id());
        }
        return new InjectionScan(categories, ruleIds);
    }

    private record CompiledRule(String id, EnumInjectionCategory category, Set<EnumInjectionSource> sources,
                                Pattern pattern) {
        static CompiledRule of(PromptInjectionPolicyDefinition.Rule rule) {
            return new CompiledRule(rule.id(), rule.category(), rule.sources(), Pattern.compile(rule.pattern()));
        }
    }
}
