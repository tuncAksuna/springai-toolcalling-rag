package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.OutputPolicyDefinition;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Getter
@Component
public class OutputPolicy {

    private final OutputPolicyDefinition definition;

    public OutputPolicy(JsonMapper jsonMapper,
                        @Value("classpath:prompts/policies/output-policy.json") Resource resource) throws IOException {
        this.definition = jsonMapper.readerFor(OutputPolicyDefinition.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(resource.getContentAsString(StandardCharsets.UTF_8));
    }
}
