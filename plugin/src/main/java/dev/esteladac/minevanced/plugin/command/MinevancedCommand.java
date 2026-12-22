package dev.esteladac.minevanced.plugin.command;

import dev.esteladac.minevanced.api.CoreApi;
import dev.esteladac.minevanced.api.UpdateNotice;
import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.update.UpdateResult;
import dev.esteladac.minevanced.plugin.update.UpdateState;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;

public final class MinevancedCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = List.of("version", "reload", "update", "status");

    private final MinevancedPlugin plugin;

    public MinevancedCommand(MinevancedPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("minevanced.admin")) {
            plugin.respond(sender, plugin.languageManager().message("command.no-permission"));
            return true;
        }
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "version" -> sendVersion(sender);
            case "reload" -> reload(sender);
            case "status" -> sendStatus(sender);
            case "update" -> update(sender, args);
            default -> plugin.respond(sender, plugin.languageManager().message("command.unknown"));
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        plugin.respond(sender, plugin.languageManager().message("command.help.header"));
        plugin.respond(sender, plugin.languageManager().message("command.help.version"));
        plugin.respond(sender, plugin.languageManager().message("command.help.reload"));
        plugin.respond(sender, plugin.languageManager().message("command.help.update"));
        plugin.respond(sender, plugin.languageManager().message("command.help.status"));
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
                    .whenComplete((result, error) -> plugin.respond(sender, formatResult(result, error)));
            return;
        }
        if (action.equals("apply")) {
            plugin.respond(sender, plugin.languageManager().message("command.update.applying"));
            plugin.updateManager().checkAsync(true, true, true)
                    .whenComplete((result, error) -> plugin.respond(sender, formatResult(result, error)));
            return;
        }
        plugin.respond(sender, plugin.languageManager().message("command.usage"));
    }

    private Component formatResult(UpdateResult result, Throwable error) {
        if (error != null) {
            String detail = error.getMessage() == null ? error.toString() : error.getMessage();
            return plugin.languageManager().message("command.update.error", Map.of("error", detail));
        }
        if (result == null) {
            return plugin.languageManager().message("command.update.error", Map.of("error", "unknown error"));
        }
        return switch (result.status()) {
            case UP_TO_DATE -> plugin.languageManager().message("command.update.up-to-date",
                    Map.of("version", valueOrUnknown(result.currentVersion())));
            case UPDATE_AVAILABLE -> plugin.languageManager().message("command.update.available",
                    Map.of("current", valueOrUnknown(result.currentVersion()),
                            "latest", valueOrUnknown(result.latestVersion())));
            case DOWNLOADED -> plugin.languageManager().message("command.update.downloaded",
                    Map.of("version", valueOrUnknown(result.latestVersion())));
            case APPLIED -> plugin.languageManager().message("command.update.applied",
                    Map.of("version", valueOrUnknown(result.latestVersion())));
            case RESTART_REQUIRED -> plugin.languageManager().message("command.update.restart-required",
                    Map.of("version", valueOrUnknown(result.latestVersion())));
            case DISABLED -> plugin.languageManager().message("command.update.disabled");
            case BUSY -> plugin.languageManager().message("command.update.busy");
            case ERROR -> plugin.languageManager().message("command.update.error",
                    Map.of("error", valueOrUnknown(result.detail())));
        };
    }

    private static String valueOrUnknown(String value) {
        return value == null || value.isBlank() ? "?" : value;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("minevanced.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("update")) {
            return filter(List.of("check", "apply"), args[1]);
        }
        return List.of();
    }

    private static List<String> filter(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.startsWith(lower)).toList();
    }
}
