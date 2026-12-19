package io.tebex.plugin.api;

import org.bukkit.entity.Player;

import java.util.List;

/**
 * The store, as a service other plugins can build a shop interface on.
 *
 * <p>Obtain it from Bukkit's services manager rather than by depending on Tebex's internals:</p>
 * <pre>{@code
 * RegisteredServiceProvider<TebexShop> rsp =
 *         Bukkit.getServicesManager().getRegistration(TebexShop.class);
 * TebexShop shop = rsp == null ? null : rsp.getProvider();
 * }</pre>
 *
 * <p>Everything returned is an immutable snapshot of the listing at the time of the call, so a
 * menu can hold on to it while it draws. Purchases go through {@link #purchase}, which applies the
 * same validation as the built-in shops: an interface built on this cannot start a checkout the
 * dialog shop would have refused.</p>
 *
 * <p>All methods are safe to call from the main thread and never block on the network.</p>
 */
public interface TebexShop {

    /** Bumped when this interface changes incompatibly. */
    int API_VERSION = 1;

    /** The {@link #API_VERSION} of the running Tebex plugin, for a caller compiled against another. */
    int apiVersion();

    /** Whether the store listing has been fetched. Before that, {@link #categories()} is empty. */
    boolean isReady();

    /** The webstore's name, or an empty string before it is known. */
    String storeName();

    /** Top-level categories in store order. Never null. */
    List<ShopCategory> categories();

    /** A category or subcategory by ID, or null when the store has none with that ID. */
    ShopCategory findCategory(int categoryId);

    /** A package by ID, or null when the store has not published one with that ID. */
    ShopPackage findPackage(int packageId);

    /**
     * Starts a checkout for this player, exactly as clicking the package in the dialog shop would:
     * the package must exist in the listing, repeated attempts are rate limited, and a free package
     * that looks to be on cooldown is handled per {@code free-packages.on-cooldown-action}.
     *
     * <p>When the checkout starts, the link is sent to the player's chat a moment later, once Tebex
     * has created it. An interface should close itself so the player can click it.</p>
     */
    ShopPurchase purchase(Player player, int packageId);

    /** What the player has spent, from the cached payment history. Never blocks; may read as zero at first. */
    ShopSpend spend(Player player);

    /** A shop price with the store's currency, as the dialog shop shows it, e.g. "€4.5". */
    String formatPrice(double amount);

    /** An amount in the money-spent placeholder format, e.g. "4,5". */
    String formatSpend(double amount);

    /** The store's currency symbol, e.g. "€". */
    String currencySymbol();

    /** Whether the player is on Bedrock through Floodgate, where display-entity menus cannot be shown. */
    boolean isBedrock(Player player);
}
