package dev.esteladac.minevanced.plugin;

import dev.esteladac.minevanced.plugin.command.MinevancedCommand;
import dev.esteladac.minevanced.plugin.config.ConfigLoader;
import dev.esteladac.minevanced.plugin.config.ConfigWriter;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.core.CoreHostBridge;
import dev.esteladac.minevanced.plugin.core.CoreManager;
import dev.esteladac.minevanced.plugin.gui.MinevancedGui;
import dev.esteladac.minevanced.plugin.install.JarInstaller;
import dev.esteladac.minevanced.plugin.lang.LanguageManager;
import dev.esteladac.minevanced.plugin.server.ServerPauseManager;
import dev.esteladac.minevanced.plugin.update.UpdateManager;
import dev.esteladac.minevanced.plugin.vanish.VanishCommand;
import dev.esteladac.minevanced.plugin.vanish.VanishManager;
import dev.esteladac.minevanced.plugin.web.WebAccessManager;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public final class MinevancedPlugin extends JavaPlugin {
    private volatile Settings settings;
    private LanguageManager languageManager;
    private CoreManager coreManager;
    private UpdateManager updateManager;
    private WebAccessManager webManager;
    private ServerPauseManager pauseManager;
    private VanishManager vanishManager;
    private MinevancedGui guiManager;
    private JarInstaller jarInstaller;
    private final Object settingsLock = new Object();
    private Path pluginJar;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        pluginJar = resolveJarPath();
        jarInstaller = new JarInstaller(getLogger());

        settings = ConfigLoader.load(getDataFolder().toPath().resolve("config.yml"), getLogger());
        languageManager = new LanguageManager(getDataFolder().toPath(), getLogger());
        languageManager.reload(settings.language(), pluginJar);

        coreManager = new CoreManager(this, new CoreHostBridge(this));
        try {
            coreManager.start();
        } catch (Exception exception) {
            getLogger().log(Level.SEVERE, "Could not start Minevanced core", exception);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (coreManager.currentJar() != null) {
            languageManager.reload(settings.language(), coreManager.currentJar());
        }

        updateManager = new UpdateManager(this);
        guiManager = new MinevancedGui(this);
        guiManager.register();
        vanishManager = new VanishManager(this);
        vanishManager.register();
        PluginCommand command = getCommand("minevanced");
        if (command != null) {
            MinevancedCommand executor = new MinevancedCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("Command 'minevanced' is missing from plugin.yml.");
        }
        PluginCommand vanishCommand = getCommand("vanish");
        if (vanishCommand != null) {
            VanishCommand executor = new VanishCommand(this);
            vanishCommand.setExecutor(executor);
            vanishCommand.setTabCompleter(executor);
        } else {
            getLogger().warning("Command 'vanish' is missing from plugin.yml.");
        }

        updateManager.start();

        webManager = new WebAccessManager(this);
        webManager.start();

        pauseManager = new ServerPauseManager(this);
        pauseManager.registerListener();
        pauseManager.apply(settings.pauseWhenEmpty());

        getLogger().info("Minevanced enabled (bootstrap " + getPluginMeta().getVersion()
                + ", core " + coreManager.currentVersion() + ", language " + settings.language().code() + ").");
    }

    @Override
    public void onDisable() {
        if (webManager != null) {
            webManager.shutdown();
        }
        if (updateManager != null) {
            updateManager.shutdown();
        }
        if (coreManager != null) {
            coreManager.shutdown();
        }
        if (pauseManager != null) {
            pauseManager.shutdown();
        }
        getLogger().info("Minevanced disabled.");
    }

    public Settings settings() {
        return settings;
    }

    public LanguageManager languageManager() {
        return languageManager;
    }

    public CoreManager coreManager() {
        return coreManager;
    }

    public UpdateManager updateManager() {
        return updateManager;
    }

    public WebAccessManager webManager() {
        return webManager;
    }

    public ServerPauseManager pauseManager() {
        return pauseManager;
    }

    public MinevancedGui guiManager() {
        return guiManager;
    }

    public VanishManager vanishManager() {
        return vanishManager;
    }

    public Path jarPath() {
        return pluginJar;
    }

    /**
     * Reloads config.yml and language files, then asks the active core to reload.
     */
    public synchronized void reloadAll() throws Exception {
        Settings previous = settings;
        Settings loaded = ConfigLoader.load(getDataFolder().toPath().resolve("config.yml"), getLogger());
        settings = loaded;
        Path defaultsJar = coreManager != null && coreManager.currentJar() != null
                ? coreManager.currentJar() : pluginJar;
        languageManager.reload(loaded.language(), defaultsJar);
        if (updateManager != null) {
            updateManager.reconfigure(loaded.updater());
        }
        if (coreManager != null) {
            coreManager.reloadCore();
        }
        if (pauseManager != null) {
            pauseManager.apply(loaded.pauseWhenEmpty());
        }
        if (webManager != null && previous != null && !previous.web().equals(loaded.web())) {
            getLogger().warning("Web settings changed in config.yml; restart the server to apply them.");
        }
    }

    /**
     * Writes config.yml asynchronously and reloads the plugin on Folia's global
     * region thread. Used by the dashboard and the GUI so edits are serialized.
     */
    public CompletableFuture<Void> updateSettings(Settings updated) {
        CompletableFuture<Void> future = new CompletableFuture<>();
        if (!isEnabled()) {
            future.completeExceptionally(new IllegalStateException("Plugin is not enabled."));
            return future;
        }
        try {
            getServer().getAsyncScheduler().runNow(this, task -> {
                if (!isEnabled()) {
                    future.completeExceptionally(new IllegalStateException("Plugin is disabling."));
                    return;
                }
                try {
                    synchronized (settingsLock) {
                        ConfigWriter.write(getDataFolder().toPath().resolve("config.yml"), updated);
                        callOnGlobal(() -> {
                            reloadAll();
                            return null;
                        }).join();
                    }
                    future.complete(null);
                } catch (Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RuntimeException exception) {
            future.completeExceptionally(exception);
        }
        return future;
    }

    /**
     * Runs an action on Folia's global region thread and returns its result.
     */
    public <T> CompletableFuture<T> callOnGlobal(Callable<T> action) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (!isEnabled() || coreManager == null) {
            future.completeExceptionally(new IllegalStateException("Plugin is not enabled."));
            return future;
        }
        try {
            getServer().getGlobalRegionScheduler().execute(this, () -> {
                try {
                    future.complete(action.call());
                } catch (Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (RuntimeException exception) {
            future.completeExceptionally(exception);
        }
        return future;
    }

    public boolean installMainJar(Path sourceJar) {
        if (jarInstaller == null) {
            return false;
        }
        return jarInstaller.installMainJar(pluginJar, sourceJar);
    }

    public void respond(CommandSender sender, Component component) {
        if (!isEnabled()) {
            return;
        }
        if (sender instanceof Player player) {
            try {
                player.getScheduler().run(this, task -> player.sendMessage(component), () -> {
                });
            } catch (RuntimeException exception) {
                getLogger().log(Level.FINE, "Could not schedule command response", exception);
            }
            return;
        }
        try {
            getServer().getGlobalRegionScheduler().execute(this, () -> sender.sendMessage(component));
        } catch (RuntimeException exception) {
            try {
                sender.sendMessage(component);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private Path resolveJarPath() {
        try {
            if (getClass().getProtectionDomain() == null
                    || getClass().getProtectionDomain().getCodeSource() == null) {
                return null;
            }
            Path path = Paths.get(getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isRegularFile(path) ? path : null;
        } catch (URISyntaxException | RuntimeException exception) {
            getLogger().log(Level.WARNING, "Could not resolve plugin jar path", exception);
            return null;
        }
    }
}
