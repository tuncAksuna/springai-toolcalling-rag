package com.tuncode.springai.application.util;

import com.tuncode.springai.application.model.enums.EnumInjectionCategory;
import com.tuncode.springai.application.model.enums.EnumInjectionSource;
import lombok.extern.slf4j.Slf4j;

import java.util.Collection;
import java.util.TreeSet;

/**
 * Single place for security event logs. It accepts identifiers, enums and numbers only, so content cannot be logged.
 */
@Slf4j
public final class SecurityEventLogger {

    private SecurityEventLogger() {
    }

    public static void log(Event event) {
        String categories = event.categories() == null || event.categories().isEmpty()
                ? "-" : String.join(",", new TreeSet<>(event.categories().stream().map(Enum::name).toList()));
        String message = "security_event executionId={} detectionStage={} sourceType={} toolName={} "
                + "injectionCategory={} policyVersion={} decision={} durationMillis={} violationCode={}";
        Object[] args = {event.executionId(), event.stage(), event.source(), safeName(event.toolName()), categories,
                event.policyVersion(), event.decision(), event.durationMillis(), event.violationCode()};
        if ("ALLOW".equals(event.decision())) log.info(message, args);
        else log.warn(message, args);
    }

    // Tool names come from the application registry here, but are still restricted to a safe alphabet.
    private static String safeName(String name) {
        if (name == null) return "-";
        return name.matches("[A-Za-z0-9_.-]{1,64}") ? name : "invalid";
    }

    public static long millis(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    public record Event(String executionId, String stage, EnumInjectionSource source, String toolName,
                        Collection<EnumInjectionCategory> categories, String policyVersion, String decision,
                        long durationMillis, String violationCode) {
    }
}
