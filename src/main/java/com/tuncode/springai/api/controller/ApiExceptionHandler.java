package com.tuncode.springai.api.controller;

import com.openai.errors.OpenAIServiceException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps exception messages out of logs and responses: they can quote prompts, case data or SQL values. Without
 * this the servlet container would log the full exception. Only types and provider status metadata are logged.
 */
@Slf4j
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(Exception.class)
    public ProblemDetail handle(Exception exception) {
        List<String> types = new ArrayList<>();
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        for (Throwable t = exception; t != null && types.size() < 5; t = t.getCause()) {
            types.add(t.getClass().getSimpleName());
            if (t instanceof OpenAIServiceException provider) {
                status = HttpStatus.SERVICE_UNAVAILABLE;
                // e.g. 429 insufficient_quota or rate_limit_exceeded
                log.error("AI provider error. status={}, code={}", provider.statusCode(), provider.code().orElse("-"));
            }
        }
        log.error("Request failed. types={}", types);
        return ProblemDetail.forStatusAndDetail(status, "İstek şu anda tamamlanamadı.");
    }
}
