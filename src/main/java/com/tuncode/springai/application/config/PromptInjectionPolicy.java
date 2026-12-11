package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.PromptInjectionPolicyDefinition;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Loads prompt-injection-policy.json once at startup. Unknown keys, unknown categories and invalid values fail fast.
 */
@Getter
@Component
public class PromptInjectionPolicy {

    private final PromptInjectionPolicyDefinition definition;

    public PromptInjectionPolicy(JsonMapper jsonMapper,
                                 @Value("classpath:prompts/policies/prompt-injection-policy.json")
                                 Resource resource) throws IOException {
        String content = resource.getContentAsString(StandardCharsets.UTF_8);
        this.definition = jsonMapper.readerFor(PromptInjectionPolicyDefinition.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .with(DeserializationFeature.FAIL_ON_MISSING_CREATOR_PROPERTIES)
                .readValue(content);
    }
}
