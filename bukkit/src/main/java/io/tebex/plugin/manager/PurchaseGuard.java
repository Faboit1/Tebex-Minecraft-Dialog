package io.tebex.plugin.manager;

import io.tebex.plugin.BukkitPluginPlatform;
import io.tebex.plugin.api.TebexShop;
import io.tebex.sdk.obj.Category;
import io.tebex.sdk.obj.CategoryPackage;
import io.tebex.sdk.obj.SubCategory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The single authorisation point for starting a checkout.
 *
 * <p>Every path that can begin a purchase goes through here: the dialog shop, the chest
 * GUI, and the {@code /buy package <id>} command a player can type by hand. Checks that
 * live only in the code that draws a button are not checks at all — the button's command
 * is public, so anything the button can do, a player can do directly and repeatedly.</p>
 *
 * <p>It enforces two things, and warns about a third:</p>
 * <ol>
 *     <li>the package is one the store actually published, so an arbitrary or guessed ID
 *         cannot be turned into a checkout link;</li>
 *     <li>a short per-player interval, so a double click or a held-down macro cannot
 *         start several checkouts at once;</li>
 *     <li>a free package this plugin believes is still on cooldown is allowed through
 *         with a warning, because Tebex's own package limits are what actually decide
 *         it. The plugin's record is a local guess used for display: it is written when
 *         a checkout link is issued, not when one completes, so it can be wrong in both
 *         directions. Refusing on it would block purchases the store would have
 *         honoured. {@code free-packages.on-cooldown-action} can make it a hard block
 *         for a store that does not set its own limits.</li>
 * </ol>
 *
 * <p>A basket (several packages in one checkout) is authorised as a whole: every package is
 * checked, the rate limit counts the checkout once, and free claims are recorded only when
 * the entire basket is allowed.</p>
 */
public class PurchaseGuard {
    public enum Decision {
        /** Checkout may proceed. The claim, if any, has been recorded. */
        ALLOWED,
        /** Checkout may proceed, but this plugin thinks the free cooldown has not elapsed. */
        ALLOWED_ON_COOLDOWN,
        /** No such package in the published listing. */
        UNKNOWN_PACKAGE,
        /** A free package still on cooldown, with on-cooldown-action set to block. */
        ON_COOLDOWN,
        /** Another purchase attempt from this player arrived moments ago. */
        TOO_FAST,
        /** The listing has not been fetched yet, so nothing can be validated. */
        LISTING_UNAVAILABLE,
        /** A basket checkout with no packages in it. */
        EMPTY_BASKET,
        /** A basket checkout with more than {@link #MAX_BASKET_ITEMS} items. */
        BASKET_TOO_LARGE,
        /** A basket holding more than one of a free package, or of one the store sells singly. */
        QUANTITY_UNAVAILABLE,
        /** Several packages in one checkout, on a store without a working headless-token. */
        BASKET_UNAVAILABLE
    }

    /** Most items one basket checkout may hold, counting repeats. Each distinct package is one request to Tebex. */
    public static final int MAX_BASKET_ITEMS = TebexShop.MAX_BASKET_ITEMS;

    /** A decision plus the text to show the player, which either may carry. */
    public static final class Result {
        private final Decision decision;
        private final String message;

        Result(Decision decision, String message) {
            this.decision = decision;
            this.message = message == null ? "" : message;
        }

        public Decision getDecision() {
            return decision;
        }

        public boolean isAllowed() {
            return decision == Decision.ALLOWED || decision == Decision.ALLOWED_ON_COOLDOWN;
        }

        /** Text to send the player, empty when there is nothing to say. */
        public String getMessage() {
            return message;
        }
    }

    private final BukkitPluginPlatform platform;
    private final Map<String, Long> lastAttempt = new ConcurrentHashMap<>();

    public PurchaseGuard(BukkitPluginPlatform platform) {
        this.platform = platform;
    }

