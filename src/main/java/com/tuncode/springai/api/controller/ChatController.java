package com.tuncode.springai.api.controller;

import com.tuncode.springai.api.model.request.ChatRequest;
import com.tuncode.springai.application.model.ChatResponse;
import com.tuncode.springai.application.service.port.in.AiChatPort;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@NullMarked
@RestController
@RequiredArgsConstructor
@RequestMapping("/chat")
public class ChatController {

    private final AiChatPort aiChatPort;

    @PostMapping
    public ResponseEntity<ChatResponse> chat(@Valid @RequestBody
                                             ChatRequest chatRequest) {
        return ResponseEntity.ok().body(aiChatPort.chat(chatRequest.userPrompt()));
    }
}
