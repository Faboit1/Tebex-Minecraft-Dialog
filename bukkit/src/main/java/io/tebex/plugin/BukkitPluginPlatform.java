package io.tebex.plugin;

import dev.dejvokep.boostedyaml.YamlDocument;
import io.tebex.plugin.gui.BuyGUI;
import io.tebex.plugin.manager.CooldownManager;
import io.tebex.plugin.manager.FreePackageTracker;
import io.tebex.plugin.manager.PurchaseGuard;
import io.tebex.plugin.manager.SpendTracker;
import io.tebex.plugin.util.FoliaUtil;
import io.tebex.plugin.util.MiniMessageUtil;
import io.tebex.sdk.SDK;
import io.tebex.sdk.platform.BasePluginPlatform;
import io.tebex.sdk.platform.PlatformTelemetry;
import io.tebex.sdk.platform.PlatformType;
import io.tebex.sdk.platform.config.ServerPlatformConfig;
import io.tebex.sdk.util.CommandResult;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.CommandException;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BukkitPluginPlatform extends BasePluginPlatform {
    private BuyGUI buyGUI;
    private final TebexBukkitPlugin plugin;
    private final FreePackageTracker freePackageTracker;
    private final SpendTracker spendTracker;
    private final PurchaseGuard purchaseGuard;
    private CooldownManager cooldownManager;

    public BukkitPluginPlatform(TebexBukkitPlugin plugin) {
        this.plugin = plugin;
        this.buyGUI = new BuyGUI(this);
        this.freePackageTracker = new FreePackageTracker(this);
        this.spendTracker = new SpendTracker(this);
        this.purchaseGuard = new PurchaseGuard(this);
    }

    public PurchaseGuard getPurchaseGuard() {
        return purchaseGuard;
    }

    /**
     * Starts a checkout for a player from any shop interface: authorises it, tells the player
     * the outcome, and when allowed sends the checkout link once Tebex has created it.
     *
     * <p>The one path every shop goes through, so none can start a checkout the others would
     * refuse. Closing the interface is left to the caller, which knows what it has open.</p>
     */
    public PurchaseGuard.Result startCheckout(Player player, int packageId) {
        PurchaseGuard.Result authorisation = purchaseGuard.authorise(packageId, player.getName());

        if (!authorisation.getMessage().isEmpty()) {
            player.sendMessage(formatMessage(authorisation.getMessage()));
        }

        if (!authorisation.isAllowed()) {
            debug("Refused checkout of package " + packageId + " for "
                    + player.getName() + ": " + authorisation.getDecision());
            return authorisation;
        }

        getSDK().createCheckoutUrl(packageId, player.getName())
                .thenAccept(checkout -> sendCheckoutLink(player.getName(), checkout.getUrl()))
                .exceptionally(ex -> {
                    player.sendMessage(ChatColor.RED
                            + "Failed to create checkout URL. Please contact an administrator.");
                    return null;
                });

        return authorisation;
    }

    public SpendTracker getSpendTracker() {
        return spendTracker;
    }

    public CooldownManager getCooldownManager() {
        return cooldownManager;
    }

    public void setCooldownManager(CooldownManager cooldownManager) {
        this.cooldownManager = cooldownManager;
    }

    public FreePackageTracker getFreePackageTracker() {
        return freePackageTracker;
    }

    @Override
    public String formatMessage(String message) {
        return MiniMessageUtil.toSection(message);
    }

    @Override
    public int getFreeSlots(Object playerId) {
        Player player = getPlayer(playerId);
        if (player == null) return -1;

        ItemStack[] inv = player.getInventory().getContents();

        // Only get the first 36 slots
        inv = Arrays.copyOfRange(inv, 0, 36);

        return (int) Arrays.stream(inv)
                .filter(item -> item == null || item.getType() == Material.AIR)
                .count();
    }

    @Override
    public File getRunningDirectory() {
        return plugin.getDataFolder();
    }

    @Override
    public boolean isOnlineMode() {
        return Bukkit.getServer().getOnlineMode() || config.isProxyMode();
    }

    @Override
    public CommandResult dispatchCommand(String command) {
        if (!plugin.isEnabled()) return CommandResult.from(false).withMessage("Store is not enabled.");
        try {
            boolean success = Bukkit.getServer().dispatchCommand(Bukkit.getConsoleSender(), command);
            return CommandResult.from(success);
        } catch (CommandException bukkitCommandException) {
            return CommandResult.from(false).withMessage(bukkitCommandException.getMessage()).withException(bukkitCommandException);
        }
    }

    @Override
    public void executeAsync(Runnable runnable) {
        if (!plugin.isEnabled()) return;
        FoliaUtil.runAsync(plugin, runnable);
    }

    @Override
    public void executeAsyncLater(Runnable runnable, long time, TimeUnit unit) {
        if (!plugin.isEnabled()) return;
        FoliaUtil.runAsyncLater(plugin, runnable, unit.toMillis(time) / 50);
    }

    @Override
    public void executeBlocking(Runnable runnable) {
        if (!plugin.isEnabled()) return;
        FoliaUtil.runSync(plugin, runnable);
    }

    @Override
    public void executeBlockingLater(Runnable runnable, long time, TimeUnit unit) {
        if (!plugin.isEnabled()) return;
        FoliaUtil.runSyncLater(plugin, runnable, unit.toMillis(time) / 50);
    }

    @Override
    public <T> T getPlayer(Object uuidOrUsername) {
        if (uuidOrUsername == null) return null;

        if (uuidOrUsername instanceof UUID) {
            return (T) Bukkit.getServer().getPlayer((UUID) uuidOrUsername);
        }

        if (uuidOrUsername instanceof String) {
            return (T) Bukkit.getServer().getPlayerExact((String) uuidOrUsername);
        }

        return null;
    }

    @Override
    public boolean isPlayerOnline(Object playerId) {
        Player player = getPlayer(playerId);
        return player != null && player.isOnline();
    }

    @Override
    public void log(Level level, String message) {
        plugin.getLogger().log(level, message);
    }

    @Override
    public String getPluginVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public PlatformTelemetry getTelemetry() {
        String serverVersion = plugin.getServer().getVersion();

        Pattern pattern = Pattern.compile("MC: (\\d+\\.\\d+\\.\\d+)");
        Matcher matcher = pattern.matcher(serverVersion);
        if (matcher.find()) {
            serverVersion = matcher.group(1);
        }

        return new PlatformTelemetry(
                getPluginVersion(),
                plugin.getServer().getName(),
                serverVersion,
                System.getProperty("java.version"),
                System.getProperty("os.arch"),
                Bukkit.getServer().getOnlineMode()
        );
    }

    @Override
    public void sendPlayerMessage(String playerName, String message) {
        Player player = getPlayer(playerName);
        if (player == null) return;
        player.sendMessage(message);
    }

    @Override
    public UUID getPlayerUniqueId(String playerName) {
        Player player = getPlayer(playerName);
        return player == null ? null : player.getUniqueId();
    }

    @Override
    public boolean hasPermission(String username, String permission) {
        Player player = getPlayer(username);
        return player != null && player.hasPermission(permission);
    }

    @Override
    public PlatformType getType() {
        return PlatformType.BUKKIT;
    }

    public void setPlatformConfigYaml(YamlDocument configYaml) {
        this.configYaml = configYaml;
    }

    public void setConfig(ServerPlatformConfig serverPlatformConfig) {
        this.config = serverPlatformConfig;
    }

    public void setSecretKey(String key) {
        this.sdk = new SDK(this, key);
    }

    public TebexBukkitPlugin getPlugin() {
        return this.plugin;
    }
}
