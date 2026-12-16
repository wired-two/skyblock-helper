package dev.skyblockhelper;

import dev.skyblockhelper.calc.Calculators;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.BazaarProduct;
import dev.skyblockhelper.data.BinAuction;
import dev.skyblockhelper.data.FusionRecipes;
import dev.skyblockhelper.data.HypixelApi;
import dev.skyblockhelper.data.ItemInfo;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalculatorsTest {

    private static ModConfig cfg() {
        ModConfig c = new ModConfig();
        c.minProfit = 0;
        c.minWeeklyVolume = 0;
        c.useOrders = false;
        return c;
    }

    @Test
    void fusionProfitUsesInstaPricesAndTax() {
        Map<String, BazaarProduct> bz = Map.of(
                "SHARD_A", new BazaarProduct("SHARD_A", 100, 90, 1000, 1000),
                "SHARD_B", new BazaarProduct("SHARD_B", 200, 180, 1000, 1000),
                "SHARD_C", new BazaarProduct("SHARD_C", 2000, 1600, 1000, 1000));
        FusionRecipes.Recipe r = new FusionRecipes.Recipe();
        r.name = "Test";
        r.inputs.add(new FusionRecipes.Part("SHARD_A", 2));
        r.inputs.add(new FusionRecipes.Part("b", 1));            // Name statt ID
        r.outputs.add(new FusionRecipes.Part("C Shard", 1));      // "C Shard" -> SHARD_C
        List<FlipEntry> res = Calculators.fusions(List.of(r), bz, Map.of(), cfg());
        assertEquals(1, res.size());
        // Kosten 2*100 + 200 = 400, Wert 1600 * (1 - 1.25 %) = 1580
        assertEquals(1580 - 400, res.get(0).profit(), 1e-6);
    }

    @Test
    void missingPriceIsFlagged() {
        FusionRecipes.Recipe r = new FusionRecipes.Recipe();
        r.inputs.add(new FusionRecipes.Part("SHARD_X", 1));
        r.outputs.add(new FusionRecipes.Part("SHARD_Y", 1));
        List<FlipEntry> res = Calculators.fusions(List.of(r), Map.of(), Map.of(), cfg());
        assertTrue(Double.isNaN(res.get(0).profit()));
    }

    @Test
    void bazaarFlipNeedsPositiveSpreadAfterTax() {
        Map<String, BazaarProduct> bz = Map.of(
                "GOOD", new BazaarProduct("GOOD", 1000, 800, 168_000, 168_000),
                "BAD", new BazaarProduct("BAD", 1000, 995, 168_000, 168_000));
        List<FlipEntry> res = Calculators.bazaarFlips(bz, Map.of(), cfg());
        assertEquals(1, res.size());
        assertEquals("Good", res.get(0).title());
    }

    @Test
    void bazaarFlipFiltersPriceTrapsAndThinOrderBooks() {
        Map<String, BazaarProduct> bz = Map.of(
                "TRAP", new BazaarProduct("TRAP", 4000, 1000, 168_000, 168_000, 50, 50),   // ~295 % Marge
                "THIN", new BazaarProduct("THIN", 1000, 800, 168_000, 168_000, 2, 50),     // nur 2 Buy Orders
                "OK", new BazaarProduct("OK", 1000, 800, 168_000, 168_000, 50, 50));
        ModConfig c = cfg();
        c.maxMarginPercent = 100;
        c.minOrders = 5;
        List<FlipEntry> res = Calculators.bazaarFlips(bz, Map.of(), c);
        assertEquals(1, res.size());
        assertEquals("Ok", res.get(0).title());
    }

    @Test
    void npcFlip() {
        Map<String, BazaarProduct> bz = Map.of("X", new BazaarProduct("X", 5, 4, 168_000, 168_000));
        Map<String, ItemInfo> items = Map.of("X", new ItemInfo("X", "Thing", 8));
        List<FlipEntry> res = Calculators.npcFlips(bz, items, cfg());
        assertEquals(1, res.size());
        assertEquals(3 * 1000, res.get(0).profit(), 1e-6); // 1000/h Volumen * 3 Coins
    }

    @Test
    void auctionFlipFindsUnderpricedBin() {
        ModConfig c = cfg();
        c.minAuctionCount = 3;
        List<BinAuction> a = List.of(
                new BinAuction("u1", "HYPERION", "Hyperion", 500e6, 1),
                new BinAuction("u2", "HYPERION", "Hyperion", 600e6, 1),
                new BinAuction("u3", "HYPERION", "Hyperion", 610e6, 1));
        List<FlipEntry> res = Calculators.auctionFlips(a, c);
        assertEquals(1, res.size());
        assertEquals("viewauction u1", res.get(0).command());
        double resale = 600e6 - 1;
        assertEquals(resale - resale * 0.035 - 500e6, res.get(0).profit(), 1);
    }

    @Test
    void liveApiSmoke() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("live"), "nur mit -Dlive=true");
        ModConfig c = new ModConfig();
        Map<String, BazaarProduct> bz = HypixelApi.fetchBazaar();
        Map<String, ItemInfo> items = HypixelApi.fetchItems();
        assertFalse(bz.isEmpty());
        print("Bazaar", Calculators.bazaarFlips(bz, items, c));
        print("NPC", Calculators.npcFlips(bz, items, c));
        print("Shards", Calculators.shardPrices(bz, items, c));
        long t = System.currentTimeMillis();
        List<BinAuction> auctions = HypixelApi.fetchBinAuctions();
        System.out.println("AH: " + auctions.size() + " BINs in " + (System.currentTimeMillis() - t) + " ms");
        assertFalse(auctions.isEmpty());
        print("AH", Calculators.auctionFlips(auctions, c));
    }

    private static void print(String label, List<FlipEntry> list) {
        list.sort((x, y) -> Double.compare(y.score(), x.score()));
        System.out.println("== " + label + ": " + list.size());
        list.stream().limit(5).forEach(e -> System.out.println("  " + e.title() + " | " + e.info() + " | " + (long) e.profit()));
    }
}
