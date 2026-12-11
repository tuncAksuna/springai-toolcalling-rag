package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.LawsuitDto;
import com.tuncode.springai.application.model.ToolResultPolicyDefinition.ToolRule;
import com.tuncode.springai.application.model.enums.EnumDisplayField;
import com.tuncode.springai.application.model.enums.EnumLawsuitField;
import com.tuncode.springai.infrastructure.entity.LawsuitEntity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Startup check (KVKK, deny by default): every lawsuit column must be classified as allowed or restricted in
 * tool-result-policy.json, and no restricted column may be selectable, filterable, sortable or displayable.
 * A new entity column therefore stops the application until someone decides whether the model may see it.
 */
@Slf4j
@Component
public class SensitiveFieldGuard {

    private static final String SEARCH_TOOL = "search_lawsuits";

    public SensitiveFieldGuard(ToolResultPolicy toolResultPolicy) {
        ToolRule rule = toolResultPolicy.getDefinition().tools().get(SEARCH_TOOL);
        require(rule != null, "no rule for " + SEARCH_TOOL);
        Set<String> allowed = rule.allowedRecordFields();
        Set<String> restricted = rule.restrictedFields();

        Set<String> entityFields = Arrays.stream(LawsuitEntity.class.getDeclaredFields())
                .filter(field -> !Modifier.isStatic(field.getModifiers()))
                .map(Field::getName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        for (String field : entityFields) {
            require(allowed.contains(field) || restricted.contains(field), "unclassified entity field " + field);
        }

        // Projection, tool response, filter/sort whitelist and rendered output must all stay inside "allowed".
        for (RecordComponent component : LawsuitDto.class.getRecordComponents()) {
            requireAllowed(component.getName(), allowed, restricted, "LawsuitDto");
        }
        for (EnumLawsuitField field : EnumLawsuitField.values()) {
            requireAllowed(field.getPropertyName(), allowed, restricted, "EnumLawsuitField");
        }
        for (EnumDisplayField field : EnumDisplayField.values()) {
            requireAllowed(field.getJsonName(), allowed, restricted, "EnumDisplayField");
        }
        log.info("Sensitive field check passed. Allowed: {}, restricted: {}", allowed.size(), restricted.size());
    }

    private static void requireAllowed(String field, Set<String> allowed, Set<String> restricted, String owner) {
        require(!restricted.contains(field), owner + " exposes restricted field " + field);
        require(allowed.contains(field), owner + " exposes field outside allowedRecordFields: " + field);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Sensitive field check failed: " + message);
    }
}
