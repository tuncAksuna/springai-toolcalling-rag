package com.tuncode.springai.api.model.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(@NotBlank
                          @Size(max = 100, message = "Your message/prompt must not be greater than 100 characters")
                          String userPrompt) {
}
