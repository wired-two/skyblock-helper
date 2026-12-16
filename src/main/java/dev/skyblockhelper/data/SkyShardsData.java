package dev.skyblockhelper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyblockhelper.SkyblockHelper;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shard-Fusion-Rezepte von skyshards.com (fusion-data.json), lokal zwischengespeichert.
 *
 * Aufbau der Datei:
 *   shards:  { "C1": { name, rarity, fuse_amount, internal_id: "SHARD_GROVE", ... }, ... }
 *   recipes: { "<Ergebnis-Key>": { "<Menge>": [ ["<Input1-Key>", "<Input2-Key>"], ... ] }, ... }
 *
 * Jeder Input verbraucht seine eigene fuse_amount (Chameleon 1, Reptile/Amphibian/Elemental 2, sonst 5).
 */
public final class SkyShardsData {
    private static final String URL = "https://skyshards.com/fusion-data.json";

    public record Shard(String key, String bazaarId, String name, String rarity, int fuseAmount) {}

    /** Ein moegliches Ergebnis eines Input-Paares. */
    public record Fusion(Shard input1, Shard input2, Shard output, int outputAmount) {}

    private SkyShardsData() {}

    public static List<Fusion> load(Path cacheDir, int refreshHours) throws Exception {
        Path file = cacheDir.resolve("skyshards-fusion-data.json");
        Files.createDirectories(cacheDir);
        boolean stale = !Files.exists(file)
                || Duration.between(Files.getLastModifiedTime(file).toInstant(), Instant.now()).toHours() >= refreshHours;
        if (stale) {
            try {
                SkyblockHelper.LOGGER.info("Lade SkyShards-Fusion-Daten ...");
                Path tmp = file.resolveSibling(file.getFileName() + ".part");
                try (InputStream in = Http.getStream(URL, 60)) {
                    Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
                }
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                if (!Files.exists(file)) throw e;
                SkyblockHelper.LOGGER.warn("SkyShards-Download fehlgeschlagen, nutze alte Kopie: {}", e.toString());
            }
        }
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(JsonParser.parseReader(r).getAsJsonObject());
        }
    }

    static List<Fusion> parse(JsonObject root) {
        Map<String, Shard> shards = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("shards").entrySet()) {
            JsonObject s = e.getValue().getAsJsonObject();
            if (!s.has("internal_id") || s.get("internal_id").isJsonNull()) continue;
            shards.put(e.getKey(), new Shard(
                    e.getKey(),
                    s.get("internal_id").getAsString(),
                    s.has("name") ? s.get("name").getAsString() : e.getKey(),
                    s.has("rarity") ? s.get("rarity").getAsString() : "",
                    s.has("fuse_amount") ? s.get("fuse_amount").getAsInt() : 5));
        }
        List<Fusion> out = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("recipes").entrySet()) {
            Shard output = shards.get(e.getKey());
            if (output == null) continue;
            for (Map.Entry<String, JsonElement> q : e.getValue().getAsJsonObject().entrySet()) {
                int amount;
                try {
                    amount = Integer.parseInt(q.getKey());
                } catch (NumberFormatException ex) {
                    continue;
                }
                for (JsonElement pairEl : q.getValue().getAsJsonArray()) {
                    JsonArray pair = pairEl.getAsJsonArray();
                    if (pair.size() != 2) continue;
                    Shard a = shards.get(pair.get(0).getAsString());
                    Shard b = shards.get(pair.get(1).getAsString());
                    if (a != null && b != null) out.add(new Fusion(a, b, output, amount));
                }
            }
        }
        return out;
    }
}
