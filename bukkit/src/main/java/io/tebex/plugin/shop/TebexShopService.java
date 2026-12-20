package io.tebex.plugin.shop;

import io.tebex.plugin.BukkitPluginPlatform;
import io.tebex.plugin.api.ShopCategory;
import io.tebex.plugin.api.ShopPackage;
import io.tebex.plugin.api.ShopPurchase;
import io.tebex.plugin.api.ShopSpend;
import io.tebex.plugin.api.TebexShop;
import io.tebex.plugin.manager.PurchaseGuard;
import io.tebex.plugin.manager.SpendTracker;
import io.tebex.plugin.util.Descriptions;
import io.tebex.plugin.util.MaterialUtil;
import io.tebex.plugin.util.MoneyUtil;
import io.tebex.sdk.obj.Category;
import io.tebex.sdk.obj.CategoryPackage;
import io.tebex.sdk.obj.ICategory;
import io.tebex.sdk.obj.StoreDescriptions;
import io.tebex.sdk.obj.SubCategory;
import io.tebex.sdk.request.response.ServerInformation;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tebex's {@link TebexShop} service: the listing as immutable snapshots, plus purchasing through
 * the same {@link BukkitPluginPlatform#startCheckout} path the built-in shops use.
 *
 * <p>Snapshots are rebuilt only when the listing or the Headless descriptions are replaced, which
 * happens on each refresh, so a menu that asks on every click costs a map lookup, not a rebuild.</p>
 */
public final class TebexShopService implements TebexShop {
    private final BukkitPluginPlatform platform;
    private volatile Snapshot snapshot;

    public TebexShopService(BukkitPluginPlatform platform) {
        this.platform = platform;
    }

    @Override
    public int apiVersion() {
        return API_VERSION;
    }

    @Override
    public boolean isReady() {
        List<Category> categories = platform.getStoreCategories();
        return platform.isSetup() && categories != null && !categories.isEmpty();
    }

    @Override
    public String storeName() {
        ServerInformation info = platform.getStoreInformation();
        if (info == null || info.getStore() == null || info.getStore().getName() == null) return "";
        return info.getStore().getName();
    }

    @Override
    public List<ShopCategory> categories() {
        return current().categories;
    }

    @Override
    public ShopCategory findCategory(int categoryId) {
        return current().categoriesById.get(categoryId);
    }

    @Override
    public ShopPackage findPackage(int packageId) {
        return current().packagesById.get(packageId);
    }

    @Override
    public ShopPurchase purchase(Player player, int packageId) {
        return toPurchase(platform.startCheckout(player, packageId));
    }

    @Override
    public boolean basketAvailable() {
        return platform.isBasketCheckoutAvailable();
    }

    @Override
    public ShopPurchase checkout(Player player, List<Integer> packageIds) {
        return toPurchase(platform.startBasketCheckout(player, packageIds));
    }

    private static ShopPurchase toPurchase(PurchaseGuard.Result result) {
        ShopPurchase.Outcome outcome;
        switch (result.getDecision()) {
            case ALLOWED:
                outcome = ShopPurchase.Outcome.STARTED;
                break;
            case ALLOWED_ON_COOLDOWN:
                outcome = ShopPurchase.Outcome.STARTED_WITH_WARNING;
                break;
            default:
                outcome = ShopPurchase.Outcome.REFUSED;
                break;
        }
        return new Purchase(outcome, result.getMessage());
    }

    @Override
    public ShopSpend spend(Player player) {
        SpendTracker tracker = platform.getSpendTracker();
        SpendTracker.Spend spend = tracker == null
                ? SpendTracker.Spend.ZERO
                : tracker.get(player.getName(), player.getUniqueId());
        return new Spend(spend.getTotal(), spend.getThisMonth(), spend.getThisWeek(), spend.getToday());
    }

    @Override
    public String formatPrice(double amount) {
        // The same format the dialog shop uses for its price labels.
        String format = platform.getPlugin().getConfig().getString("gui.dialog.price-format", "%currency%%price%");
        if (format == null) format = "%currency%%price%";
        return format
                .replace("%currency%", currencySymbol())
                .replace("%price%", new DecimalFormat("#.##").format(amount));
    }

    @Override
    public String formatSpend(double amount) {
        return MoneyUtil.format(platform.getPlugin().getConfig(), amount);
    }

    @Override
    public String currencySymbol() {
        ServerInformation info = platform.getStoreInformation();
        if (info == null || info.getStore() == null || info.getStore().getCurrency() == null) return "";
        String symbol = info.getStore().getCurrency().getSymbol();
        return symbol == null ? "" : symbol;
    }

    @Override
    public boolean isBedrock(Player player) {
        return platform.isBedrockPlayer(player.getUniqueId());
    }

    // ------------------------------------------------------------------ snapshots

    private Snapshot current() {
        List<Category> source = platform.getStoreCategories();
        StoreDescriptions descriptions = platform.getStoreDescriptions();
        Snapshot cached = snapshot;
        if (cached != null && cached.source == source && cached.descriptions == descriptions) {
            return cached;
        }
        Snapshot built = build(source, descriptions);
        snapshot = built;
        return built;
    }

    private Snapshot build(List<Category> source, StoreDescriptions descriptions) {
        Map<Integer, ShopCategory> categoriesById = new HashMap<>();
        Map<Integer, ShopPackage> packagesById = new HashMap<>();
        List<ShopCategory> top = new ArrayList<>();

        if (source != null) {
            List<Category> sorted = new ArrayList<>(source);
            sorted.sort(Comparator.comparingInt(Category::getOrder));
            for (Category category : sorted) {
                List<ShopCategory> subcategories = new ArrayList<>();
                if (category.getSubCategories() != null) {
                    List<SubCategory> subs = new ArrayList<>(category.getSubCategories());
                    subs.sort(Comparator.comparingInt(SubCategory::getOrder));
                    for (SubCategory sub : subs) {
                        CategoryView view = category(sub, category.getId(), Collections.<ShopCategory>emptyList(), packagesById, descriptions);
                        categoriesById.put(view.id, view);
                        subcategories.add(view);
                    }
                }
                CategoryView view = category(category, -1, subcategories, packagesById, descriptions);
                categoriesById.put(view.id, view);
                top.add(view);
            }
        }

        return new Snapshot(source, descriptions, Collections.unmodifiableList(top),
                Collections.unmodifiableMap(categoriesById), Collections.unmodifiableMap(packagesById));
    }

    private CategoryView category(ICategory category, int parentId, List<ShopCategory> subcategories,
                                  Map<Integer, ShopPackage> packagesById, StoreDescriptions descriptions) {
        List<ShopPackage> packages = new ArrayList<>();
        if (category.getPackages() != null) {
            List<CategoryPackage> sorted = new ArrayList<>(category.getPackages());
            sorted.sort(Comparator.comparingInt(CategoryPackage::getOrder));
            for (CategoryPackage pkg : sorted) {
                PackageView view = new PackageView(platform, pkg, category.getId(),
                        Descriptions.resolve(platform, Descriptions.PACKAGES, pkg.getId(), pkg.getDescription()),
                        material(pkg.getItemId()), !descriptions.isSingleQuantity(pkg.getId()));
                packages.add(view);
                packagesById.put(view.id(), view);
            }
        }

        return new CategoryView(category.getId(), category.getName(),
                Descriptions.resolve(platform, Descriptions.CATEGORIES, category.getId(), category.getDescription()),
                material(category.getGuiItem()), category.getOrder(), parentId,
                Collections.unmodifiableList(packages), Collections.unmodifiableList(new ArrayList<>(subcategories)));
    }

    private static Material material(String guiItem) {
        return MaterialUtil.fromString(guiItem).orElse(null);
    }

    private static final class Snapshot {
        final List<Category> source;
        final StoreDescriptions descriptions;
        final List<ShopCategory> categories;
        final Map<Integer, ShopCategory> categoriesById;
        final Map<Integer, ShopPackage> packagesById;

        Snapshot(List<Category> source, StoreDescriptions descriptions, List<ShopCategory> categories,
                 Map<Integer, ShopCategory> categoriesById, Map<Integer, ShopPackage> packagesById) {
            this.source = source;
            this.descriptions = descriptions;
            this.categories = categories;
            this.categoriesById = categoriesById;
            this.packagesById = packagesById;
        }
    }

    private static final class CategoryView implements ShopCategory {
        final int id;
        private final String name;
        private final String description;
        private final Material icon;
        private final int order;
        private final int parentId;
        private final List<ShopPackage> packages;
        private final List<ShopCategory> subcategories;

        CategoryView(int id, String name, String description, Material icon, int order, int parentId,
                     List<ShopPackage> packages, List<ShopCategory> subcategories) {
            this.id = id;
            this.name = name == null ? "" : name;
            this.description = description;
            this.icon = icon;
            this.order = order;
            this.parentId = parentId;
            this.packages = packages;
            this.subcategories = subcategories;
        }

        @Override public int id() { return id; }
        @Override public String name() { return name; }
        @Override public String description() { return description; }
        @Override public Material icon() { return icon; }
        @Override public int order() { return order; }
        @Override public List<ShopPackage> packages() { return packages; }
        @Override public List<ShopCategory> subcategories() { return subcategories; }
        @Override public int parentId() { return parentId; }
    }

    private static final class PackageView implements ShopPackage {
        private final BukkitPluginPlatform platform;
        /** Kept for claimability, which reads live cooldown state rather than a snapshot of it. */
        private final CategoryPackage source;
        private final int categoryId;
        private final String description;
        private final Material icon;
        /** False when the store sells it one at a time; free packages are excluded separately. */
        private final boolean quantityEnabled;

        PackageView(BukkitPluginPlatform platform, CategoryPackage source, int categoryId, String description,
                    Material icon, boolean quantityEnabled) {
            this.platform = platform;
            this.source = source;
            this.categoryId = categoryId;
            this.description = description;
            this.icon = icon;
            this.quantityEnabled = quantityEnabled;
        }

        @Override public int id() { return source.getId(); }
        @Override public String name() { return source.getName() == null ? "" : source.getName(); }
        @Override public String description() { return description; }
        @Override public Material icon() { return icon; }
        @Override public int order() { return source.getOrder(); }
        @Override public int categoryId() { return categoryId; }
        @Override public double price() { return source.getPrice(); }
        @Override public double effectivePrice() { return source.getEffectivePrice(); }
        @Override public boolean onSale() { return source.hasSale(); }
        @Override public boolean isFree() { return source.isFree(); }
        @Override public boolean allowsMultiple() { return quantityEnabled && !source.isFree(); }

        @Override
        public int discountPercent() {
            if (!source.hasSale() || source.getPrice() <= 0) return 0;
            double off = source.getSale().getDiscount() / source.getPrice() * 100.0;
            return (int) Math.max(0, Math.min(100, Math.round(off)));
        }

        @Override
        public boolean isClaimable(Player player) {
            return platform.getFreePackageTracker().isClaimable(source, player.getName());
        }
    }

    private static final class Purchase implements ShopPurchase {
        private final Outcome outcome;
        private final String message;

        Purchase(Outcome outcome, String message) {
            this.outcome = outcome;
            this.message = message == null ? "" : message;
        }

        @Override public Outcome outcome() { return outcome; }
        @Override public boolean started() { return outcome != Outcome.REFUSED; }
        @Override public String message() { return message; }
    }

    private static final class Spend implements ShopSpend {
        private final double total;
        private final double month;
        private final double week;
        private final double today;

        Spend(double total, double month, double week, double today) {
            this.total = total;
            this.month = month;
            this.week = week;
            this.today = today;
        }

        @Override public double total() { return total; }
        @Override public double thisMonth() { return month; }
        @Override public double thisWeek() { return week; }
        @Override public double today() { return today; }
    }
}
