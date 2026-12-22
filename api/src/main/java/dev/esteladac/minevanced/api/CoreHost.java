package dev.esteladac.minevanced.api;

import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;

/**
 * Read-only view of the stable bootstrap services for core features.
 */
public interface CoreHost {
    String language();

    String currentVersion();

    Component message(String key, Map<String, String> placeholders);

    default Component message(String key) {
        return message(key, Map.of());
    }

    boolean notifyAdminsOnJoin();

    Optional<UpdateNotice> updateNotice();
}
