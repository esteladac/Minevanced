package dev.esteladac.minevanced.plugin.vanish;

import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Vanish mode: hides the player from other players' view and tab list, sends
 * fake quit/join messages, suppresses real join/quit messages while vanished,
 * prevents mob targeting and item pickup, and persists the state.
 */
public final class VanishManager implements Listener {
    public static final String PERMISSION_USE = "minevanced.vanish";
    public static final String PERMISSION_OTHERS = "minevanced.vanish.others";
    public static final String PERMISSION_SEE = "minevanced.vanish.see";

    private final MinevancedPlugin plugin;
    private final Logger logger;
    private final Path storageFile;
    private final Set<UUID> vanished = ConcurrentHashMap.newKeySet();

    public VanishManager(MinevancedPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
        this.storageFile = plugin.getDataFolder().toPath().resolve("vanished.txt");
        load();
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public boolean isVanished(Player player) {
        return vanished.contains(player.getUniqueId());
    }

    /**
     * Sets the vanish state and applies visibility/messages.
     *
     * @return true when the state changed
     */
    public synchronized boolean setVanished(Player target, boolean enable) {
        UUID uuid = target.getUniqueId();
        boolean was = vanished.contains(uuid);
        if (was == enable) {
            if (enable) {
                hideFromOthers(target);
            } else {
                showToOthers(target);
            }
            return false;
        }

        if (enable) {
            vanished.add(uuid);
        } else {
            vanished.remove(uuid);
        }
        save();

        if (enable) {
            hideFromOthers(target);
            broadcastFakeMessage(target, "vanish.fake-quit");
        } else {
            showToOthers(target);
            broadcastFakeMessage(target, "vanish.fake-join");
        }
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player joining = event.getPlayer();
        if (isVanished(joining)) {
            // Others already saw this player disconnect; keep it that way.
            event.joinMessage(null);
            hideFromOthers(joining);
        }
        hideAlreadyVanishedFrom(joining);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (isVanished(event.getPlayer())) {
            event.quitMessage(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityTarget(EntityTargetLivingEntityEvent event) {
        if (event.getTarget() instanceof Player player && isVanished(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && isVanished(player)) {
            event.setCancelled(true);
        }
    }

    private void hideFromOthers(Player target) {
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (viewer.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            if (viewer.hasPermission(PERMISSION_SEE)) {
                continue;
            }
            runOnPlayer(viewer, () -> {
                if (!target.isOnline() || !viewer.isOnline()) {
                    return;
                }
                try {
                    if (viewer.isListed(target)) {
                        viewer.unlistPlayer(target);
                    }
                    if (viewer.canSee(target)) {
                        viewer.hidePlayer(plugin, target);
                    }
                } catch (RuntimeException exception) {
                    logger.log(Level.FINE, "Could not hide vanished player", exception);
                }
            });
        }
    }

    private void hideAlreadyVanishedFrom(Player viewer) {
        if (viewer.hasPermission(PERMISSION_SEE)) {
            return;
        }
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (other.getUniqueId().equals(viewer.getUniqueId()) || !isVanished(other)) {
                continue;
            }
            runOnPlayer(viewer, () -> {
                if (!other.isOnline() || !viewer.isOnline()) {
                    return;
                }
                try {
                    if (viewer.isListed(other)) {
                        viewer.unlistPlayer(other);
                    }
                    if (viewer.canSee(other)) {
                        viewer.hidePlayer(plugin, other);
                    }
                } catch (RuntimeException exception) {
                    logger.log(Level.FINE, "Could not hide vanished player on join", exception);
                }
            });
        }
    }

    private void showToOthers(Player target) {
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (viewer.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            runOnPlayer(viewer, () -> {
                if (!target.isOnline() || !viewer.isOnline()) {
                    return;
                }
                try {
                    if (!viewer.canSee(target)) {
                        viewer.showPlayer(plugin, target);
                    }
                    if (viewer.canSee(target) && !viewer.isListed(target)) {
                        viewer.listPlayer(target);
                    }
                } catch (RuntimeException exception) {
                    logger.log(Level.FINE, "Could not show unvanished player", exception);
                }
            });
        }
    }

    private void broadcastFakeMessage(Player target, String key) {
        // Fake join/quit messages must look like vanilla server messages (no plugin prefix).
        Component message = plugin.languageManager().body(key, Map.of("player", target.getName()));
        for (Player viewer : plugin.getServer().getOnlinePlayers()) {
            if (viewer.getUniqueId().equals(target.getUniqueId())) {
                continue;
            }
            plugin.respond(viewer, message);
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
            logger.log(Level.FINE, "Could not schedule vanish visibility update", exception);
        }
    }

    private synchronized void load() {
        if (!Files.isRegularFile(storageFile)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(storageFile, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                try {
                    vanished.add(UUID.fromString(trimmed));
                } catch (IllegalArgumentException ignored) {
                }
            }
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Could not read vanished.txt: " + exception.getMessage(), exception);
        }
    }

    private synchronized void save() {
        try {
            Path parent = storageFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Set<String> lines = new LinkedHashSet<>();
            for (UUID uuid : vanished) {
                lines.add(uuid.toString());
            }
            Path temporary = Files.createTempFile(parent, ".vanished-", ".tmp");
            try {
                Files.writeString(temporary, String.join(System.lineSeparator(), lines)
                        + (lines.isEmpty() ? "" : System.lineSeparator()), StandardCharsets.UTF_8);
                try {
                    Files.move(temporary, storageFile, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(temporary, storageFile, StandardCopyOption.REPLACE_EXISTING);
                }
                temporary = null;
            } finally {
                if (temporary != null) {
                    try {
                        Files.deleteIfExists(temporary);
                    } catch (IOException ignored) {
                    }
                }
            }
        } catch (IOException exception) {
            logger.log(Level.WARNING, "Could not save vanished.txt: " + exception.getMessage(), exception);
        }
    }
}
