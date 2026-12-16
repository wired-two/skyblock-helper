package dev.skyblockhelper.data;

/**
 * Ein Bazaar-Produkt aus /v2/skyblock/bazaar (quick_status).
 *
 * @param instaBuy   Preis, um sofort zu kaufen (= niedrigstes Sell Offer)
 * @param instaSell  Preis, um sofort zu verkaufen (= hoechste Buy Order)
 * @param buyVolumeWeek  woechentlich per Insta-Buy gekaufte Menge (fuellt Sell Offers)
 * @param sellVolumeWeek woechentlich per Insta-Sell verkaufte Menge (fuellt Buy Orders)
 */
public record BazaarProduct(String id, double instaBuy, double instaSell,
                            long buyVolumeWeek, long sellVolumeWeek) {

    /** Kosten pro Stueck beim Einkauf. Mit Orders: Buy Order knapp ueber dem hoechsten Gebot. */
    public double buyCost(boolean useOrders) {
        if (useOrders && instaSell > 0) return instaSell + 0.1;
        return instaBuy;
    }

    /** Erloes pro Stueck beim Verkauf (vor Steuer). Mit Orders: Sell Offer knapp unter dem niedrigsten Angebot. */
    public double sellValue(boolean useOrders) {
        if (useOrders && instaBuy > 0) return instaBuy - 0.1;
        return instaSell;
    }

    public long minWeeklyVolume() {
        return Math.min(buyVolumeWeek, sellVolumeWeek);
    }

    public boolean tradeable() {
        return instaBuy > 0 && instaSell > 0;
    }
}
