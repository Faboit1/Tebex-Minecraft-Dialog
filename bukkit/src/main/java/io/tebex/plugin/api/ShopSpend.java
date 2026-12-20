package io.tebex.plugin.api;

/** What a player has spent on the store, from Tebex's payment history. Refunds and chargebacks excluded. */
public interface ShopSpend {

    double total();

    double thisMonth();

    double thisWeek();

    double today();
}
