package io.tebex.plugin.api;

import org.bukkit.Material;

import java.util.List;

/** A store category or subcategory. An immutable snapshot; see {@link TebexShop}. */
public interface ShopCategory {

    int id();

    String name();

    /** Plain text with HTML removed, after config overrides and the Headless API. May be empty. */
    String description();

    /** The category's GUI item as a material, or null when the store gave none Bukkit recognises. */
    Material icon();

    /** Position in the store, lowest first. */
    int order();

    /** Packages directly in this category, in store order. Never null. */
    List<ShopPackage> packages();

    /** Subcategories in store order; always empty for a subcategory. Never null. */
    List<ShopCategory> subcategories();

    /** The parent category's ID, or -1 for a top-level category. */
    int parentId();
}
