package io.tebex.plugin;

import com.google.common.collect.Lists;
import dev.dejvokep.boostedyaml.YamlDocument;
import io.tebex.plugin.api.TebexShop;
import io.tebex.plugin.command.BuyCommand;
import io.tebex.plugin.command.FreeReminderCommand;
import io.tebex.plugin.command.TebexCommandExecutor;
import io.tebex.plugin.event.InventoryClickListener;
import io.tebex.plugin.event.PlayerJoinListener;
import io.tebex.plugin.manager.CooldownManager;
import io.tebex.plugin.manager.FreePackageTracker;
import io.tebex.plugin.placeholder.BukkitNamePlaceholder;
import io.tebex.plugin.placeholder.TebexPlaceholderExpansion;
import io.tebex.plugin.shop.TebexShopService;
import io.tebex.plugin.util.FoliaUtil;
import io.tebex.plugin.util.MiniMessageUtil;
import io.tebex.sdk.Tebex;
import io.tebex.sdk.obj.ServerEvent;
import io.tebex.sdk.placeholder.PlaceholderManager;
import io.tebex.sdk.platform.BasePluginPlatform;
import io.tebex.sdk.platform.config.ServerPlatformConfig;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

public final class TebexBukkitPlugin extends JavaPlugin {
    private BukkitPluginPlatform platform;
    private final AtomicInteger minutesSinceFreeReminder = new AtomicInteger();

    public BukkitPluginPlatform getPlatform() {
        return platform;
    }

    @Override
    public void onEnable() {
        platform = new BukkitPluginPlatform(this);
        Tebex.init(platform);

        migrateConfig();

        platform.loadPlatformConfig();

        platform.initStore();

        CooldownManager cooldownManager = new CooldownManager(getDataFolder(), getLogger());
        platform.setCooldownManager(cooldownManager);

        TebexCommandExecutor tebexCommands = new TebexCommandExecutor(platform);
        PluginCommand pluginCommand = platform.getPlugin().getCommand("tebex");
        if (pluginCommand == null) {
            throw new RuntimeException("Tebex command not found.");
        }
        pluginCommand.setExecutor(tebexCommands);
        pluginCommand.setTabCompleter(tebexCommands);

        registerCommands();
        registerEvents(new PlayerJoinListener(platform));
        registerEvents(new InventoryClickListener());

        PlaceholderManager placeholderManager = platform.getPlaceholderManager();
        placeholderManager.register(new BukkitNamePlaceholder(placeholderManager));

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new TebexPlaceholderExpansion(platform).register();
        }

        // Lets another plugin build its own shop interface on the store, e.g. CursorMenus.
        getServer().getServicesManager().register(TebexShop.class, new TebexShopService(platform),
                this, ServicePriority.Normal);

        FoliaUtil.runAsyncTimer(this, () -> {
            CooldownManager cm = platform.getCooldownManager();
            if (cm != null) cm.cleanup();
        }, 20 * 60 * 10, 20 * 60 * 10);

        FoliaUtil.runAsyncTimer(this, platform::refreshListings, 20, 20 * 60 * 5);

        scheduleFreePackageReminder();

        FoliaUtil.runAsyncTimer(this, () -> platform.getSDK().sendPluginEvents(), 20, 60 * 20 * 10);

