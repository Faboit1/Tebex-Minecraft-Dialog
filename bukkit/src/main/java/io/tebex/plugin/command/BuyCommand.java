package io.tebex.plugin.command;

import io.tebex.plugin.BukkitPluginPlatform;
import io.tebex.plugin.api.ShopMenuProvider;
import io.tebex.plugin.gui.BuyGUI;
import io.tebex.plugin.gui.DialogGUI;
import io.tebex.plugin.util.ServerVersion;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

public class BuyCommand extends Command {
    private final BukkitPluginPlatform platform;

    public BuyCommand(String command, BukkitPluginPlatform platform) {
        super(command);
        this.platform = platform;
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if(! platform.isSetup()) {
            sender.sendMessage(ChatColor.RED + "Tebex is not setup yet!");
            return true;
        }

        if (sender instanceof Player) {
            Player player = (Player) sender;

            // "buy package <id>" is the purchase path the dialog's buttons run, so it never goes
            // to another shop interface: it has to reach the checkout, wherever it came from.
            boolean opensShop = args.length == 0 || (args.length >= 2 && args[0].equalsIgnoreCase("category"));
            if (opensShop && openWithProvider(player, args)) {
                return true;
            }

            boolean dialogEnabled = platform.getPlugin().getConfig().getBoolean("gui.dialog.enabled", true);
            if (dialogEnabled && ServerVersion.isAtLeast(21, 6)) {
                if (args.length == 0) {
                    new DialogGUI(platform).open(player);
                } else if (args.length >= 2 && args[0].equalsIgnoreCase("category")) {
                    try {
                        int categoryId = Integer.parseInt(args[1]);
                        new DialogGUI(platform).openCategory(player, categoryId);
                    } catch (NumberFormatException e) {
                        player.sendMessage(ChatColor.RED + "Invalid category ID.");
                    }
                } else if (args.length >= 2 && args[0].equalsIgnoreCase("package")) {
                    try {
                        int packageId = Integer.parseInt(args[1]);
                        new DialogGUI(platform).openPackage(player, packageId);
                    } catch (NumberFormatException e) {
                        player.sendMessage(ChatColor.RED + "Invalid package ID.");
                    }
                } else {
                    new DialogGUI(platform).open(player);
                }
            } else {
                new BuyGUI(platform).open(player);
            }
            return true;
        }

        sender.sendMessage(ChatColor.RED + "The buy command cannot be used from the console.");
        return false;
    }

    /**
     * Hands the player to another plugin's shop interface, such as CursorMenus, when one is
     * registered and enabled. Bedrock players are never handed over: display-entity menus and
     * mouse input do not exist for them.
     *
     * @return true when the provider opened its shop; false to fall back to Tebex's own
     */
    private boolean openWithProvider(Player player, String[] args) {
        if (!platform.getPlugin().getConfig().getBoolean("gui.cursor.enabled", true)) return false;

        RegisteredServiceProvider<ShopMenuProvider> registration =
                Bukkit.getServicesManager().getRegistration(ShopMenuProvider.class);
        if (registration == null) return false;
        if (platform.isBedrockPlayer(player.getUniqueId())) return false;

        ShopMenuProvider provider = registration.getProvider();
        try {
            if (args.length == 0) return provider.open(player);
            return provider.openCategory(player, Integer.parseInt(args[1]));
        } catch (NumberFormatException e) {
            return false;
        } catch (Throwable t) {
            // Someone else's interface failing must never take /buy down with it.
            platform.warning("Shop interface " + provider.name() + " failed to open for "
                    + player.getName() + ": " + t, "Falling back to the built-in shop.");
            return false;
        }
    }
}
