package com.tuncode.springai.application.util;

import com.openai.errors.OpenAIServiceException;

public final class ProviderErrors {

    private ProviderErrors() {
    }

    public static String describe(Throwable failure) {
        for (Throwable t = failure; t != null; t = t.getCause()) {
            if (t instanceof OpenAIServiceException provider) {
                return "%s status=%d code=%s param=%s".formatted(t.getClass().getSimpleName(), provider.statusCode(),
                        provider.code().orElse("-"), provider.param().orElse("-"));
            }
        }
        return failure == null ? "-" : failure.getClass().getSimpleName();
    }
}
