package dev.skyblockhelper.data;

/**
 * Ein Bazaar-Produkt aus /v2/skyblock/bazaar (quick_status).
 *
 * @param instaBuy   Preis, um sofort zu kaufen (= niedrigstes Sell Offer)
 * @param instaSell  Preis, um sofort zu verkaufen (= höchste Buy Order)
 * @param buyVolumeWeek  wöchentlich per Insta-Buy gekaufte Menge (füllt Sell Offers)
 * @param sellVolumeWeek wöchentlich per Insta-Sell verkaufte Menge (füllt Buy Orders)
 * @param buyOrders  Anzahl offener Buy Orders
 * @param sellOrders Anzahl offener Sell Offers
 */
public record BazaarProduct(String id, double instaBuy, double instaSell,
                            long buyVolumeWeek, long sellVolumeWeek, int buyOrders, int sellOrders) {

    /** Für Tests und Fälle ohne Order-Anzahl. */
    public BazaarProduct(String id, double instaBuy, double instaSell, long buyVolumeWeek, long sellVolumeWeek) {
        this(id, instaBuy, instaSell, buyVolumeWeek, sellVolumeWeek, Integer.MAX_VALUE, Integer.MAX_VALUE);
    }

    /** Kosten pro Stück beim Einkauf. Mit Orders: Buy Order knapp über dem höchsten Gebot. */
    public double buyCost(boolean useOrders) {
        if (useOrders && instaSell > 0) return instaSell + 0.1;
        return instaBuy;
    }

    /** Erlös pro Stück beim Verkauf (vor Steuer). Mit Orders: Sell Offer knapp unter dem niedrigsten Angebot. */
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
