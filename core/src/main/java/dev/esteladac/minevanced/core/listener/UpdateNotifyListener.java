package dev.esteladac.minevanced.core.listener;

import dev.esteladac.minevanced.api.CoreHost;
import dev.esteladac.minevanced.api.UpdateNotice;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Notifies administrators when a new Minevanced version is available.
 */
public final class UpdateNotifyListener implements Listener {
    private final CoreHost host;

    public UpdateNotifyListener(CoreHost host) {
        this.host = host;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!host.notifyAdminsOnJoin() || !player.hasPermission("minevanced.admin")) {
            return;
        }

        Optional<UpdateNotice> notice = host.updateNotice();
        if (notice.isEmpty()) {
            return;
        }

        var update = notice.get();
        String key = update.restartRequired()
                ? "update.restart-required-join"
                : "update.available-join";
        player.sendMessage(host.message(key, Map.of(
                "current", update.currentVersion(),
                "latest", update.latestVersion())));
    }
}
