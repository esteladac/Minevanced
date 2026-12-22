package dev.esteladac.minevanced.plugin.core;

import dev.esteladac.minevanced.api.CoreHost;
import dev.esteladac.minevanced.api.UpdateNotice;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import java.util.Map;
import java.util.Optional;
import net.kyori.adventure.text.Component;

/**
 * Bridges the stable core API to the bootstrap services.
 */
public final class CoreHostBridge implements CoreHost {
    private final MinevancedPlugin plugin;

    public CoreHostBridge(MinevancedPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String language() {
        return plugin.languageManager().languageCode();
    }

    @Override
    public String currentVersion() {
        return plugin.coreManager().currentVersion();
    }

    @Override
    public Component message(String key, Map<String, String> placeholders) {
        return plugin.languageManager().message(key, placeholders);
    }

    @Override
    public boolean notifyAdminsOnJoin() {
        return plugin.settings().notifyAdminsOnJoin();
    }

    @Override
    public Optional<UpdateNotice> updateNotice() {
        return plugin.updateManager() == null ? Optional.empty() : plugin.updateManager().notice();
    }
}
