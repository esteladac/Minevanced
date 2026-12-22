package dev.esteladac.minevanced.plugin.command;

import dev.esteladac.minevanced.plugin.lang.LanguageManager;
import dev.esteladac.minevanced.plugin.update.UpdateResult;
import java.util.Map;
import net.kyori.adventure.text.Component;

/**
 * Formats update results for chat/command responses.
 */
public final class UpdateResultFormatter {
    private UpdateResultFormatter() {
    }

    public static Component format(LanguageManager language, UpdateResult result, Throwable error) {
        if (error != null) {
            Throwable cause = error.getCause() != null ? error.getCause() : error;
            String detail = cause.getMessage() == null ? cause.toString() : cause.getMessage();
            return language.message("command.update.error", Map.of("error", detail));
        }
        if (result == null) {
            return language.message("command.update.error", Map.of("error", "unknown error"));
        }
        return switch (result.status()) {
            case UP_TO_DATE -> language.message("command.update.up-to-date",
                    Map.of("version", valueOrUnknown(result.currentVersion())));
            case UPDATE_AVAILABLE -> language.message("command.update.available",
                    Map.of("current", valueOrUnknown(result.currentVersion()),
                            "latest", valueOrUnknown(result.latestVersion())));
            case DOWNLOADED -> language.message("command.update.downloaded",
                    Map.of("version", valueOrUnknown(result.latestVersion())));
            case APPLIED -> language.message("command.update.applied",
                    Map.of("version", valueOrUnknown(result.latestVersion())));
            case RESTART_REQUIRED -> language.message("command.update.restart-required",
                    Map.of("version", valueOrUnknown(result.latestVersion())));
            case DISABLED -> language.message("command.update.disabled");
            case BUSY -> language.message("command.update.busy");
            case ERROR -> language.message("command.update.error",
                    Map.of("error", valueOrUnknown(result.detail())));
        };
    }

    private static String valueOrUnknown(String value) {
        return value == null || value.isBlank() ? "?" : value;
    }
}
