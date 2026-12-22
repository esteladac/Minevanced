package dev.esteladac.minevanced.plugin.web;

import java.util.LinkedHashSet;
import java.util.Set;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Immutable permission snapshot captured from the command sender when a
 * single-use dashboard link is generated. The dashboard never re-evaluates
 * live Minecraft permissions from an HTTP thread.
 */
public record DashboardIdentity(String id, String displayName, boolean console, Set<String> permissions) {
    public DashboardIdentity {
        permissions = Set.copyOf(permissions);
    }

    public boolean has(String permission) {
        return permissions.contains(permission);
    }

    public static DashboardIdentity capture(CommandSender sender) {
        Set<String> granted = new LinkedHashSet<>();
        for (String node : DashboardPermissions.ALL) {
            if (sender.hasPermission(node)) {
                granted.add(node);
            }
        }
        if (sender instanceof Player player) {
            return new DashboardIdentity(player.getUniqueId().toString(), player.getName(), false, granted);
        }
        return new DashboardIdentity("console", sender.getName(), true, granted);
    }
}
