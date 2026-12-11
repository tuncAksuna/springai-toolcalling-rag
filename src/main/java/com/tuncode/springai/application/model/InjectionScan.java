package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumInjectionCategory;

import java.util.List;
import java.util.Set;

/**
 * Deterministic screening result. It carries category and rule ids only, never the matched text.
 */
public record InjectionScan(Set<EnumInjectionCategory> categories, List<String> ruleIds) {

    public InjectionScan {
        categories = Set.copyOf(categories);
        ruleIds = List.copyOf(ruleIds);
    }

    public boolean detected() {
        return !categories.isEmpty();
    }
}
