package dev.esteladac.minevanced.plugin.gui;

import dev.esteladac.minevanced.plugin.MinevancedPlugin;
import dev.esteladac.minevanced.plugin.command.UpdateResultFormatter;
import dev.esteladac.minevanced.plugin.config.Language;
import dev.esteladac.minevanced.plugin.config.PauseSettings;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.config.UpdaterSettings;
import dev.esteladac.minevanced.plugin.config.WebSettings;
import dev.esteladac.minevanced.plugin.update.UpdateState;
import dev.esteladac.minevanced.plugin.web.DashboardPermissions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Chest-menu control panel for Minevanced. Settings and actions are filtered
 * with the same permission nodes as the web dashboard.
 */
public final class MinevancedGui implements Listener {
    private static final int SIZE = 27;
    private static final int SLOT_BACK = 18;
    private static final int SLOT_CLOSE = 26;

    private final MinevancedPlugin plugin;
    private final Set<UUID> busyPlayers = ConcurrentHashMap.newKeySet();

    public MinevancedGui(MinevancedPlugin plugin) {
        this.plugin = plugin;
    }

    public void register() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    public void openMain(Player player) {
        open(player, MenuType.MAIN);
    }

    private void open(Player player, MenuType type) {
        if (!plugin.isEnabled() || !player.isOnline()) {
            return;
        }
        try {
            player.getScheduler().run(plugin, task -> openNow(player, type), () -> {
            });
        } catch (RuntimeException exception) {
            plugin.getLogger().log(Level.FINE, "Could not schedule GUI open", exception);
        }
    }

    private void openNow(Player player, MenuType type) {
        if (!plugin.isEnabled() || !player.isOnline()) {
            return;
        }
        GuiHolder holder = new GuiHolder(type);
        Inventory inventory = plugin.getServer().createInventory(holder, SIZE,
                plugin.languageManager().body("gui.title." + type.key()));
        holder.setInventory(inventory);
        fill(inventory, player);

        switch (type) {
            case MAIN -> buildMain(inventory, player);
            case GENERAL -> buildGeneral(inventory, player);
            case SERVER -> buildServer(inventory, player);
            case UPDATER -> buildUpdater(inventory, player);
            case WEB -> buildWeb(inventory, player);
            case ACTIONS -> buildActions(inventory, player);
        }
        player.openInventory(inventory);
    }

