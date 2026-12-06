package com.tuncode.springai.application.config;

import com.tuncode.springai.application.model.ExecutionBudget;
import com.tuncode.springai.application.model.ExecutionBudgetDefinition;
import com.tuncode.springai.application.model.LawsuitSearchRequest;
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
public class ExecutionBudgetPolicy {

    private final ExecutionBudgetDefinition definition;

    public ExecutionBudgetPolicy(JsonMapper jsonMapper,
                                 PromptPolicyRegistry registry,
                                 @Value("classpath:prompts/policies/execution-budget.json")
                                 Resource resource) throws IOException {
        String content = resource.getContentAsString(StandardCharsets.UTF_8);
        this.definition = jsonMapper.readValue(content, ExecutionBudgetDefinition.class);
        validateAgainstActionPolicy(registry);
        log.info("Execution budget policy loaded: {}", definition);
    }

    private void validateAgainstActionPolicy(PromptPolicyRegistry registry) {
        int maxPerCall = Math.max(registry.getPolicy().maxRecordCount(), LawsuitSearchRequest.MAX_SIZE);
        if (definition.maxTotalRecords() < maxPerCall)
            throw new IllegalStateException("execution-budget.json maxTotalRecords (" + definition.maxTotalRecords()
                    + ") is smaller than the single-call record limit (" + maxPerCall + ").");
    }

    public ExecutionBudget createBudget() {
        return new ExecutionBudget(definition);
    }
}
