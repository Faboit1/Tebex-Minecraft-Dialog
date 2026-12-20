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
 * menu can hold on to it while it draws. Purchases go through {@link #purchase}, or
 * {@link #checkout} for a basket of several packages, which apply the same validation as the
 * built-in shops: an interface built on this cannot start a checkout the dialog shop would have
 * refused.</p>
 *
 * <p>All methods are safe to call from the main thread and never block on the network.</p>
 */
public interface TebexShop {

    /**
     * Raised whenever this API changes. A caller compiled against version N can use a running
     * Tebex whose {@link #apiVersion()} is N or higher.
     *
     * <ul>
     *     <li>1: the listing, {@link #purchase}, spend figures and formatting.</li>
     *     <li>2: basket checkout: {@link #basketAvailable()}, {@link #checkout(Player, List)},
     *         {@link #MAX_BASKET_ITEMS} and {@link ShopPackage#allowsMultiple()}.</li>
     * </ul>
     */
    int API_VERSION = 2;

    /** Most items one {@link #checkout} may hold, counting repeats. Since API 2. */
    int MAX_BASKET_ITEMS = 25;

    /**
     * The {@link #API_VERSION} of the running Tebex plugin, for a caller compiled against another.
     * Check it is at least the version whose methods you call.
     */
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

    /**
     * Whether {@link #checkout} can put several packages in one checkout: the store has a
     * {@code headless-token} set, Tebex accepted it at the last listing refresh, and the listing
     * is loaded. When false, buy packages one at a time with {@link #purchase}. Since API 2.
     */
    boolean basketAvailable();

    /**
     * Starts one checkout holding all of these packages, so the player pays once. The checkout
     * link arrives in chat a moment later, as with {@link #purchase}, and an interface should
     * close itself so the player can click it.
     *
     * <p>A package listed more than once is bought in that quantity: {@code [12, 12, 40]} is two
     * of package 12 and one of package 40. Free packages, and packages the store sells one at a
     * time ({@link ShopPackage#allowsMultiple()} is false), may appear only once.</p>
     *
     * <p>The whole basket is validated as {@link #purchase} validates one package, all or nothing:
     * every package must exist in the listing, free packages that look to be on cooldown are
     * handled per {@code free-packages.on-cooldown-action}, and the rate limit counts the whole
     * checkout as one attempt. It is refused when the list is empty, holds more than
     * {@link #MAX_BASKET_ITEMS} items counting repeats, or holds several packages while
     * {@link #basketAvailable()} is false.</p>
     *
     * <p>A list of exactly one package is the same as {@link #purchase}, and works without a
     * {@code headless-token}. The list is copied, so the caller may clear its cart straight away.
     * Since API 2.</p>
     *
     * @param packageIds package IDs in the order they should appear at checkout
     */
    ShopPurchase checkout(Player player, List<Integer> packageIds);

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
