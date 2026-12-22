package dev.esteladac.minevanced.plugin.command;

import dev.esteladac.minevanced.api.CoreApi;
import dev.esteladac.minevanced.api.UpdateNotice;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.update.UpdateState;
import dev.esteladac.minevanced.plugin.web.DashboardPermissions;
import dev.esteladac.minevanced.plugin.web.WebAccessManager;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class MinevancedCommand implements CommandExecutor, TabCompleter {
    private static final List<String> ADMIN_SUBCOMMANDS = List.of("version", "reload", "update", "status", "web", "gui", "pack");

    private final MinevancedPlugin plugin;

    public MinevancedCommand(MinevancedPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String subcommand = args[0].toLowerCase(Locale.ROOT);
        if (subcommand.equals("web")) {
            handleWeb(sender, args);
            return true;
        }
        if (subcommand.equals("gui")) {
            handleGui(sender);
            return true;
        }
        if (subcommand.equals("pack")) {
            handlePack(sender);
            return true;
        }

        if (!sender.hasPermission("minevanced.admin")) {
            sendNoPermission(sender);
            return true;
        }

        switch (subcommand) {
            case "version" -> sendVersion(sender);
            case "reload" -> reload(sender);
            case "status" -> sendStatus(sender);
            case "update" -> update(sender, args);
            default -> plugin.respond(sender, plugin.languageManager().message("command.unknown"));
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        boolean admin = sender.hasPermission("minevanced.admin");
        boolean dashboard = sender.hasPermission(DashboardPermissions.DASHBOARD);
        boolean gui = sender.hasPermission("minevanced.gui");
        boolean pack = sender instanceof Player;
        if (!admin && !dashboard && !gui && !pack) {
            sendNoPermission(sender);
            return;
        }
        plugin.respond(sender, plugin.languageManager().message("command.help.header"));
        if (admin) {
            plugin.respond(sender, plugin.languageManager().message("command.help.version"));
            plugin.respond(sender, plugin.languageManager().message("command.help.reload"));
            plugin.respond(sender, plugin.languageManager().message("command.help.update"));
            plugin.respond(sender, plugin.languageManager().message("command.help.status"));
        }
        if (admin || dashboard) {
            plugin.respond(sender, plugin.languageManager().message("command.help.web"));
        }
        if (admin || gui) {
            plugin.respond(sender, plugin.languageManager().message("command.help.gui"));
        }
        if (pack) {
            plugin.respond(sender, plugin.languageManager().message("command.help.pack"));
        }
    }

    private void handlePack(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.respond(sender, plugin.languageManager().message("command.pack.players-only"));
            return;
        }
        if (!plugin.settings().resourcePack().enabled()) {
            plugin.respond(player, plugin.languageManager().message("command.pack.disabled"));
            return;
        }
        if (plugin.resourcePackManager() == null || !plugin.resourcePackManager().offer(player)) {
            plugin.respond(player, plugin.languageManager().message("command.pack.unavailable"));
            return;
        }
        plugin.respond(player, plugin.languageManager().message("command.pack.sent"));
    }

    private void handleGui(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            plugin.respond(sender, plugin.languageManager().message("command.gui.players-only"));
            return;
        }
        if (!player.hasPermission("minevanced.gui")) {
            sendNoPermission(player);
            return;
        }
        if (plugin.guiManager() == null) {
            plugin.respond(player, plugin.languageManager().message("command.web.error",
                    Map.of("error", "GUI manager unavailable")));
            return;
        }
        plugin.guiManager().openMain(player);
    }

    private void sendNoPermission(CommandSender sender) {
        plugin.respond(sender, plugin.languageManager().message("command.no-permission"));
    }

    private void sendVersion(CommandSender sender) {
        Component message = plugin.languageManager().message("command.version.response", Map.of(
                "version", plugin.getPluginMeta().getVersion(),
                "core", plugin.coreManager().currentVersion(),
                "api", String.valueOf(CoreApi.VERSION),
                "server", plugin.getServer().getVersion()));
        plugin.respond(sender, message);
    }

    private void reload(CommandSender sender) {
        try {
            plugin.reloadAll();
            plugin.respond(sender, plugin.languageManager().message("command.reload.success"));
        } catch (Throwable throwable) {
            plugin.getLogger().log(Level.WARNING, "Reload failed", throwable);
            String error = throwable.getMessage() == null ? throwable.toString() : throwable.getMessage();
            plugin.respond(sender, plugin.languageManager().message("command.reload.failure", Map.of("error", error)));
        }
    }

    private void sendStatus(CommandSender sender) {
        Settings settings = plugin.settings();
        UpdateState state = plugin.updateManager().state();
        String updaterState = plugin.languageManager().plain(
                settings.updater().enabled() ? "updater.enabled" : "updater.disabled");

        plugin.respond(sender, plugin.languageManager().message("command.status.response", Map.of(
                "language", settings.language().code(),
                "core", plugin.coreManager().currentVersion(),
                "updater", updaterState,
                "repository", settings.updater().repository())));

        Optional<UpdateNotice> notice = plugin.updateManager().notice();
        if (notice.isPresent()) {
            UpdateNotice update = notice.get();
            if (update.restartRequired()) {
                plugin.respond(sender, plugin.languageManager().message("command.status.update-restart",
                        Map.of("latest", update.latestVersion())));
            } else {
                plugin.respond(sender, plugin.languageManager().message("command.status.update-available",
                        Map.of("current", update.currentVersion(), "latest", update.latestVersion())));
            }
        } else if (state.lastError() != null) {
            plugin.respond(sender, plugin.languageManager().message("command.status.error",
                    Map.of("error", state.lastError())));
        } else {
            plugin.respond(sender, plugin.languageManager().message("command.status.up-to-date"));
        }
    }

    private void update(CommandSender sender, String[] args) {
        if (args.length < 2) {
            plugin.respond(sender, plugin.languageManager().message("command.usage"));
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("check")) {
            plugin.respond(sender, plugin.languageManager().message("command.update.checking"));
            boolean download = plugin.settings().updater().autoDownload();
            plugin.updateManager().checkAsync(download, false, true)
                    .whenComplete((result, error) -> plugin.respond(sender,
                            UpdateResultFormatter.format(plugin.languageManager(), result, error)));
            return;
        }
        if (action.equals("apply")) {
            plugin.respond(sender, plugin.languageManager().message("command.update.applying"));
            plugin.updateManager().checkAsync(true, true, true)
                    .whenComplete((result, error) -> plugin.respond(sender,
                            UpdateResultFormatter.format(plugin.languageManager(), result, error)));
            return;
        }
        plugin.respond(sender, plugin.languageManager().message("command.usage"));
    }

    private void handleWeb(CommandSender sender, String[] args) {
        if (args.length >= 2) {
            String action = args[1].toLowerCase(Locale.ROOT);
            if (action.equals("status")) {
                if (!requireDashboard(sender)) {
                    return;
                }
                sendWebStatus(sender);
                return;
            }
            if (action.equals("stop") || action.equals("revoke")) {
                if (!sender.hasPermission("minevanced.admin")) {
                    sendNoPermission(sender);
                    return;
                }
                WebAccessManager web = plugin.webManager();
                if (web == null) {
                    plugin.respond(sender, plugin.languageManager().message("command.web.error",
                            Map.of("error", "web manager unavailable")));
                    return;
                }
                if (action.equals("stop")) {
                    web.stopTunnel();
                    plugin.respond(sender, plugin.languageManager().message("command.web.stopped"));
                } else {
                    web.revokeAll();
                    plugin.respond(sender, plugin.languageManager().message("command.web.revoked"));
                }
                return;
            }
            plugin.respond(sender, plugin.languageManager().message("command.usage"));
            return;
        }

        if (!requireDashboard(sender)) {
            return;
        }
        WebAccessManager web = plugin.webManager();
        if (web == null) {
            plugin.respond(sender, plugin.languageManager().message("command.web.error",
                    Map.of("error", "web manager unavailable")));
            return;
        }
        if (!plugin.settings().web().enabled()) {
            plugin.respond(sender, plugin.languageManager().message("command.web.disabled"));
            return;
        }

        plugin.respond(sender, plugin.languageManager().message("command.web.starting"));
        long minutes = plugin.settings().web().linkTtlMinutes();
        web.createAccessLink(sender).whenComplete((url, error) -> {
            if (error != null) {
                Throwable cause = error instanceof CompletionException && error.getCause() != null
                        ? error.getCause() : error;
                String detail = cause.getMessage() == null ? cause.toString() : cause.getMessage();
                plugin.respond(sender, plugin.languageManager().message("command.web.error",
                        Map.of("error", detail)));
                return;
            }
            Component link = Component.text(url)
                    .color(NamedTextColor.AQUA)
                    .decorate(TextDecoration.UNDERLINED)
                    .clickEvent(ClickEvent.openUrl(url));
            Component message = plugin.languageManager().message(
                    "command.web.link",
                    Map.of("minutes", String.valueOf(minutes)),
                    Map.of("url", link));
            plugin.respond(sender, message);
        });
    }

    private boolean requireDashboard(CommandSender sender) {
        if (!sender.hasPermission(DashboardPermissions.DASHBOARD)) {
            sendNoPermission(sender);
            return false;
        }
        return true;
    }

    private void sendWebStatus(CommandSender sender) {
        WebAccessManager web = plugin.webManager();
        if (web == null) {
            plugin.respond(sender, plugin.languageManager().message("command.web.error",
                    Map.of("error", "web manager unavailable")));
            return;
        }
        String local = web.localAddress();
        String localText = local == null ? plugin.languageManager().plain("web.server.disabled") : local;
        String tunnelState = plugin.languageManager().plain(
                web.tunnelRunning() ? "web.tunnel.running" : "web.tunnel.stopped");
        String tunnelUrl = web.tunnelUrl() == null ? "-" : web.tunnelUrl();
        plugin.respond(sender, plugin.languageManager().message("command.web.status", Map.of(
                "local", localText,
                "tunnel", tunnelState,
                "url", tunnelUrl,
                "sessions", String.valueOf(web.activeSessions()),
                "pending", String.valueOf(web.pendingLinks()))));
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        boolean admin = sender.hasPermission("minevanced.admin");
        boolean dashboard = sender.hasPermission(DashboardPermissions.DASHBOARD);
        boolean gui = sender.hasPermission("minevanced.gui");
        if (!admin && !dashboard && !gui) {
            return List.of();
        }
        if (args.length == 1) {
            if (admin) {
                return filter(ADMIN_SUBCOMMANDS, args[0]);
            }
            List<String> available = new java.util.ArrayList<>();
            if (dashboard) {
                available.add("web");
            }
            if (gui) {
                available.add("gui");
            }
            if (sender instanceof Player) {
                available.add("pack");
            }
            return filter(available, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("web")) {
            if (admin) {
                return filter(List.of("status", "stop", "revoke"), args[1]);
            }
            if (dashboard) {
                return filter(List.of("status"), args[1]);
            }
        }
        if (admin && args.length == 2 && args[0].equalsIgnoreCase("update")) {
            return filter(List.of("check", "apply"), args[1]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.startsWith(lower)).toList();
    }
}