    /**
     * Decides whether this player may start a checkout for this package, and records the
     * free-package claim when they may.
     *
     * <p>Deliberately not split into a separate "check" and "record" pair: a caller that
     * checked and then acted a tick later would reopen the race this exists to close.</p>
     */
    public synchronized Result authorise(int packageId, String playerName) {
        return authorise(Collections.singletonMap(packageId, 1), playerName);
    }

    /**
     * Decides whether this player may start one checkout holding all of these packages, and
     * records the free-package claims when they may. A package listed more than once is bought
     * in that quantity; see {@link #quantities}.
     *
     * <p>All or nothing: if any package is refused, nothing is recorded. The rate limit counts
     * the whole basket as one attempt.</p>
     */
    public synchronized Result authoriseBasket(List<Integer> packageIds, String playerName) {
        if (packageIds == null || packageIds.isEmpty()) return refuse(Decision.EMPTY_BASKET);
        if (packageIds.size() > MAX_BASKET_ITEMS) return refuse(Decision.BASKET_TOO_LARGE);
        if (packageIds.contains(null)) return refuse(Decision.UNKNOWN_PACKAGE);
        return authorise(quantities(packageIds), playerName);
    }

    /**
     * Package ID to quantity, in the order each package first appears. A package listed twice
     * is one line with quantity 2, which is how Tebex holds it in a basket too.
     */
    public static Map<Integer, Integer> quantities(List<Integer> packageIds) {
        Map<Integer, Integer> quantities = new LinkedHashMap<>();
        for (Integer packageId : packageIds) {
            if (packageId == null) continue;
            Integer current = quantities.get(packageId);
            quantities.put(packageId, current == null ? 1 : current + 1);
        }
        return quantities;
    }

    private Result authorise(Map<Integer, Integer> quantities, String playerName) {
        if (playerName == null || playerName.isEmpty()) return refuse(Decision.UNKNOWN_PACKAGE);

        List<Category> categories = platform.getStoreCategories();
        if (categories == null || categories.isEmpty()) return refuse(Decision.LISTING_UNAVAILABLE);

        List<CategoryPackage> packages = new ArrayList<>(quantities.size());
        for (Map.Entry<Integer, Integer> entry : quantities.entrySet()) {
            CategoryPackage pkg = findPackage(categories, entry.getKey());
            if (pkg == null) return refuse(Decision.UNKNOWN_PACKAGE);

            // Tebex refuses these at checkout ("The product isn't purchasable"), after the player
            // has been told it started, so they are refused here instead. A free package is one
            // claim per cooldown, so two in one checkout would sidestep on-cooldown-action.
            if (entry.getValue() > 1 && (pkg.isFree() || platform.getStoreDescriptions().isSingleQuantity(pkg.getId()))) {
                String name = pkg.getName() == null ? String.valueOf(pkg.getId()) : pkg.getName();
                return new Result(Decision.QUANTITY_UNAVAILABLE,
                        messageFor(Decision.QUANTITY_UNAVAILABLE).replace("%package%", name));
            }
            packages.add(pkg);
        }

        String key = playerName.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        long interval = purchaseIntervalMillis();
        Long previous = lastAttempt.get(key);
        if (previous != null && now - previous < interval) {
            return refuse(Decision.TOO_FAST);
        }

        FreePackageTracker tracker = platform.getFreePackageTracker();
        boolean onCooldown = false;
        for (CategoryPackage pkg : packages) {
            if (pkg.isFree() && !tracker.isClaimable(pkg, playerName)) {
                onCooldown = true;
                break;
            }
        }

        // Rate-limit regardless of the outcome, so a macro cannot hammer the database.
        lastAttempt.put(key, now);

        if (onCooldown && "block".equals(onCooldownAction())) {
            return refuse(Decision.ON_COOLDOWN);
        }

        // Recorded when the link is issued, which is the only moment the plugin is told
        // about. That makes it a guess rather than a fact, which is why it warns rather
        // than refuses: the store's own package limits are what decide the claim.
        for (CategoryPackage pkg : packages) {
            tracker.recordClaim(pkg, playerName);
        }

        if (onCooldown && !"ignore".equals(onCooldownAction())) {
            return new Result(Decision.ALLOWED_ON_COOLDOWN, messageFor(Decision.ALLOWED_ON_COOLDOWN));
        }

        return new Result(Decision.ALLOWED, "");
    }

