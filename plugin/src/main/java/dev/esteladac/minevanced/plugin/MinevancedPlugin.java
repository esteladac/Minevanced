package dev.esteladac.minevanced.plugin;

import dev.esteladac.minevanced.plugin.command.MinevancedCommand;
import dev.esteladac.minevanced.plugin.config.ConfigLoader;
import dev.esteladac.minevanced.plugin.config.Settings;
import dev.esteladac.minevanced.plugin.core.CoreHostBridge;
import dev.esteladac.minevanced.plugin.core.CoreManager;
import dev.esteladac.minevanced.plugin.install.JarInstaller;
import dev.esteladac.minevanced.plugin.lang.LanguageManager;
import dev.esteladac.minevanced.plugin.update.UpdateManager;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
    private JarInstaller jarInstaller;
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
        PluginCommand command = getCommand("minevanced");
        if (command != null) {
            MinevancedCommand executor = new MinevancedCommand(this);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("Command 'minevanced' is missing from plugin.yml.");
        }

        updateManager.start();
        getLogger().info("Minevanced enabled (bootstrap " + getPluginMeta().getVersion()
                + ", core " + coreManager.currentVersion() + ", language " + settings.language().code() + ").");
    }

    @Override
    public void onDisable() {
        if (updateManager != null) {
            updateManager.shutdown();
        }
        if (coreManager != null) {
            coreManager.shutdown();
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

    public Path jarPath() {
        return pluginJar;
    }

    /**
     * Reloads config.yml and language files, then asks the active core to reload.
     */
    public void reloadAll() throws Exception {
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
