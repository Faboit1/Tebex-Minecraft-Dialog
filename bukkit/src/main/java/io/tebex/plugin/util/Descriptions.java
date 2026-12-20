package io.tebex.plugin.util;

import io.tebex.plugin.BukkitPluginPlatform;
import io.tebex.sdk.obj.StoreDescriptions;

/**
 * Where a category or package description comes from, shared by every shop interface so they
 * all show the same text.
 *
 * <p>In order: text set by hand under {@code gui.dialog.tooltips.<section>.<id>}, then the Headless
 * API, then whatever the listing carried. The plugin API has no description field at all, so on
 * most stores the listing text is empty and the Headless API is the only source with anything.</p>
 */
public final class Descriptions {
    /** Config section for category text. */
    public static final String CATEGORIES = "categories";
    /** Config section for package text. */
    public static final String PACKAGES = "packages";

    private Descriptions() {
    }

    /** Text set by hand in config for this ID, unparsed, or an empty string. */
    public static String configured(BukkitPluginPlatform platform, String section, int id) {
        String value = platform.getPlugin().getConfig().getString("gui.dialog.tooltips." + section + "." + id, "");
        return value == null ? "" : value;
    }

    /** The store's own text for this ID, as plain text, from the Headless API or else the listing. */
    public static String fromStore(BukkitPluginPlatform platform, String section, int id, String listing) {
        StoreDescriptions descriptions = platform.getStoreDescriptions();
        String headless = CATEGORIES.equals(section) ? descriptions.forCategory(id) : descriptions.forPackage(id);
        return toPlainText(!headless.isEmpty() ? headless : listing);
    }

    /** The configured text when there is any, otherwise the store's. */
    public static String resolve(BukkitPluginPlatform platform, String section, int id, String listing) {
        String configured = configured(platform, section, id);
        return !configured.isEmpty() ? configured : fromStore(platform, section, id, listing);
    }

    /**
     * Turns a store description into plain text. Headless API descriptions are HTML, so block
     * breaks become newlines before tags are dropped, and entities are decoded.
     */
    public static String toPlainText(String html) {
        if (html == null || html.isEmpty()) return "";

        String text = html
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|div|li|h[1-6])>", "\n")
                .replaceAll("<[^>]*>", "");

        text = text
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");

        // Collapse the runs of blank lines that stripping block tags leaves behind.
        return text.replaceAll("[ \\t]+", " ")
                .replaceAll(" ?\n ?", "\n")
                .replaceAll("\n{2,}", "\n")
                .trim();
    }

    /** Cuts text to {@code limit} characters with an ellipsis; a limit of 0 or less leaves it whole. */
    public static String truncate(String text, int limit) {
        if (text == null) return "";
        if (limit > 0 && text.length() > limit) {
            return text.substring(0, limit).trim() + "...";
        }
        return text;
    }
}
