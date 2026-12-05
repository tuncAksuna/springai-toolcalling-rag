package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.AiPolicyDefinition;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Getter
@Component
public class PromptPolicyRegistry {

    private final String supportedFields;
    private final String supportedActions;
    private final String classificationExamples;
    private final AiPolicyDefinition policy;

    public PromptPolicyRegistry(
            JsonMapper jsonMapper,
            @Value("classpath:prompts/support-fields.json") Resource fieldsResource,
            @Value("classpath:prompts/supported-actions.json") Resource actionsResource,
            @Value("classpath:prompts/classification-examples.json") Resource examplesResource

    ) throws IOException {
        this.supportedFields = readResource(fieldsResource);
        this.supportedActions = readResource(actionsResource);
        this.classificationExamples = readResource(examplesResource);

        var fieldsNode = jsonMapper.readTree(supportedFields);
        var examplesNode = jsonMapper.readTree(classificationExamples);

        if (fieldsNode == null || !fieldsNode.isObject() || !fieldsNode.path("fields").isArray() ||
                fieldsNode.path("fields").isEmpty())
            throw new IllegalStateException("Invalid supported-fields.json");

        if (examplesNode == null || !examplesNode.isArray() || examplesNode.isEmpty())
            throw new IllegalStateException("Invalid classification-examples.json");

        this.policy = jsonMapper.readValue(supportedActions, AiPolicyDefinition.class);
    }

    private String readResource(Resource resource) throws IOException {
        String content = resource.getContentAsString(StandardCharsets.UTF_8);
        if (content.isBlank())
            throw new IllegalStateException("AI policy resource cannot be empty: " + resource.getFilename());
        return content;
    }
}
