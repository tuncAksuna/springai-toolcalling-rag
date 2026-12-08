package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.ToolResultPolicyDefinition;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Slf4j
@Getter
@Component
public class ToolResultPolicy {

    private final ToolResultPolicyDefinition definition;

    public ToolResultPolicy(JsonMapper jsonMapper,
                            @Value("classpath:prompts/policies/tool-result-policy.json")
                            Resource resource) throws IOException {
        String content = resource.getContentAsString(StandardCharsets.UTF_8);
        // A misspelled key in a security policy must not be ignored silently.
        this.definition = jsonMapper.readerFor(ToolResultPolicyDefinition.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(content);
    }
}
