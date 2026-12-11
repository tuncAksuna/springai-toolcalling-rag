package com.tuncode.springai.application.config;

import com.tuncode.springai.application.advisor.*;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ModelCapabilities.class)
public class AiConfig {

    @Bean("lawsuitChatClient")
    @Primary
    public ChatClient lawsuitChatClient(ChatClient.Builder builder,
                                        PromptPolicyRegistry registry,
                                        ExecutionBudgetPolicy budgetPolicy,
                                        InputGuardrailAdvisor inputGuardrailAdvisor,
                                        AuditAdvisor auditAdvisor,
                                        OutputGuardrailAdvisor outputGuardrailAdvisor,
                                        FinalGenerationAdvisor finalGenerationAdvisor,
                                        ModelBudgetAdvisor modelBudgetAdvisor,
                                        @Value("classpath:prompts/lawsuit-assistant.st") Resource systemPrompt
    ) {
        return builder.clone()
                .defaultSystem(system -> system
                        .text(systemPrompt)
                        .param("supportedFields", registry.getSupportedFields())
                        .param("supportedActions", registry.getSupportedActions())
                        .param("maxRecordCount", registry.getPolicy().maxRecordCount())
                        .param("defaultPageSize", registry.getPolicy().defaultPageSize())
                        .param("maxModelCalls", budgetPolicy.getDefinition().maxModelCalls())
                        .param("maxToolCalls", budgetPolicy.getDefinition().maxToolCalls())
                        .param("maxTotalRecords", budgetPolicy.getDefinition().maxTotalRecords())
                        .param("maxTotalTokens", budgetPolicy.getDefinition().maxTotalTokens())
                        .param("maxOutputTokens", budgetPolicy.getDefinition().maxOutputTokens()))
                .defaultOptions(ChatOptions.builder()
                        .temperature(0.1)
                        .maxTokens(budgetPolicy.getDefinition().maxOutputTokens()))
                .defaultAdvisors(inputGuardrailAdvisor, auditAdvisor, outputGuardrailAdvisor,
                        finalGenerationAdvisor, modelBudgetAdvisor)
                .build();
    }

    // No tools and no input guardrail: it only judges untrusted text.
    @Bean("injectionChatClient")
    public ChatClient injectionChatClient(ChatClient.Builder builder,
                                          ExecutionBudgetPolicy budgetPolicy,
                                          ModelBudgetAdvisor modelBudgetAdvisor,
                                          @Value("classpath:prompts/injection-classifier.st") Resource systemPrompt
    ) {
        return builder.clone()
                .defaultSystem(system -> system.text(systemPrompt))
                .defaultOptions(ChatOptions.builder()
                        .temperature(0.0)
                        .maxTokens(budgetPolicy.getDefinition().maxOutputTokens()))
                .defaultAdvisors(modelBudgetAdvisor)
                .defaultAdvisors(AdvisorParams.toolCallingAdvisorAutoRegister(false))
                .build();
    }

    // Quarantined like the injection classifier: no tools, no memory, no input guardrail (that would recurse).
    @Bean("intentChatClient")
    public ChatClient intentChatClient(ChatClient.Builder builder, PromptPolicyRegistry registry,
                                       ExecutionBudgetPolicy budgetPolicy,
                                       ModelBudgetAdvisor modelBudgetAdvisor,
                                       @Value("classpath:prompts/intent-classifier.st") Resource systemPrompt
    ) {
        return builder.clone()
                .defaultSystem(system -> system
                        .text(systemPrompt)
                        .param("supportedFields", registry.getSupportedFields())
                        .param("supportedActions", registry.getSupportedActions())
                        .param("classificationExamples", registry.getClassificationExamples())
                        .param("maxRecordCount", registry.getPolicy().maxRecordCount()))
                .defaultOptions(ChatOptions.builder()
                        .temperature(0.0)
                        .maxTokens(budgetPolicy.getDefinition().maxOutputTokens()))
                .defaultAdvisors(modelBudgetAdvisor)
                .defaultAdvisors(AdvisorParams.toolCallingAdvisorAutoRegister(false))
                .build();
    }
}
