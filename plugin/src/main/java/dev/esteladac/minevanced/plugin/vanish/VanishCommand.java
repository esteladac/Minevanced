package dev.esteladac.minevanced.plugin.vanish;

import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class VanishCommand implements CommandExecutor, TabCompleter {
    private final MinevancedPlugin plugin;

    public VanishCommand(MinevancedPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                plugin.respond(sender, plugin.languageManager().message("vanish.players-only"));
                return true;
            }
            if (!require(player, VanishManager.PERMISSION_USE)) {
                return true;
            }
            toggleSelf(player);
            return true;
        }

        String first = args[0].toLowerCase(Locale.ROOT);
        if (first.equals("on") || first.equals("off")) {
            if (!(sender instanceof Player player)) {
                plugin.respond(sender, plugin.languageManager().message("vanish.players-only"));
                return true;
            }
            if (!require(player, VanishManager.PERMISSION_USE)) {
                return true;
            }
            boolean enable = first.equals("on");
            plugin.vanishManager().setVanished(player, enable);
            plugin.respond(player, plugin.languageManager().message(
                    enable ? "vanish.enabled" : "vanish.disabled"));
            return true;
        }

        Player target = plugin.getServer().getPlayerExact(args[0]);
        if (target == null) {
            plugin.respond(sender, plugin.languageManager().message("vanish.player-not-found",
                    Map.of("player", args[0])));
            return true;
        }
        if (sender instanceof Player self && self.getUniqueId().equals(target.getUniqueId())) {
            if (!require(self, VanishManager.PERMISSION_USE)) {
                return true;
            }
            toggleSelf(self);
            return true;
        }
        if (!sender.hasPermission(VanishManager.PERMISSION_OTHERS)) {
            plugin.respond(sender, plugin.languageManager().message("command.no-permission"));
            return true;
        }
        boolean next = !plugin.vanishManager().isVanished(target);
        plugin.vanishManager().setVanished(target, next);
        plugin.respond(target, plugin.languageManager().message(
                next ? "vanish.enabled" : "vanish.disabled"));
        plugin.respond(sender, plugin.languageManager().message(
                next ? "vanish.enabled-other" : "vanish.disabled-other",
                Map.of("player", target.getName())));
        return true;
    }

    private void toggleSelf(Player player) {
        boolean next = !plugin.vanishManager().isVanished(player);
        plugin.vanishManager().setVanished(player, next);
        plugin.respond(player, plugin.languageManager().message(
                next ? "vanish.enabled" : "vanish.disabled"));
    }

    private boolean require(Player player, String permission) {
        if (!player.hasPermission(permission)) {
            plugin.respond(player, plugin.languageManager().message("command.no-permission"));
            return false;
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        List<String> options = new ArrayList<>();
        if (sender instanceof Player player && player.hasPermission(VanishManager.PERMISSION_USE)) {
            options.add("on");
            options.add("off");
        }
        if (sender.hasPermission(VanishManager.PERMISSION_OTHERS)) {
            for (Player online : plugin.getServer().getOnlinePlayers()) {
                options.add(online.getName());
            }
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        return options.stream()
                .filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct()
                .toList();
    }
}
