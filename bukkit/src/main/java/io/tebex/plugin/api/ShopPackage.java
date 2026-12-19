package io.tebex.plugin.api;

import org.bukkit.Material;
import org.bukkit.entity.Player;

/** A store package. An immutable snapshot; see {@link TebexShop}. */
public interface ShopPackage {

    int id();

    String name();

    /** Plain text with HTML removed, after config overrides and the Headless API. May be empty. */
    String description();

    /** The package's GUI item as a material, or null when the store gave none Bukkit recognises. */
    Material icon();

    /** Position within its category, lowest first. */
    int order();

    /** The ID of the category or subcategory it is listed in. */
    int categoryId();

    /** The list price, before any sale. */
    double price();

    /** What the player actually pays: the sale price when a sale is on, otherwise {@link #price()}. */
    double effectivePrice();

    boolean onSale();

    /** The sale's percentage off the list price, 0 when there is no sale. */
    int discountPercent();

    /** Whether it costs nothing after any sale. */
    boolean isFree();

    /**
     * Whether this player can claim it free right now: it is free, and not on a cooldown this plugin
     * knows about. The store's own package limits remain the final word at checkout.
     */
    boolean isClaimable(Player player);
}
