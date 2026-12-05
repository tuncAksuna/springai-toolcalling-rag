package com.tuncode.springai.application.model;

public record GuardrailDecision(boolean allowed, String message) {

    public static GuardrailDecision allow() {
        return new GuardrailDecision(true, null);
    }

    public static GuardrailDecision deny(String message) {
        return new GuardrailDecision(false, message);
    }

}
