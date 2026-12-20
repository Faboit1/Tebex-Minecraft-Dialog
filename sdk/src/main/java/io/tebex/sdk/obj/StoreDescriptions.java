package io.tebex.sdk.obj;

import java.util.Collections;
import java.util.Map;
import java.util.Set;

/**
 * Category and package descriptions fetched from the Tebex Headless API, keyed by ID.
 *
 * <p>The plugin API's {@code /packages} endpoint is deprecated and its response carries
 * no description at all, so the Headless API is the only supported source for the text
 * shown in dialog tooltips.</p>
 *
 * <p>It also records which packages the store sells one at a time ("disable quantity" in
 * the Tebex panel), which the plugin API does not report either, and whether the Headless
 * API answered at all, which is what tells basket checkout that the token works.</p>
 */
public class StoreDescriptions {
    private static final StoreDescriptions EMPTY =
            new StoreDescriptions(Collections.<Integer, String>emptyMap(), Collections.<Integer, String>emptyMap(),
                    Collections.<Integer>emptySet(), false);

    private final Map<Integer, String> categories;
    private final Map<Integer, String> packages;
    private final Set<Integer> singleQuantityPackages;
    private final boolean loaded;

    public StoreDescriptions(Map<Integer, String> categories, Map<Integer, String> packages) {
        this(categories, packages, Collections.<Integer>emptySet(), true);
    }

    /**
     * @param singleQuantityPackages IDs of packages a checkout may hold only one of
     * @param loaded                 whether this came from a successful Headless API response
     */
    public StoreDescriptions(Map<Integer, String> categories, Map<Integer, String> packages,
                             Set<Integer> singleQuantityPackages, boolean loaded) {
        this.categories = categories;
        this.packages = packages;
        this.singleQuantityPackages = singleQuantityPackages;
        this.loaded = loaded;
    }

    /** No descriptions, as used when no headless-token is set or the Headless API failed. */
    public static StoreDescriptions empty() {
        return EMPTY;
    }

    public Map<Integer, String> getCategories() {
        return categories;
    }

    public Map<Integer, String> getPackages() {
        return packages;
    }

    public String forCategory(int id) {
        String value = categories.get(id);
        return value == null ? "" : value;
    }

    public String forPackage(int id) {
        String value = packages.get(id);
        return value == null ? "" : value;
    }

    /** Whether the store sells this package one at a time, so a checkout may not hold two of it. */
    public boolean isSingleQuantity(int packageId) {
        return singleQuantityPackages.contains(packageId);
    }

    /**
     * Whether the Headless API answered with the store's listing. False when no token is set,
     * the token was rejected, or the request failed; the next listing refresh tries again.
     */
    public boolean isLoaded() {
        return loaded;
    }

    public boolean isEmpty() {
        return categories.isEmpty() && packages.isEmpty();
    }

    public int size() {
        return categories.size() + packages.size();
    }
}