        FoliaUtil.runAsyncTimer(this, () -> {
            List<ServerEvent> allServerEvents = platform.getJoinEvents();
            List<ServerEvent> runEvents;
            synchronized (allServerEvents) {
                runEvents = Lists.newArrayList(allServerEvents.subList(0, Math.min(allServerEvents.size(), 750)));
            }
            if (runEvents.isEmpty()) return;
            if (!platform.isSetup()) return;

            platform.getSDK().sendJoinEvents(runEvents)
                    .thenAccept(aVoid -> {
                        platform.clearSelectedPluginEvents(runEvents);
                        platform.debug("Successfully sent join events.");
                    })
                    .exceptionally(throwable -> {
                        platform.debug("Failed to send join events: " + throwable.getMessage());
                        return null;
                    });
        }, 20, 20 * 60);
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);

        CooldownManager cm = platform != null ? platform.getCooldownManager() : null;
        if (cm != null) {
            cm.close();
        }
    }

    public <T extends Listener> void registerEvents(T l) {
        getServer().getPluginManager().registerEvents(l, this);
    }

    /**
     * Ticks once a minute and compares the elapsed minutes against the configured
     * interval, so /showfreereminder can change the cadence without rescheduling the
     * task. Runs off the main thread because deciding what is claimable reads the
     * cooldown database.
     */
    private void scheduleFreePackageReminder() {
        FoliaUtil.runAsyncTimer(this, () -> {
            if (!getConfig().getBoolean("free-packages.reminder.enabled", true)) {
                minutesSinceFreeReminder.set(0);
                return;
            }

            int intervalMinutes = Math.max(1, getConfig().getInt("free-packages.reminder.interval-minutes", 10));
            if (minutesSinceFreeReminder.incrementAndGet() < intervalMinutes) return;

            minutesSinceFreeReminder.set(0);
            sendFreePackageReminders();
        }, 20L * 60L, 20L * 60L);
    }

    /**
     * Restarts the countdown so a cadence change takes effect from now rather than
     * partway through the previous interval.
     */
    public void resetFreeReminderCountdown() {
        minutesSinceFreeReminder.set(0);
    }

    /**
     * Messages every online player who has a free package they can still claim.
     */
    public void sendFreePackageReminders() {
        if (!platform.isSetup()) return;

        String template = getConfig().getString("free-packages.reminder.message",
                BasePluginPlatform.DEFAULT_FREE_REMINDER_MESSAGE);
        if (template == null || template.isEmpty()) return;

        FreePackageTracker tracker = platform.getFreePackageTracker();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!tracker.hasClaimable(player.getName())) continue;

            player.sendMessage(MiniMessageUtil.toSection(
                    template.replace("%player%", player.getName())));
        }
    }

    public void migrateConfig() {
        File oldPluginDir = new File("plugins/BuycraftX");
        if (!oldPluginDir.exists()) return;

        File oldConfigFile = new File(oldPluginDir, "config.properties");
        if(!oldConfigFile.exists()) return;

        platform.info("Detected legacy BuycraftX configuration. Attempting to migrate...");

        try {
            Properties properties = new Properties();
            properties.load(Files.newInputStream(oldConfigFile.toPath()));

            String secretKey = properties.getProperty("server-key", null);
            secretKey = !Objects.equals(secretKey, "INVALID") ? secretKey : null;

            if(secretKey != null) {
                YamlDocument configYaml = platform.initPlatformConfig();
                configYaml.set("buy-command.name", properties.getProperty("buy-command-name", null));
                configYaml.set("buy-command.enabled", ! Boolean.parseBoolean(properties.getProperty("disable-buy-command", null)));

                configYaml.set("check-for-updates", properties.getOrDefault("check-for-updates", null));
                configYaml.set("verbose", properties.getOrDefault("verbose", false));

                configYaml.set("server.proxy", properties.getOrDefault("is-bungeecord", false));
                configYaml.set("server.secret-key", secretKey);

                configYaml.save();

                platform.setPlatformConfigYaml(configYaml);
                platform.setConfig(platform.loadServerPlatformConfig(configYaml));
                platform.setSecretKey(secretKey);

                platform.info("Successfully migrated your config from BuycraftX.");
            }

            boolean legacyPluginEnabled = Bukkit.getPluginManager().isPluginEnabled("BuycraftX");
            if(legacyPluginEnabled) {
                try {
                    JavaPlugin plugin = (JavaPlugin) getServer().getPluginManager().getPlugin("BuycraftX");

                    if(plugin != null) {
                        Method getFileMethod = JavaPlugin.class.getDeclaredMethod("getFile");
                        getFileMethod.setAccessible(true);
                        File file = (File) getFileMethod.invoke(plugin);

                        Bukkit.getPluginManager().disablePlugin(plugin);
                        boolean deletedLegacyPluginJar = file.delete();
                        if(!deletedLegacyPluginJar) {
                            platform.info("Failed to fully delete the legacy BuycraftX plugin.");
                            platform.info("Please delete it manually in your /plugins folder to avoid conflicts.");
                        }
                    }
                } catch (InvocationTargetException | NoSuchMethodException | IllegalAccessException e) {
                    platform.warning("Failed to disable legacy BuycraftX plugin: " + e.getMessage(), "Please remove it manually from your /plugins folder.");
                }
            }
        } catch (IOException e) {
            platform.warning("Failed to migrate BuycraftX configuration: " + e.getMessage(), "Please set your secret key with /tebex secret <key> to enable your store.");
        }
    }

    public void registerCommands() {
        try {
            final Field bukkitCommandMap = Bukkit.getServer().getClass().getDeclaredField("commandMap");

            bukkitCommandMap.setAccessible(true);
            CommandMap commandMap = (CommandMap) bukkitCommandMap.get(Bukkit.getServer());

            ServerPlatformConfig config = (ServerPlatformConfig) platform.getPlatformConfig();
            if (config.isBuyCommandEnabled()) {
                commandMap.register(config.getBuyCommandName(), new BuyCommand(config.getBuyCommandName(), platform));
            }

            commandMap.register("tebex", new FreeReminderCommand("showfreereminder", platform));
        } catch (Throwable e) {
            platform.error("Failed to register commands: " + e.getMessage(), e);
        }
    }
}
