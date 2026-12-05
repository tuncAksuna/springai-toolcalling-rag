package com.tuncode.springai.application.service.port.in;

import com.tuncode.springai.application.model.ChatResponse;

public interface AiChatPort {

    ChatResponse chat(String userPrompt);

}
