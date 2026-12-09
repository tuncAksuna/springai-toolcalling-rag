package com.tuncode.springai.application.advisor;

import com.tuncode.springai.application.exception.OutputRejectedException;
import com.tuncode.springai.application.model.ExecutionEvidence;
import com.tuncode.springai.application.model.enums.EnumOutputViolation;
import com.tuncode.springai.application.service.GroundednessValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Runs inside the tool loop, once per model call. After a verified search the call carries no tools and asks for
 * the structured final response. The change is local to this call: ToolCallingAdvisor keeps its own options.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FinalGenerationAdvisor implements CallAdvisor {

    private final GroundednessValidator validator;

    @Override
    public int getOrder() {
        return AdvisorOrder.FINAL_GENERATION;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        ExecutionEvidence evidence = ExecutionEvidence.resolve(request.context());
        if (!(request.prompt().getOptions() instanceof OpenAiChatOptions options))
            throw new IllegalStateException("The lawsuit assistant requires OpenAI chat options.");

        var builder = options.mutate();
        if (evidence.hasVerified()) {
            builder.toolCallbacks(List.of());
            builder.parallelToolCalls(null); // OpenAI rejects this parameter when no tool is declared
            builder.toolChoice(null);
            builder.outputSchema(validator.outputSchema());
        } else {
            builder.parallelToolCalls(false); // one search at a time
        }
        Prompt prompt = request.prompt().mutate().chatOptions(builder.build()).build();
        // GOES TO LLM: turn 1 = system + user + tool definitions. Turn 2 = the same
        // messages + the assistant tool call + the approved tool result, with NO tools and the answer JSON schema.
        // COMES FROM LLM: turn 1 = a tool call proposal, turn 2 = the final answer JSON (or a refused tool call).
        ChatClientResponse response = chain.nextCall(request.mutate().prompt(prompt).build());
        enforceToolCalls(response, evidence.hasVerified() ? Set.of() : declaredTools(options));
        return response;
    }

    // Provider-side settings are only a request. ToolCallingAdvisor would execute whatever the model returns, so
    // anything but "at most one call to a tool declared for this request" ends the execution before execution.
    private void enforceToolCalls(ChatClientResponse response, Set<String> allowed) {
        if (response.chatResponse() == null) return;
        List<AssistantMessage.ToolCall> calls = response.chatResponse().getResults().stream()
                .flatMap(generation -> generation.getOutput().getToolCalls().stream())
                .toList();
        if (calls.isEmpty()) return;
        if (calls.size() > 1 || !allowed.contains(calls.getFirst().name())) {
            log.warn("Tool call refused. requestedCalls={}", calls.size()); // names are model output: not logged
            throw new OutputRejectedException(EnumOutputViolation.UNAUTHORIZED_TOOL_CALL);
        }
    }

    private Set<String> declaredTools(OpenAiChatOptions options) {
        return options.getToolCallbacks().stream()
                .map(callback -> callback.getToolDefinition().name())
                .collect(Collectors.toSet());
    }

    @Override
    public String getName() {
        return "FinalGenerationAdvisor";
    }
}
