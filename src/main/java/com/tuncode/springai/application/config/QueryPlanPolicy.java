package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.QueryPlanPolicyDefinition;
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
public class QueryPlanPolicy {

    private final QueryPlanPolicyDefinition definition;

    public QueryPlanPolicy(JsonMapper jsonMapper,
                           @Value("classpath:prompts/policies/query-plan-policy.json") Resource resource)
            throws IOException {
        String content = resource.getContentAsString(StandardCharsets.UTF_8);
        // A misspelled key in a security policy must not be ignored silently.
        this.definition = jsonMapper.readerFor(QueryPlanPolicyDefinition.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .readValue(content);
    }
}
