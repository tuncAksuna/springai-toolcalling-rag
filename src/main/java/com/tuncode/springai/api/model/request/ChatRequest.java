package com.tuncode.springai.api.model.request;

import jakarta.validation.constraints.NotBlank;

public record ChatRequest(@NotBlank String userPrompt) {
}