    /**
     * Rebuilds the currently open menu when the resource pack finishes loading
     * so styled item models are applied immediately.
     */
    public void refreshOpen(Player player) {
        if (!plugin.isEnabled() || !player.isOnline()) {
            return;
        }
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof GuiHolder holder) {
            openNow(player, holder.type());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryClick(InventoryClickEvent event) {
        InventoryHolder topHolder = event.getView().getTopInventory().getHolder();
        if (!(topHolder instanceof GuiHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= SIZE || busyPlayers.contains(player.getUniqueId())) {
            return;
        }
        handleClick(player, holder.type(), slot, event.getClick());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof GuiHolder) {
            event.setCancelled(true);
        }
    }

    private void buildMain(Inventory inventory, Player player) {
        Settings settings = plugin.settings();
        String pausedState = serverState();

        inventory.setItem(4, simpleItem(styled(player), Material.BOOK, "info",
                lang().body("gui.main.info.name", ph("version", plugin.getPluginMeta().getVersion())),
                List.of(
                        lang().body("gui.main.info.lore1",
                                ph("core", plugin.coreManager().currentVersion())),
                        lang().body("gui.main.info.lore2", ph("state", pausedState)),
                        lang().body("gui.main.info.lore3", ph("language", languageName(settings.language()))))));

        if (player.hasPermission(DashboardPermissions.SETTINGS_GENERAL)) {
            place(player, inventory, 10, Material.PAPER, "general", "gui.main.general.name",
                    ph("language", languageName(settings.language()),
                            "value", onOff(settings.notifyAdminsOnJoin())),
                    "gui.main.general.lore1", "gui.main.general.lore2", "gui.lore.click-open");
        }
        if (player.hasPermission(DashboardPermissions.SETTINGS_SERVER)) {
            place(player, inventory, 11, Material.CLOCK, "server", "gui.main.server.name",
                    ph("value", onOff(settings.pauseWhenEmpty().enabled()),
                            "delay", String.valueOf(settings.pauseWhenEmpty().delaySeconds()),
                            "state", pausedState),
                    "gui.main.server.lore1", "gui.main.server.lore2", "gui.main.server.lore3",
                    "gui.lore.click-open");
        }
        if (player.hasPermission(DashboardPermissions.SETTINGS_UPDATER)) {
            place(player, inventory, 12, Material.HOPPER, "updater", "gui.main.updater.name",
                    ph("value", onOff(settings.updater().enabled()),
                            "autodl", onOff(settings.updater().autoDownload()),
                            "autoapply", onOff(settings.updater().autoApply()),
                            "repo", settings.updater().repository()),
                    "gui.main.updater.lore1", "gui.main.updater.lore2", "gui.main.updater.lore3",
                    "gui.lore.click-open");
        }
        if (player.hasPermission(DashboardPermissions.SETTINGS_WEB)) {
            place(player, inventory, 14, Material.MAP, "web", "gui.main.web.name",
                    ph("value", onOff(settings.web().enabled()),
                            "port", String.valueOf(settings.web().port()),
                            "state", tunnelState()),
                    "gui.main.web.lore1", "gui.main.web.lore2", "gui.lore.click-open");
        }
        if (player.hasPermission(DashboardPermissions.ACTIONS_RELOAD)
                || player.hasPermission(DashboardPermissions.ACTIONS_UPDATE)) {
            place(player, inventory, 16, Material.LEVER, "actions", "gui.main.actions.name", Map.of(),
                    "gui.main.actions.lore1", "gui.lore.click-open");
        }
        placeClose(player, inventory);
    }

    private void buildGeneral(Inventory inventory, Player player) {
        Settings settings = plugin.settings();
        place(player, inventory, 10, Material.PAPER, "language", "gui.general.language.name",
                ph("language", languageName(settings.language())),
                "gui.general.language.lore1", "gui.general.language.lore2");
        place(player, inventory, 12, toggleMaterial(settings.notifyAdminsOnJoin()), "notify",
                "gui.general.notify.name",
                ph("value", onOff(settings.notifyAdminsOnJoin())),
                "gui.general.notify.lore1", "gui.general.notify.lore2");
        placeNavigation(player, inventory);
    }

    private void buildServer(Inventory inventory, Player player) {
        PauseSettings pause = plugin.settings().pauseWhenEmpty();
        place(player, inventory, 10, toggleMaterial(pause.enabled()), "pause", "gui.server.pause.name",
                ph("value", onOff(pause.enabled())),
                "gui.server.pause.lore1", "gui.server.pause.lore2");
        place(player, inventory, 12, Material.REPEATER, "timer", "gui.server.delay.name",
                ph("delay", String.valueOf(pause.delaySeconds())),
                "gui.server.delay.lore1", "gui.server.delay.lore2");
        place(player, inventory, 14, Material.COMPASS, "power", "gui.server.state.name",
                ph("state", serverState()),
                "gui.server.state.lore1");
        placeNavigation(player, inventory);
    }

    private void buildUpdater(Inventory inventory, Player player) {
        UpdaterSettings updater = plugin.settings().updater();
        place(player, inventory, 10, toggleMaterial(updater.enabled()), "power", "gui.updater.enabled.name",
                ph("value", onOff(updater.enabled())),
                "gui.updater.enabled.lore1", "gui.updater.enabled.lore2");
        place(player, inventory, 11, toggleMaterial(updater.checkOnStartup()), "startup",
                "gui.updater.check-on-startup.name",
                ph("value", onOff(updater.checkOnStartup())),
                "gui.updater.check-on-startup.lore1", "gui.updater.check-on-startup.lore2");
        place(player, inventory, 12, toggleMaterial(updater.autoDownload()), "download",
                "gui.updater.auto-download.name",
                ph("value", onOff(updater.autoDownload())),
                "gui.updater.auto-download.lore1", "gui.updater.auto-download.lore2");
        place(player, inventory, 13, toggleMaterial(updater.autoApply()), "apply",
                "gui.updater.auto-apply.name",
                ph("value", onOff(updater.autoApply())),
                "gui.updater.auto-apply.lore1", "gui.updater.auto-apply.lore2");
        place(player, inventory, 14, toggleMaterial(updater.includePrereleases()), "flask",
                "gui.updater.include-prereleases.name",
                ph("value", onOff(updater.includePrereleases())),
                "gui.updater.include-prereleases.lore1", "gui.updater.include-prereleases.lore2");
        place(player, inventory, 15, Material.CLOCK, "timer", "gui.updater.initial-delay.name",
                ph("delay", String.valueOf(updater.initialDelaySeconds())),
                "gui.updater.initial-delay.lore1", "gui.updater.initial-delay.lore2");
        place(player, inventory, 16, Material.COMPASS, "timer", "gui.updater.interval.name",
                ph("minutes", String.valueOf(updater.checkIntervalMinutes())),
                "gui.updater.interval.lore1", "gui.updater.interval.lore2");
        place(player, inventory, 21, Material.NAME_TAG, "repo", "gui.updater.repository.name",
                ph("repo", updater.repository()),
                "gui.updater.repository.lore1", "gui.updater.repository.lore2");
        placeNavigation(player, inventory);
    }

    private void buildWeb(Inventory inventory, Player player) {
        WebSettings web = plugin.settings().web();
        place(player, inventory, 10, toggleMaterial(web.enabled()), "web", "gui.web.enabled.name",
                ph("value", onOff(web.enabled())), "gui.web.enabled.lore1");
        place(player, inventory, 11, Material.COMPASS, "server", "gui.web.address.name",
                ph("address", web.bindAddress(), "port", String.valueOf(web.port())),
                "gui.web.address.lore1");
        place(player, inventory, 12, Material.CLOCK, "timer", "gui.web.ttl.name",
                ph("link", String.valueOf(web.linkTtlMinutes()),
                        "session", String.valueOf(web.sessionTtlMinutes())),
                "gui.web.ttl.lore1");
        place(player, inventory, 13, toggleMaterial(web.autoDownloadCloudflared()), "download",
                "gui.web.cloudflared-auto.name",
                ph("value", onOff(web.autoDownloadCloudflared())), "gui.web.cloudflared-auto.lore1");
        place(player, inventory, 14, Material.NAME_TAG, "download", "gui.web.cloudflared-path.name",
                ph("path", web.cloudflaredPath()), "gui.web.cloudflared-path.lore1");
        String tunnelUrl = plugin.webManager() == null || plugin.webManager().tunnelUrl() == null
                ? "-" : plugin.webManager().tunnelUrl();
        place(player, inventory, 15, Material.ENDER_EYE, "tunnel", "gui.web.tunnel.name",
                ph("state", tunnelState(), "url", tunnelUrl), "gui.web.tunnel.lore1");
        int sessions = plugin.webManager() == null ? 0 : plugin.webManager().activeSessions();
        int pending = plugin.webManager() == null ? 0 : plugin.webManager().pendingLinks();
        place(player, inventory, 16, Material.BOOK, "sessions", "gui.web.sessions.name",
                ph("sessions", String.valueOf(sessions), "pending", String.valueOf(pending)),
                "gui.web.sessions.lore1");
        place(player, inventory, 17, Material.PAPER, "note", "gui.web.note.name", Map.of(),
                "gui.web.note.lore1", "gui.lore.read-only");
        placeNavigation(player, inventory);
    }

    private void buildActions(Inventory inventory, Player player) {
        if (player.hasPermission(DashboardPermissions.ACTIONS_RELOAD)) {
            place(player, inventory, 10, Material.REDSTONE, "reload", "gui.actions.reload.name", Map.of(),
                    "gui.actions.reload.lore1");
        }
        if (player.hasPermission(DashboardPermissions.ACTIONS_UPDATE)) {
            place(player, inventory, 12, Material.CLOCK, "check", "gui.actions.update-check.name", Map.of(),
                    "gui.actions.update-check.lore1");
            place(player, inventory, 14, Material.EMERALD, "apply", "gui.actions.update-apply.name", Map.of(),
                    "gui.actions.update-apply.lore1");
        }
        placeNavigation(player, inventory);
    }

    private void handleClick(Player player, MenuType type, int slot, ClickType click) {
        if (slot == SLOT_CLOSE) {
            player.closeInventory();
            return;
        }
        if (slot == SLOT_BACK && type != MenuType.MAIN) {
            openNow(player, MenuType.MAIN);
            return;
        }

        Settings settings = plugin.settings();
        switch (type) {
            case MAIN -> handleMainClick(player, slot);
            case GENERAL -> handleGeneralClick(player, slot, settings);
            case SERVER -> handleServerClick(player, slot, settings, click);
            case UPDATER -> handleUpdaterClick(player, slot, settings, click);
            case WEB -> {
            }
            case ACTIONS -> handleActionsClick(player, slot);
        }
    }

    private void handleMainClick(Player player, int slot) {
        switch (slot) {
            case 10 -> {
                if (require(player, DashboardPermissions.SETTINGS_GENERAL)) {
                    openNow(player, MenuType.GENERAL);
                }
            }
            case 11 -> {
                if (require(player, DashboardPermissions.SETTINGS_SERVER)) {
                    openNow(player, MenuType.SERVER);
                }
            }
            case 12 -> {
                if (require(player, DashboardPermissions.SETTINGS_UPDATER)) {
                    openNow(player, MenuType.UPDATER);
                }
            }
            case 14 -> {
                if (require(player, DashboardPermissions.SETTINGS_WEB)) {
                    openNow(player, MenuType.WEB);
                }
            }
            case 16 -> {
                if (player.hasPermission(DashboardPermissions.ACTIONS_RELOAD)
                        || player.hasPermission(DashboardPermissions.ACTIONS_UPDATE)) {
                    openNow(player, MenuType.ACTIONS);
                }
            }
            default -> {
            }
        }
    }

    private void handleGeneralClick(Player player, int slot, Settings settings) {
        if (!require(player, DashboardPermissions.SETTINGS_GENERAL)) {
            return;
        }
        if (slot == 10) {
            Language next = settings.language() == Language.EN ? Language.FR : Language.EN;
            saveSettings(player, new Settings(next, settings.notifyAdminsOnJoin(),
                    settings.pauseWhenEmpty(), settings.updater(), settings.web(), settings.resourcePack()),
                    MenuType.GENERAL);
        } else if (slot == 12) {
            saveSettings(player, new Settings(settings.language(), !settings.notifyAdminsOnJoin(),
                    settings.pauseWhenEmpty(), settings.updater(), settings.web(), settings.resourcePack()),
                    MenuType.GENERAL);
        }
    }

    private void handleServerClick(Player player, int slot, Settings settings, ClickType click) {
        if (!require(player, DashboardPermissions.SETTINGS_SERVER)) {
            return;
        }
        PauseSettings pause = settings.pauseWhenEmpty();
        if (slot == 10) {
            saveSettings(player, withPause(settings,
                    new PauseSettings(!pause.enabled(), pause.delaySeconds())), MenuType.SERVER);
        } else if (slot == 12) {
            Integer delta = delta(click);
            if (delta == null) {
                return;
            }
            int delay = Math.max(1, Math.min(86400, pause.delaySeconds() + delta));
            saveSettings(player, withPause(settings, new PauseSettings(pause.enabled(), delay)),
                    MenuType.SERVER);
        }
    }

    private void handleUpdaterClick(Player player, int slot, Settings settings, ClickType click) {
        if (!require(player, DashboardPermissions.SETTINGS_UPDATER)) {
            return;
        }
        UpdaterSettings u = settings.updater();
        switch (slot) {
            case 10 -> saveSettings(player, withUpdater(settings, copyUpdater(u, !u.enabled(),
                    u.checkOnStartup(), u.initialDelaySeconds(), u.checkIntervalMinutes(),
                    u.autoDownload(), u.autoApply(), u.includePrereleases())), MenuType.UPDATER);
            case 11 -> saveSettings(player, withUpdater(settings, copyUpdater(u, u.enabled(),
                    !u.checkOnStartup(), u.initialDelaySeconds(), u.checkIntervalMinutes(),
                    u.autoDownload(), u.autoApply(), u.includePrereleases())), MenuType.UPDATER);
            case 12 -> saveSettings(player, withUpdater(settings, copyUpdater(u, u.enabled(),
                    u.checkOnStartup(), u.initialDelaySeconds(), u.checkIntervalMinutes(),
                    !u.autoDownload(), u.autoApply(), u.includePrereleases())), MenuType.UPDATER);
            case 13 -> saveSettings(player, withUpdater(settings, copyUpdater(u, u.enabled(),
                    u.checkOnStartup(), u.initialDelaySeconds(), u.checkIntervalMinutes(),
                    u.autoDownload(), !u.autoApply(), u.includePrereleases())), MenuType.UPDATER);
            case 14 -> saveSettings(player, withUpdater(settings, copyUpdater(u, u.enabled(),
                    u.checkOnStartup(), u.initialDelaySeconds(), u.checkIntervalMinutes(),
                    u.autoDownload(), u.autoApply(), !u.includePrereleases())), MenuType.UPDATER);
            case 15 -> {
                Integer delta = delta(click);
                if (delta == null) {
                    return;
                }
                int delay = Math.max(0, Math.min(86400, u.initialDelaySeconds() + delta));
                saveSettings(player, withUpdater(settings, copyUpdater(u, u.enabled(),
                        u.checkOnStartup(), delay, u.checkIntervalMinutes(),
                        u.autoDownload(), u.autoApply(), u.includePrereleases())), MenuType.UPDATER);
            }
            case 16 -> {
                Integer delta = delta(click);
                if (delta == null) {
                    return;
                }
                int interval = Math.max(1, Math.min(525600, u.checkIntervalMinutes() + delta));
                saveSettings(player, withUpdater(settings, copyUpdater(u, u.enabled(),
                        u.checkOnStartup(), u.initialDelaySeconds(), interval,
                        u.autoDownload(), u.autoApply(), u.includePrereleases())), MenuType.UPDATER);
            }
            default -> {
            }
        }
    }

    private void handleActionsClick(Player player, int slot) {
        if (slot == 10) {
            if (require(player, DashboardPermissions.ACTIONS_RELOAD)) {
                runReload(player);
            }
        } else if (slot == 12) {
            if (require(player, DashboardPermissions.ACTIONS_UPDATE)) {
                runUpdate(player, false);
            }
        } else if (slot == 14) {
            if (require(player, DashboardPermissions.ACTIONS_UPDATE)) {
                runUpdate(player, true);
            }
        }
    }

    private void runReload(Player player) {
        UUID id = player.getUniqueId();
        if (!busyPlayers.add(id)) {
            return;
        }
        plugin.callOnGlobal(() -> {
            plugin.reloadAll();
            return null;
        }).whenComplete((ignored, error) -> {
            busyPlayers.remove(id);
            runOnPlayer(player, () -> {
                if (error != null) {
                    player.sendMessage(lang().message("command.reload.failure",
                            Map.of("error", errorMessage(error))));
                } else {
                    player.sendMessage(lang().message("command.reload.success"));
                }
                reopenIfViewing(player, MenuType.ACTIONS);
            });
        });
    }

    private void runUpdate(Player player, boolean apply) {
        UUID id = player.getUniqueId();
        if (!busyPlayers.add(id)) {
            return;
        }
        player.sendMessage(lang().message(apply ? "command.update.applying" : "command.update.checking"));
        boolean download = apply || plugin.settings().updater().autoDownload();
        plugin.updateManager().checkAsync(download, apply, true).whenComplete((result, error) -> {
            busyPlayers.remove(id);
            runOnPlayer(player, () -> {
                player.sendMessage(UpdateResultFormatter.format(lang(), result, error));
                reopenIfViewing(player, MenuType.ACTIONS);
            });
        });
    }

    private void saveSettings(Player player, Settings updated, MenuType reopen) {
        UUID id = player.getUniqueId();
        if (!busyPlayers.add(id)) {
            return;
        }
        plugin.updateSettings(updated).whenComplete((ignored, error) -> {
            busyPlayers.remove(id);
            runOnPlayer(player, () -> {
                if (error != null) {
                    player.sendMessage(lang().message("gui.message.save-failed",
                            Map.of("error", errorMessage(error))));
                }
                reopenIfViewing(player, reopen);
            });
        });
    }

    private void reopenIfViewing(Player player, MenuType type) {
        if (player.isOnline()
                && player.getOpenInventory().getTopInventory().getHolder() instanceof GuiHolder) {
            openNow(player, type);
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
            plugin.getLogger().log(Level.FINE, "Could not schedule GUI callback", exception);
        }
    }

    private boolean require(Player player, String permission) {
        if (!player.hasPermission(permission)) {
            player.sendMessage(lang().message("command.no-permission"));
            return false;
        }
        return true;
    }

    private static Integer delta(ClickType click) {
        boolean left = click.isLeftClick();
        boolean right = click.isRightClick();
        if (!left && !right) {
            return null;
        }
        int step = click.isShiftClick() ? 60 : 1;
        return right ? -step : step;
    }

    private static Settings withPause(Settings settings, PauseSettings pause) {
        return new Settings(settings.language(), settings.notifyAdminsOnJoin(), pause,
                settings.updater(), settings.web(), settings.resourcePack());
    }

    private static Settings withUpdater(Settings settings, UpdaterSettings updater) {
        return new Settings(settings.language(), settings.notifyAdminsOnJoin(),
                settings.pauseWhenEmpty(), updater, settings.web(), settings.resourcePack());
    }

    private static UpdaterSettings copyUpdater(UpdaterSettings u, boolean enabled, boolean checkOnStartup,
                                               int initialDelay, int interval, boolean autoDownload,
                                               boolean autoApply, boolean includePrereleases) {
        return new UpdaterSettings(enabled, u.repository(), checkOnStartup, initialDelay, interval,
                autoDownload, autoApply, includePrereleases);
    }

    private static String errorMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null ? cause.toString() : cause.getMessage();
    }

