package com.tuncode.springai.application.model;

import com.github.pemistahl.lingua.api.Language;

/**
 * Result of the prompt language gate. It carries no prompt text, so it is safe to log.
 */
public record LanguageCheck(boolean allowed, Language detected, double allowedScore) {
}
