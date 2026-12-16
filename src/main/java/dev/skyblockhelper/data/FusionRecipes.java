package dev.skyblockhelper.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import com.google.gson.stream.JsonReader;
import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.config.ModConfig;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Shard-Fusion-Rezepte aus config/skyblockhelper/shard_fusions.json.
 * Die Datei wird von Hand (z.B. mit den Daten aus dem Hypixel-Forum) gepflegt
 * und per "/sbh reload" oder ueber die Einstellungen neu geladen.
 */
public final class FusionRecipes {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static class Part {
        /** Bazaar-ID (z.B. SHARD_BAL) oder einfach der Shard-Name (z.B. "Bal"). */
        public String id;
        public int amount = 1;

        public Part() {}
        public Part(String id, int amount) { this.id = id; this.amount = amount; }
    }

    public static class Recipe {
        public String name;
        public List<Part> inputs = new ArrayList<>();
        public List<Part> outputs = new ArrayList<>();
        /** Quelle, z.B. Link zum Forum-Thread. Nur zur Info. */
        public String source = "";
        public boolean enabled = true;
    }

    public static class FileData {
        @SerializedName("_info")
        public List<String> info = new ArrayList<>();
        public List<Recipe> recipes = new ArrayList<>();
    }

    private FusionRecipes() {}

    public static Path file() {
        return ModConfig.dir().resolve("shard_fusions.json");
    }

    public static List<Recipe> load() {
        try {
            Files.createDirectories(ModConfig.dir());
            if (!Files.exists(file())) writeTemplate();
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                JsonReader jr = new JsonReader(r);
                jr.setStrictness(com.google.gson.Strictness.LENIENT); // erlaubt // Kommentare
                FileData data = GSON.fromJson(jr, FileData.class);
                List<Recipe> out = new ArrayList<>();
                if (data != null && data.recipes != null) {
                    for (Recipe rec : data.recipes) {
                        if (rec != null && rec.enabled && rec.inputs != null && rec.outputs != null
                                && !rec.inputs.isEmpty() && !rec.outputs.isEmpty()) {
                            out.add(rec);
                        }
                    }
                }
                return out;
            }
        } catch (Exception e) {
            SkyblockHelper.LOGGER.error("shard_fusions.json konnte nicht gelesen werden", e);
            return List.of();
        }
    }

    private static void writeTemplate() throws Exception {
        FileData data = new FileData();
        data.info.add("OPTIONAL: Alle Fusionen kommen automatisch von skyshards.com. Hier nur zusaetzliche eigene Rezepte eintragen.");
        data.info.add("Trage hier die Rezepte aus dem Hypixel-Forum ein. 'id' ist die Bazaar-ID (SHARD_...) oder der Shard-Name.");
        data.info.add("'amount' = benoetigte bzw. erhaltene Menge. 'enabled': false blendet ein Rezept aus.");
        data.info.add("Nach dem Speichern im Spiel '/sbh reload' ausfuehren.");
        Recipe example = new Recipe();
        example.name = "BEISPIEL - bitte durch echtes Rezept ersetzen";
        example.inputs.add(new Part("SHARD_GRIFFIN", 5));
        example.inputs.add(new Part("Bal", 5));
        example.outputs.add(new Part("SHARD_TIAMAT", 1));
        example.source = "https://hypixel.net/ (Forum-Link eintragen)";
        example.enabled = false;
        data.recipes.add(example);
        try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
            GSON.toJson(data, w);
        }
    }

    /** Loest einen Shard-Namen oder eine ID zu einer Bazaar-ID auf. */
    public static String resolveId(String raw, java.util.Map<String, BazaarProduct> bazaar) {
        if (raw == null) return "";
        String s = raw.trim();
        if (bazaar.containsKey(s)) return s;
        String norm = s.toUpperCase().replaceAll("\\s*SHARD$", "").replaceAll("[^A-Z0-9]+", "_");
        if (bazaar.containsKey(norm)) return norm;
        if (bazaar.containsKey("SHARD_" + norm)) return "SHARD_" + norm;
        return norm.startsWith("SHARD_") ? norm : "SHARD_" + norm;
    }
}
