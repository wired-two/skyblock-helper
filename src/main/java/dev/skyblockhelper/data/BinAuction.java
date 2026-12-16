package dev.skyblockhelper.data;

/** Eine Buy-It-Now-Auktion, nach Item-Schluessel gruppierbar. */
public record BinAuction(String uuid, String key, String displayName, double price, int count) {
    public double pricePerItem() {
        return price / Math.max(1, count);
    }
}
