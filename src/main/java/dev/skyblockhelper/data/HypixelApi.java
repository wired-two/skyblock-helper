package dev.skyblockhelper.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skyblockhelper.SkyblockHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Liest die öffentlichen Hypixel-Skyblock-Endpunkte (kein API-Key nötig). */
public final class HypixelApi {
    private static final String BASE = "https://api.hypixel.net/v2";

    private HypixelApi() {}

    public static Map<String, BazaarProduct> fetchBazaar() throws Exception {
        JsonObject root = Http.getJson(BASE + "/skyblock/bazaar");
        if (!root.get("success").getAsBoolean()) throw new IllegalStateException("Bazaar-API meldet success=false");
        Map<String, BazaarProduct> out = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("products").entrySet()) {
            JsonObject qs = e.getValue().getAsJsonObject().getAsJsonObject("quick_status");
            if (qs == null) continue;
            out.put(e.getKey(), new BazaarProduct(
                    e.getKey(),
                    qs.get("buyPrice").getAsDouble(),
                    qs.get("sellPrice").getAsDouble(),
                    qs.get("buyMovingWeek").getAsLong(),
                    qs.get("sellMovingWeek").getAsLong(),
                    qs.has("buyOrders") ? qs.get("buyOrders").getAsInt() : 0,
                    qs.has("sellOrders") ? qs.get("sellOrders").getAsInt() : 0));
        }
        return out;
    }

    public static Map<String, ItemInfo> fetchItems() throws Exception {
        JsonObject root = Http.getJson(BASE + "/resources/skyblock/items");
        Map<String, ItemInfo> out = new HashMap<>();
        for (JsonElement el : root.getAsJsonArray("items")) {
            JsonObject o = el.getAsJsonObject();
            String id = o.get("id").getAsString();
            String name = o.has("name") ? stripColor(o.get("name").getAsString()) : id;
            double npc = o.has("npc_sell_price") ? o.get("npc_sell_price").getAsDouble() : 0;
            out.put(id, new ItemInfo(id, name, npc));
        }
        return out;
    }

    /** Lädt alle Auktionsseiten parallel und liefert nur aktive BIN-Auktionen. */
    public static List<BinAuction> fetchBinAuctions() throws Exception {
        JsonObject first = Http.getJson(BASE + "/skyblock/auctions?page=0");
        int pages = first.get("totalPages").getAsInt();
        List<BinAuction> all = new ArrayList<>(parsePage(first));
        ExecutorService pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "SkyblockHelper-AH");
            t.setDaemon(true);
            return t;
        });
        try {
            List<Future<List<BinAuction>>> futures = new ArrayList<>();
            for (int p = 1; p < pages; p++) {
                final int page = p;
                futures.add(pool.submit(() -> parsePage(Http.getJson(BASE + "/skyblock/auctions?page=" + page))));
            }
            for (Future<List<BinAuction>> f : futures) {
                try {
                    all.addAll(f.get());
                } catch (Exception e) {
                    SkyblockHelper.LOGGER.debug("AH-Seite fehlgeschlagen", e);
                }
            }
        } finally {
            pool.shutdownNow();
        }
        return all;
    }

    private static List<BinAuction> parsePage(JsonObject page) {
        List<BinAuction> out = new ArrayList<>();
        JsonArray arr = page.getAsJsonArray("auctions");
        if (arr == null) return out;
        for (JsonElement el : arr) {
            JsonObject a = el.getAsJsonObject();
            if (!a.has("bin") || !a.get("bin").getAsBoolean()) continue;
            if (a.has("claimed") && a.get("claimed").getAsBoolean()) continue;
            try {
                ItemKey key = itemKey(a.get("item_bytes").getAsString());
                if (key == null) continue;
                out.add(new BinAuction(
                        a.get("uuid").getAsString(),
                        key.key,
                        stripColor(a.get("item_name").getAsString()),
                        a.get("starting_bid").getAsDouble(),
                        key.count));
            } catch (Exception ignored) {
                // einzelne kaputte Auktion überspringen
            }
        }
        return out;
    }

    private record ItemKey(String key, int count) {}

    /** Max-Level-XP (Level 100) je Pet-Seltenheit. */
    private static final Map<String, Double> PET_MAX_EXP = Map.of(
            "COMMON", 5_624_785d, "UNCOMMON", 8_644_220d, "RARE", 12_626_665d,
            "EPIC", 18_608_500d, "LEGENDARY", 25_353_230d, "MYTHIC", 25_353_230d);

    /**
     * Erzeugt aus dem NBT einer Auktion einen Schlüssel, unter dem vergleichbare Items gruppiert werden.
     * Pets nach Typ+Seltenheit(+Lvl100), Bücher nach Enchant+Level, sonst Item-ID (+Recomb, +Sterne).
     */
    private static ItemKey itemKey(String itemBytes) throws Exception {
        byte[] raw = Base64.getDecoder().decode(itemBytes);
        CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(raw), NbtAccounter.unlimitedHeap());
        ListTag list = root.getListOrEmpty("i");
        if (list.isEmpty()) return null;
        CompoundTag item = list.getCompoundOrEmpty(0);
        int count = Math.max(1, item.getIntOr("Count", 1));
        CompoundTag extra = item.getCompoundOrEmpty("tag").getCompoundOrEmpty("ExtraAttributes");
        String id = extra.getStringOr("id", "");
        if (id.isEmpty()) return null;

        switch (id) {
            case "PET" -> {
                JsonObject pet = JsonParser.parseString(extra.getStringOr("petInfo", "{}")).getAsJsonObject();
                String type = pet.has("type") ? pet.get("type").getAsString() : "?";
                String tier = pet.has("tier") ? pet.get("tier").getAsString() : "?";
                double exp = pet.has("exp") ? pet.get("exp").getAsDouble() : 0;
                boolean max = exp >= PET_MAX_EXP.getOrDefault(tier, Double.MAX_VALUE);
                boolean skin = pet.has("skin") && !pet.get("skin").isJsonNull();
                String held = pet.has("heldItem") && !pet.get("heldItem").isJsonNull() ? ":" + pet.get("heldItem").getAsString() : "";
                return new ItemKey("PET:" + type + ":" + tier + (max ? ":LVL100" : "") + (skin ? ":SKIN" : "") + held, 1);
            }
            case "ENCHANTED_BOOK" -> {
                CompoundTag ench = extra.getCompoundOrEmpty("enchantments");
                if (ench.keySet().size() != 1) return null;
                String name = ench.keySet().iterator().next();
                return new ItemKey("BOOK:" + name.toUpperCase() + ":" + ench.getIntOr(name, 0), count);
            }
            case "RUNE", "UNIQUE_RUNE" -> {
                CompoundTag runes = extra.getCompoundOrEmpty("runes");
                if (runes.keySet().size() != 1) return null;
                String name = runes.keySet().iterator().next();
                return new ItemKey("RUNE:" + name + ":" + runes.getIntOr(name, 0), count);
            }
            default -> {
                StringBuilder sb = new StringBuilder(id);
                if (extra.getIntOr("rarity_upgrades", 0) > 0) sb.append(":RECOMB");
                int stars = Math.max(extra.getIntOr("upgrade_level", 0), extra.getIntOr("dungeon_item_level", 0));
                if (stars > 0) sb.append(":S").append(stars);
                if (extra.getIntOr("is_shiny", 0) > 0) sb.append(":SHINY");
                if (!extra.getStringOr("skin", "").isEmpty()) sb.append(":SKIN");
                int scrolls = extra.getListOrEmpty("ability_scroll").size();
                if (scrolls > 0) sb.append(":SCROLLS").append(scrolls);
                return new ItemKey(sb.toString(), count);
            }
        }
    }

    public static String stripColor(String s) {
        return s.replaceAll("§.", "");
    }
}