    private Result refuse(Decision decision) {
        return new Result(decision, messageFor(decision));
    }

    /**
     * A refusal for a reason decided outside this class, such as {@link Decision#BASKET_UNAVAILABLE},
     * with its configured message. Records nothing.
     */
    public Result refusal(Decision decision) {
        return refuse(decision);
    }

    /** The package as published in the listing, or {@code null} if the store has no such ID. */
    public CategoryPackage findPackage(int packageId) {
        List<Category> categories = platform.getStoreCategories();
        return categories == null ? null : findPackage(categories, packageId);
    }

    private CategoryPackage findPackage(List<Category> categories, int packageId) {
        for (Category category : categories) {
            CategoryPackage found = findIn(category.getPackages(), packageId);
            if (found != null) return found;

            if (category.getSubCategories() != null) {
                for (SubCategory subCategory : category.getSubCategories()) {
                    found = findIn(subCategory.getPackages(), packageId);
                    if (found != null) return found;
                }
            }
        }
        return null;
    }

    private CategoryPackage findIn(List<CategoryPackage> packages, int packageId) {
        if (packages == null) return null;
        for (CategoryPackage pkg : packages) {
            if (pkg.getId() == packageId) return pkg;
        }
        return null;
    }

    /** Message to show the player for a refusal, or empty to stay silent. */
    public String messageFor(Decision decision) {
        switch (decision) {
            case ALLOWED_ON_COOLDOWN:
                return cfg("messages.package-maybe-on-cooldown",
                        "<yellow>You may have claimed this recently. If the store still has it "
                                + "on cooldown for you, the checkout will not deliver.");
            case ON_COOLDOWN:
                return cfg("messages.package-on-cooldown",
                        "<red>You have already claimed this. Check back later.");
            case UNKNOWN_PACKAGE:
                return cfg("messages.package-unknown",
                        "<red>That package is not available.");
            case LISTING_UNAVAILABLE:
                return cfg("messages.listing-unavailable",
                        "<red>The store is still loading. Please try again in a moment.");
            case TOO_FAST:
                return cfg("messages.purchase-too-fast",
                        "<red>Slow down a moment, then try again.");
            case EMPTY_BASKET:
                return cfg("messages.basket-empty",
                        "<red>Your basket is empty.");
            case BASKET_TOO_LARGE:
                return cfg("messages.basket-too-large",
                        "<red>Your basket has too many items. Remove some and try again.");
            case QUANTITY_UNAVAILABLE:
                return cfg("messages.basket-quantity-unavailable",
                        "<red>%package% can only be bought once per checkout.");
            case BASKET_UNAVAILABLE:
                return cfg("messages.basket-unavailable",
                        "<red>This store cannot check out several packages at once. Buy them one at a time.");
            default:
                return "";
        }
    }

    /** Forgets a player's rate-limit entry, so a reconnect is not held back by it. */
    public void clear(String playerName) {
        if (playerName == null) return;
        lastAttempt.remove(playerName.toLowerCase(Locale.ROOT));
    }

    /** One of {@code warn} (default), {@code block} or {@code ignore}. */
    private String onCooldownAction() {
        String value = platform.getPlugin().getConfig()
                .getString("free-packages.on-cooldown-action", "warn");
        return value == null ? "warn" : value.trim().toLowerCase(Locale.ROOT);
    }

    private long purchaseIntervalMillis() {
        return Math.max(0, platform.getPlugin().getConfig()
                .getInt("free-packages.purchase-interval-ms", 500));
    }

    private String cfg(String path, String fallback) {
        String value = platform.getPlugin().getConfig().getString(path, fallback);
        return value == null ? "" : value;
    }
}
