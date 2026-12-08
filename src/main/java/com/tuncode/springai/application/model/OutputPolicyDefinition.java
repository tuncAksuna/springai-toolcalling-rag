package com.tuncode.springai.application.model;

import com.tuncode.springai.application.model.enums.EnumAnswerType;
import com.tuncode.springai.application.model.enums.EnumDisplayField;

import java.util.List;
import java.util.Set;

public record OutputPolicyDefinition(String version,
                                     String defaultAction,
                                     int maxOutputCharacters,
                                     int maxOutputBytes,
                                     Set<EnumAnswerType> allowedResponseTypes,
                                     List<EnumDisplayField> allowedDisplayFields) {

    public OutputPolicyDefinition {
        if (version == null || version.isBlank())
            throw new IllegalArgumentException("Output policy version is required.");
        if (!"BLOCK".equals(defaultAction))
            throw new IllegalArgumentException("Output policy defaultAction must be BLOCK.");
        if (maxOutputCharacters < 1 || maxOutputBytes < 1)
            throw new IllegalArgumentException("Output limits must be positive.");
        if (allowedResponseTypes == null || allowedResponseTypes.isEmpty())
            throw new IllegalArgumentException("Allowed response types are required.");
        if (allowedDisplayFields == null || allowedDisplayFields.isEmpty()
                || Set.copyOf(allowedDisplayFields).size() != allowedDisplayFields.size())
            throw new IllegalArgumentException("Allowed display fields must be non-empty and unique.");

        allowedResponseTypes = Set.copyOf(allowedResponseTypes);
        allowedDisplayFields = List.copyOf(allowedDisplayFields); // the order is the display order
    }
}
