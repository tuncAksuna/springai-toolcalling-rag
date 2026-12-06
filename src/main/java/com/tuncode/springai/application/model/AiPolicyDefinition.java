package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumRequestedAction;

import java.util.Objects;
import java.util.Set;

public record AiPolicyDefinition(String version, Set<EnumRequestedAction> allowedActions,
                                 Set<EnumRequestedAction> deniedActions, Set<String> supportedOperations,
                                 int maxRecordCount, int defaultPageSize, int maxPromptLength) {

    public AiPolicyDefinition {
        Objects.requireNonNull(version);
        Objects.requireNonNull(allowedActions);
        Objects.requireNonNull(deniedActions);
        Objects.requireNonNull(supportedOperations);

        allowedActions = Set.copyOf(allowedActions);
        deniedActions = Set.copyOf(deniedActions);
        supportedOperations = Set.copyOf(supportedOperations);

        if (version.isBlank())
            throw new IllegalArgumentException("Policy version is required.");
        if (!allowedActions.equals(Set.of(EnumRequestedAction.SEARCH)))
            throw new IllegalArgumentException("Only SEARCH may be enabled.");
        if (allowedActions.stream().anyMatch(deniedActions::contains))
            throw new IllegalArgumentException("Allowed and denied actions overlap.");
        if (maxRecordCount < 1 || maxRecordCount > 50)
            throw new IllegalArgumentException("Invalid maximum record count.");
        if (defaultPageSize < 1 || defaultPageSize > maxRecordCount)
            throw new IllegalArgumentException("Invalid default page size.");
        if (maxPromptLength < 1 || maxPromptLength > 4000)
            throw new IllegalArgumentException("Invalid maximum prompt length.");

    }
}
