package io.tebex.plugin.api;

/** The outcome of {@link TebexShop#purchase} or {@link TebexShop#checkout}. */
public interface ShopPurchase {

    enum Outcome {
        /** The checkout was started; the link arrives in chat shortly. */
        STARTED,
        /** Started, but the player was warned it may not deliver (a free package that looks claimed). */
        STARTED_WITH_WARNING,
        /** Not started; {@link #message()} says why. */
        REFUSED
    }

    Outcome outcome();

    /** True for {@link Outcome#STARTED} and {@link Outcome#STARTED_WITH_WARNING}. */
    boolean started();

    /**
     * Text for the player, as configured in Tebex's {@code messages} section, MiniMessage and
     * {@code &} codes unparsed. Empty when there is nothing to say. Tebex has already sent it to
     * the player's chat; it is provided so an interface can show it too.
     */
    String message();
}
