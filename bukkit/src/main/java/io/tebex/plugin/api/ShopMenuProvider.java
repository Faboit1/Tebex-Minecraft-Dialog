package io.tebex.plugin.api;

import org.bukkit.entity.Player;

/**
 * A shop interface that can stand in for Tebex's own when a player runs {@code /buy}.
 *
 * <p>Register one with Bukkit's services manager. When {@code gui.cursor.enabled} is on, the buy
 * command offers the player to the highest-priority provider first and falls back to the dialog or
 * chest shop when there is none, the player is on Bedrock, or the provider declines.</p>
 */
public interface ShopMenuProvider {

    /** A short name for logs, e.g. "CursorMenus". */
    String name();

    /**
     * Opens the shop's front page.
     *
     * @return false to decline, so Tebex shows its own shop instead
     */
    boolean open(Player player);

    /**
     * Opens straight to a category.
     *
     * @return false to decline, so Tebex shows its own shop instead
     */
    boolean openCategory(Player player, int categoryId);
}
