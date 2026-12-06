package com.tuncode.springai.application.advisor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class AuditAdvisor implements CallAdvisor {

    @Override
    public int getOrder() {
        return AdvisorOrder.AUDIT;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        long start = System.nanoTime();
        log.info("AI execution started.");

        try {
            ChatClientResponse response = chain.nextCall(request);
            log.info("AI execution completed.");
            return response;
        } catch (RuntimeException exception) {
            log.error("AI execution failed: {}", exception.getClass().getSimpleName());
            throw exception;
        } finally {
            long durationMs = (System.nanoTime() - start) / 1_000_000;
            log.info("AI execution duration: {} ms", durationMs);
        }
    }

    @Override
    public String getName() {
        return "AuditAdvisor";
    }

}