    private void fill(Inventory inventory, Player player) {
        ItemStack filler = simpleItem(styled(player), Material.PURPLE_STAINED_GLASS_PANE, "filler",
                Component.empty(), List.of());
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler.clone());
        }
    }

    private void placeNavigation(Player player, Inventory inventory) {
        place(player, inventory, SLOT_BACK, Material.ARROW, "back", "gui.item.back", Map.of(),
                "gui.lore.back");
        placeClose(player, inventory);
    }

    private void placeClose(Player player, Inventory inventory) {
        place(player, inventory, SLOT_CLOSE, Material.BARRIER, "close", "gui.item.close", Map.of(),
                "gui.lore.close");
    }

    private void place(Player player, Inventory inventory, int slot, Material material, String icon,
                       String nameKey, Map<String, String> placeholders, String... loreKeys) {
        List<Component> lore = new ArrayList<>();
        for (String loreKey : loreKeys) {
            lore.add(lang().body(loreKey, placeholders));
        }
        inventory.setItem(slot, simpleItem(styled(player), material, icon,
                lang().body(nameKey, placeholders), lore));
    }

    private ItemStack simpleItem(boolean styled, Material material, String icon,
                                 Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            if (styled && icon != null) {
                meta.setItemModel(new NamespacedKey(plugin, "gui_" + icon));
            }
            if (name != null) {
                meta.displayName(name);
            }
            if (lore != null && !lore.isEmpty()) {
                meta.lore(lore);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private boolean styled(Player player) {
        return plugin.resourcePackManager() != null && plugin.resourcePackManager().isPackActive(player);
    }

    private static Material toggleMaterial(boolean enabled) {
        return enabled ? Material.PINK_DYE : Material.GRAY_DYE;
    }

    private String onOff(boolean value) {
        return lang().plain(value ? "gui.state.enabled" : "gui.state.disabled");
    }

    private String languageName(Language language) {
        return lang().plain("gui.language." + language.code());
    }

    private String serverState() {
        boolean paused = plugin.pauseManager() != null && plugin.pauseManager().isPaused();
        return lang().plain(paused ? "gui.state.paused" : "gui.state.running");
    }

    private String tunnelState() {
        boolean running = plugin.webManager() != null && plugin.webManager().tunnelRunning();
        return lang().plain(running ? "web.tunnel.running" : "web.tunnel.stopped");
    }

    private static Map<String, String> ph(String... pairs) {
        Map<String, String> result = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            result.put(pairs[i], pairs[i + 1]);
        }
        return result;
    }

    private dev.esteladac.minevanced.plugin.lang.LanguageManager lang() {
        return plugin.languageManager();
    }

    private enum MenuType {
        MAIN("main"),
        GENERAL("general"),
        SERVER("server"),
        UPDATER("updater"),
        WEB("web"),
        ACTIONS("actions");

        private final String key;

        MenuType(String key) {
            this.key = key;
        }

        String key() {
            return key;
        }
    }

    private static final class GuiHolder implements InventoryHolder {
        private final MenuType type;
        private Inventory inventory;

        private GuiHolder(MenuType type) {
            this.type = type;
        }

        MenuType type() {
            return type;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }
}
