package dev.skyblockhelper.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.config.ModConfig;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Craft- und Forge-Rezepte aus dem oeffentlichen NotEnoughUpdates-Item-Repo
 * (wird als ZIP heruntergeladen und lokal zwischengespeichert).
 */
public final class RecipeRepo {
    private static final String URL =
            "https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/archive/refs/heads/master.zip";
    private static final String[] SLOTS = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};

    public enum Type { CRAFT, FORGE }

    /** Ein Rezept: Zutaten (Bazaar-IDs -> Menge), Ergebnis-ID und -Menge, Forge-Dauer in Sekunden. */
    public record Recipe(Type type, String outputId, int outputCount, Map<String, Integer> inputs, long durationSeconds) {}

    private RecipeRepo() {}

    private static Path cacheFile() {
        return ModConfig.dir().resolve("neu-repo.zip");
    }

    public static List<Recipe> load(int refreshHours) throws Exception {
        Path zip = cacheFile();
        boolean stale = !Files.exists(zip)
                || Duration.between(Files.getLastModifiedTime(zip).toInstant(), Instant.now()).toHours() >= refreshHours;
        if (stale) {
            SkyblockHelper.LOGGER.info("Lade Rezept-Repo herunter ...");
            Path tmp = zip.resolveSibling("neu-repo.zip.part");
            try (InputStream in = Http.getStream(URL, 120)) {
                Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(tmp, zip, StandardCopyOption.REPLACE_EXISTING);
        }
        List<Recipe> out = new ArrayList<>();
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory() || !name.contains("/items/") || !name.endsWith(".json")) continue;
                try {
                    JsonObject item = JsonParser.parseReader(
                            new InputStreamReader(new NonClosingStream(zin), StandardCharsets.UTF_8)).getAsJsonObject();
                    parseItem(item, out);
                } catch (Exception ignored) {
                    // fehlerhafte Datei ueberspringen
                }
            }
        }
        SkyblockHelper.LOGGER.info("{} Rezepte geladen", out.size());
        return out;
    }

    static void parseItem(JsonObject item, List<Recipe> out) {
        if (!item.has("internalname")) return;
        String outputId = toBazaarId(item.get("internalname").getAsString());
        if (item.has("recipe") && item.get("recipe").isJsonObject()) {
            Recipe r = parseCrafting(item.getAsJsonObject("recipe"), outputId);
            if (r != null) out.add(r);
        }
        if (item.has("recipes") && item.get("recipes").isJsonArray()) {
            for (JsonElement el : item.getAsJsonArray("recipes")) {
                if (!el.isJsonObject()) continue;
                JsonObject rec = el.getAsJsonObject();
                String type = rec.has("type") ? rec.get("type").getAsString() : "crafting";
                String out2 = rec.has("overrideOutputId") ? toBazaarId(rec.get("overrideOutputId").getAsString()) : outputId;
                if (type.equals("crafting")) {
                    Recipe r = parseCrafting(rec, out2);
                    if (r != null) out.add(r);
                } else if (type.equals("forge") && rec.has("inputs")) {
                    Map<String, Integer> inputs = new LinkedHashMap<>();
                    for (JsonElement in : rec.getAsJsonArray("inputs")) addIngredient(inputs, in.getAsString());
                    if (inputs.isEmpty()) continue;
                    int count = rec.has("count") ? (int) rec.get("count").getAsDouble() : 1;
                    long dur = rec.has("duration") ? rec.get("duration").getAsLong() : 0;
                    out.add(new Recipe(Type.FORGE, out2, Math.max(1, count), inputs, dur));
                }
            }
        }
    }

    private static Recipe parseCrafting(JsonObject rec, String outputId) {
        Map<String, Integer> inputs = new LinkedHashMap<>();
        for (String slot : SLOTS) {
            if (rec.has(slot) && rec.get(slot).isJsonPrimitive()) addIngredient(inputs, rec.get(slot).getAsString());
        }
        if (inputs.isEmpty()) return null;
        int count = rec.has("count") ? (int) rec.get("count").getAsDouble() : 1;
        return new Recipe(Type.CRAFT, outputId, Math.max(1, count), inputs, 0);
    }

    private static void addIngredient(Map<String, Integer> inputs, String raw) {
        if (raw == null || raw.isBlank()) return;
        int idx = raw.lastIndexOf(':');
        String id = idx > 0 ? raw.substring(0, idx) : raw;
        int amount = 1;
        if (idx > 0) {
            try {
                amount = (int) Math.round(Double.parseDouble(raw.substring(idx + 1)));
            } catch (NumberFormatException ignored) {
                return;
            }
        }
        inputs.merge(toBazaarId(id), amount, Integer::sum);
    }

    /** NEU nutzt "NAME;LEVEL" fuer Buecher/Pets; der Bazaar nutzt z.B. ENCHANTMENT_NAME_LEVEL. */
    static String toBazaarId(String neuId) {
        int semi = neuId.indexOf(';');
        if (semi > 0) {
            return "ENCHANTMENT_" + neuId.substring(0, semi) + "_" + neuId.substring(semi + 1);
        }
        return neuId.replace('-', ':');
    }

    /** Verhindert, dass der JSON-Reader den ZipInputStream schliesst. */
    private static final class NonClosingStream extends java.io.FilterInputStream {
        NonClosingStream(InputStream in) { super(in); }
        @Override public void close() {}
    }
}
