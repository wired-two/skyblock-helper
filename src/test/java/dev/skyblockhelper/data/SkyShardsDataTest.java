package dev.skyblockhelper.data;

import com.google.gson.JsonParser;
import dev.skyblockhelper.calc.Calculators;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.config.ModConfig;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SkyShardsDataTest {
    private static final String JSON = """
            {"shards":{
              "C1":{"name":"Grove","rarity":"common","fuse_amount":2,"internal_id":"SHARD_GROVE"},
              "C2":{"name":"Bal","rarity":"common","fuse_amount":5,"internal_id":"SHARD_BAL"},
              "U1":{"name":"Tiger","rarity":"uncommon","fuse_amount":5,"internal_id":"SHARD_TIGER"},
              "U2":{"name":"Lion","rarity":"uncommon","fuse_amount":5,"internal_id":"SHARD_LION"}},
             "recipes":{
              "U1":{"1":[["C1","C2"]]},
              "U2":{"2":[["C1","C2"]]}}}
            """;

    private static ModConfig cfg() {
        ModConfig c = new ModConfig();
        c.useOrders = false;
        c.minProfit = 0;
        c.marketSharePercent = 100;
        return c;
    }

    @Test
    void parsesAndPicksBestOutputPerPair() {
        List<SkyShardsData.Fusion> f = SkyShardsData.parse(JsonParser.parseString(JSON).getAsJsonObject());
        assertEquals(2, f.size());
        Map<String, BazaarProduct> bz = Map.of(
                "SHARD_GROVE", new BazaarProduct("SHARD_GROVE", 100, 90, 7000, 7000),
                "SHARD_BAL", new BazaarProduct("SHARD_BAL", 1000, 900, 7000, 7000),
                "SHARD_TIGER", new BazaarProduct("SHARD_TIGER", 9000, 8000, 7000, 7000),
                "SHARD_LION", new BazaarProduct("SHARD_LION", 6000, 5000, 7000, 7000));
        List<FlipEntry> res = Calculators.skyShardsFusions(f, bz, cfg());
        // Kosten: 2*100 + 5*1000 = 5200. Tiger: 8000*0.9875 = 7900. Lion: 2*5000*0.9875 = 9875 -> Lion ist besser
        assertEquals(1, res.size());
        assertEquals("2x Lion Shard", res.get(0).title());
        assertEquals(9875 - 5200, res.get(0).profit(), 1e-6);
        // Absatz/Tag (Insta): Ergebnis 7000/7/2 = 500, Grove 1000/2 = 500, Bal 1000/5 = 200 -> 200 Fusionen/Tag
        assertEquals((9875 - 5200) * 200.0, res.get(0).score(), 1e-6);
    }

    @Test
    void lowVolumeFusionIsHidden() {
        List<SkyShardsData.Fusion> f = SkyShardsData.parse(JsonParser.parseString(JSON).getAsJsonObject());
        Map<String, BazaarProduct> bz = Map.of(
                "SHARD_GROVE", new BazaarProduct("SHARD_GROVE", 100, 90, 7000, 7000),
                "SHARD_BAL", new BazaarProduct("SHARD_BAL", 1000, 900, 7000, 7000),
                "SHARD_TIGER", new BazaarProduct("SHARD_TIGER", 9000, 8000, 3, 3),   // < 1 pro Tag
                "SHARD_LION", new BazaarProduct("SHARD_LION", 6000, 5000, 3, 3));
        assertEquals(0, Calculators.skyShardsFusions(f, bz, cfg()).size());
    }

    @Test
    void liveSkyShards() throws Exception {
        Assumptions.assumeTrue(Boolean.getBoolean("live"), "nur mit -Dlive=true");
        Path dir = Files.createTempDirectory("sbh");
        List<SkyShardsData.Fusion> f = SkyShardsData.load(dir, 1);
        System.out.println("SkyShards-Fusionen: " + f.size());
        assertFalse(f.isEmpty());
        ModConfig c = new ModConfig();
        for (boolean orders : new boolean[]{true, false}) {
            c.useOrders = orders;
            List<FlipEntry> res = Calculators.skyShardsFusions(f, HypixelApi.fetchBazaar(), c);
            res.sort(Comparator.comparingDouble(FlipEntry::profit).reversed());
            System.out.println("== Fusion (" + (orders ? "Orders" : "Insta") + "): " + res.size());
            res.stream().limit(6).forEach(e -> System.out.println("  " + e.title() + " | " + e.info() + " | " + (long) e.profit()));
        }
    }
}
