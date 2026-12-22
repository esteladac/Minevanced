package dev.esteladac.minevanced.plugin.resourcepack;

import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.config.ResourcePackSettings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;

/**
 * Offers the optional Minevanced resource pack to players and tracks which
 * players currently have it loaded so the chest GUI can switch between vanilla
 * fallback icons and the styled resource-pack item models.
 */
public final class ResourcePackManager implements Listener {
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("minevanced:resource-pack".getBytes(StandardCharsets.UTF_8));
    private static final String SHA1_PATTERN = "[0-9a-f]{40}";

    private final MinevancedPlugin plugin;
    private final Logger logger;
    private final Set<UUID> activePackPlayers = ConcurrentHashMap.newKeySet();
    private volatile boolean missingHashWarned;

    public ResourcePackManager(MinevancedPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /**
     * Sends the optional resource pack prompt to a player.
     *
     * @return false when the pack is disabled or its URL/hash is unavailable
     */
    public boolean offer(Player player) {
        ResourcePackSettings settings = plugin.settings().resourcePack();
        if (!settings.enabled()) {
            return false;
        }
        Target target = resolveTarget(settings);
        if (target == null) {
            return false;
        }
        runOnPlayer(player, () -> {
            try {
                player.setResourcePack(
                        PACK_ID,
                        target.url(),
                        target.sha1(),
                        plugin.languageManager().body("resourcepack.prompt"),
                        settings.force());
            } catch (RuntimeException exception) {
                logger.log(Level.WARNING, "Could not send the Minevanced resource pack to "
                        + player.getName() + ": " + exception.getMessage(), exception);
            }
        });
        return true;
    }

    public boolean isPackActive(Player player) {
        return activePackPlayers.contains(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        ResourcePackSettings settings = plugin.settings().resourcePack();
        if (settings.enabled() && settings.offerOnJoin()) {
            offer(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        activePackPlayers.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onResourcePackStatus(PlayerResourcePackStatusEvent event) {
        if (!PACK_ID.equals(event.getID())) {
            return;
        }
        Player player = event.getPlayer();
        PlayerResourcePackStatusEvent.Status status = event.getStatus();
        if (status == PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {
            activePackPlayers.add(player.getUniqueId());
            runOnPlayer(player, () -> {
                if (plugin.guiManager() != null) {
                    plugin.guiManager().refreshOpen(player);
                }
            });
            logger.fine("Minevanced resource pack loaded for " + player.getName() + ".");
        } else {
            activePackPlayers.remove(player.getUniqueId());
            if (status == PlayerResourcePackStatusEvent.Status.DECLINED) {
                logger.fine(player.getName() + " declined the optional Minevanced resource pack.");
            } else if (status == PlayerResourcePackStatusEvent.Status.FAILED_DOWNLOAD
                    || status == PlayerResourcePackStatusEvent.Status.INVALID_URL
                    || status == PlayerResourcePackStatusEvent.Status.FAILED_RELOAD) {
                logger.warning("Minevanced resource pack failed for " + player.getName() + ": " + status + ".");
            }
        }
    }

    private Target resolveTarget(ResourcePackSettings settings) {
        String version = plugin.getPluginMeta().getVersion();
        String url = settings.url().isBlank()
                ? "https://github.com/esteladac/Minevanced/releases/download/v" + version
                        + "/Minevanced-ResourcePack-" + version + ".zip"
                : settings.url().trim();
        String sha1;
        if (settings.sha1().isBlank()) {
            sha1 = bundledSha1();
            if (sha1 == null) {
                if (!missingHashWarned) {
                    missingHashWarned = true;
                    logger.warning("No bundled resourcepack.sha1 was found in the plugin jar; "
                            + "the optional Minevanced resource pack will not be offered. "
                            + "Set resource-pack.url and resource-pack.sha1 in config.yml.");
                }
                return null;
            }
        } else {
            sha1 = settings.sha1().trim().toLowerCase(Locale.ROOT);
        }
        if (!sha1.matches(SHA1_PATTERN)) {
            logger.warning("Invalid resource pack SHA-1 hash; expected 40 hex characters.");
            return null;
        }
        return new Target(url, sha1);
    }

    private String bundledSha1() {
        try (InputStream input = plugin.getResource("resourcepack.sha1")) {
            if (input == null) {
                return null;
            }
            String hash = new String(input.readAllBytes(), StandardCharsets.UTF_8).trim().toLowerCase(Locale.ROOT);
            return hash.matches(SHA1_PATTERN) ? hash : null;
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Could not read bundled resourcepack.sha1", exception);
            return null;
        }
    }

    private void runOnPlayer(Player player, Runnable action) {
        if (!plugin.isEnabled() || !player.isOnline()) {
            return;
        }
        try {
            player.getScheduler().run(plugin, task -> action.run(), () -> {
            });
        } catch (RuntimeException exception) {
            logger.log(Level.FINE, "Could not schedule resource pack action", exception);
        }
    }

    private record Target(String url, String sha1) {
    }
}
