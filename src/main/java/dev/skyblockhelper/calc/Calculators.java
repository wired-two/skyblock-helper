package dev.skyblockhelper.calc;

import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.BazaarProduct;
import dev.skyblockhelper.data.BinAuction;
import dev.skyblockhelper.data.FusionRecipes;
import dev.skyblockhelper.data.ItemInfo;
import dev.skyblockhelper.data.RecipeRepo;
import dev.skyblockhelper.data.SkyShardsData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Alle Gewinn-Berechnungen. Reine Funktionen auf den Markt-Snapshots. */
public final class Calculators {
    private Calculators() {}

    /** Hypixel-Stack-Limit für eine einzelne Bazaar-Order. */
    private static final double MAX_ORDER = 71_680;

    // ------------------------------------------------------------------ Namen

    public static String name(String id, Map<String, ItemInfo> items) {
        ItemInfo info = items.get(id);
        if (info != null) return info.name();
        if (id.startsWith("ENCHANTMENT_")) {
            String rest = id.substring("ENCHANTMENT_".length());
            int us = rest.lastIndexOf('_');
            if (us > 0) return pretty(rest.substring(0, us)) + " " + roman(rest.substring(us + 1));
        }
        if (id.startsWith("SHARD_")) return pretty(id.substring(6)) + " Shard";
        return pretty(id);
    }

    private static String pretty(String id) {
        StringBuilder sb = new StringBuilder();
        for (String w : id.toLowerCase().split("_")) {
            if (w.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    private static String roman(String n) {
        String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        try {
            int i = Integer.parseInt(n);
            return i > 0 && i < r.length ? r[i] : n;
        } catch (NumberFormatException e) {
            return n;
        }
    }

    private static String priceMode(ModConfig cfg) {
        return cfg.useOrders ? "Buy Order / Sell Offer" : "Insta-Buy / Insta-Sell";
    }

    private static double budgetCap(ModConfig cfg, double unitCost) {
        if (cfg.maxBudget <= 0 || unitCost <= 0) return Double.MAX_VALUE;
        return Math.floor(cfg.maxBudget / unitCost);
    }

    // ------------------------------------------------------------------ Shard-Fusion

    public static List<FlipEntry> fusions(List<FusionRecipes.Recipe> recipes, Map<String, BazaarProduct> bz,
                                          Map<String, ItemInfo> items, ModConfig cfg) {
        List<FlipEntry> out = new ArrayList<>();
        for (FusionRecipes.Recipe rec : recipes) {
            double cost = 0, value = 0;
            List<String> details = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            details.add("§7Zutaten:");
            for (FusionRecipes.Part p : rec.inputs) {
                String id = FusionRecipes.resolveId(p.id, bz);
                BazaarProduct prod = bz.get(id);
                if (prod == null || prod.buyCost(cfg.useOrders) <= 0) { missing.add(id); continue; }
                double c = prod.buyCost(cfg.useOrders) * p.amount;
                cost += c;
                details.add("§f " + p.amount + "x " + name(id, items) + " §7= §c" + Fmt.coins(c));
            }
            details.add("§7Ergebnis:");
            long outVolume = Long.MAX_VALUE;
            String firstOut = null;
            for (FusionRecipes.Part p : rec.outputs) {
                String id = FusionRecipes.resolveId(p.id, bz);
                if (firstOut == null) firstOut = id;
                BazaarProduct prod = bz.get(id);
                if (prod == null || prod.sellValue(cfg.useOrders) <= 0) { missing.add(id); continue; }
                double v = prod.sellValue(cfg.useOrders) * p.amount * cfg.taxFactor();
                value += v;
                outVolume = Math.min(outVolume, prod.minWeeklyVolume());
                details.add("§f " + p.amount + "x " + name(id, items) + " §7= §a" + Fmt.coins(v) + " §8(nach Steuer)");
            }
            String title = rec.name != null && !rec.name.isBlank() ? rec.name
                    : (firstOut != null ? name(firstOut, items) : "Fusion");
            if (!missing.isEmpty()) {
                details.add("§cKein Bazaar-Preis für: " + String.join(", ", missing));
                out.add(new FlipEntry(title, "§cPreis fehlt", Double.NaN, cost, Double.NEGATIVE_INFINITY, details, null));
                continue;
            }
            double profit = value - cost;
            details.add("§7Kosten: §c" + Fmt.coins(cost) + " §7| Wert: §a" + Fmt.coins(value));
            details.add("§7Profit pro Fusion: " + (profit >= 0 ? "§a" : "§c") + Fmt.coins(profit));
            if (outVolume != Long.MAX_VALUE) details.add("§7Ergebnis-Volumen/Woche: §f" + Fmt.num(outVolume));
            if (rec.source != null && !rec.source.isBlank()) details.add("§8Quelle: " + rec.source);
            details.add("§8Preise: " + priceMode(cfg));
            String info = "Kosten " + Fmt.coins(cost) + " | Marge " + Fmt.pct(cost > 0 ? profit / cost * 100 : 0);
            String cmd = firstOut != null ? "bz " + name(firstOut, items).replace(" Shard", "") : null;
            out.add(new FlipEntry(title, info, profit, cost, profit, details, cmd));
        }
        return out;
    }

    /**
     * Automatische Shard-Fusionen aus den SkyShards-Daten.
     * Ein Input-Paar hat bis zu 3 mögliche Ergebnisse, man wählt eines: gerechnet wird mit dem besten.
     * Angezeigt wird pro Ergebnis-Shard das profitabelste Input-Paar.
     */
    public static List<FlipEntry> skyShardsFusions(List<SkyShardsData.Fusion> fusions, Map<String, BazaarProduct> bz,
                                                   ModConfig cfg) {
        record Calc(SkyShardsData.Fusion f, double cost, double value, double profit, double perDay) {
            double daily() { return profit * perDay; }
        }
        // 1) Profit und Tages-Absatz jeder möglichen Fusion, gruppiert nach Input-Paar
        Map<String, List<Calc>> byPair = new HashMap<>();
        for (SkyShardsData.Fusion f : fusions) {
            BazaarProduct a = bz.get(f.input1().bazaarId());
            BazaarProduct b = bz.get(f.input2().bazaarId());
            BazaarProduct o = bz.get(f.output().bazaarId());
            if (a == null || b == null || o == null) continue;
            double pa = a.buyCost(cfg.useOrders), pb = b.buyCost(cfg.useOrders), po = o.sellValue(cfg.useOrders);
            if (pa <= 0 || pb <= 0 || po <= 0) continue;
            double cost = pa * f.input1().fuseAmount() + pb * f.input2().fuseAmount();
            double value = po * f.outputAmount() * cfg.taxFactor();
            byPair.computeIfAbsent(f.input1().key() + "|" + f.input2().key(), k -> new ArrayList<>())
                    .add(new Calc(f, cost, value, value - cost, fusionsPerDay(f, a, b, o, cost, cfg)));
        }
        // 2) Pro Paar das beste Ergebnis (nach Profit pro Tag), dann pro Ergebnis-Shard das beste Paar
        Map<String, FlipEntry> bestPerOutput = new HashMap<>();
        Map<String, Double> bestScore = new HashMap<>();
        for (List<Calc> options : byPair.values()) {
            options.sort(Comparator.comparingDouble(Calc::daily).reversed());
            Calc best = null;
            for (Calc c : options) {
                if (c.profit() > 0 && c.perDay() >= Math.max(cfg.minFusionsPerDay, 1e-9)) { best = c; break; }
            }
            if (best == null || best.profit() < cfg.minProfit) continue;
            if (cfg.maxBudget > 0 && best.cost() > cfg.maxBudget) continue;
            String outKey = best.f().output().key();
            if (bestScore.getOrDefault(outKey, -1.0) >= best.daily()) continue;

            SkyShardsData.Fusion f = best.f();
            BazaarProduct outP = bz.get(f.output().bazaarId());
            List<String> d = new ArrayList<>();
            d.add("§7Zutaten:");
            d.add(ingredientLine(f.input1(), bz, cfg));
            if (f.input1().key().equals(f.input2().key())) d.add("§8 (gleicher Shard zweimal)");
            else d.add(ingredientLine(f.input2(), bz, cfg));
            d.add("§7Ergebnis: §f" + f.outputAmount() + "x " + f.output().name() + " Shard §7(" + rarity(f.output().rarity())
                    + "§7) §7= §a" + Fmt.coins(best.value()) + " §8(nach Steuer)");
            d.add("§7Kosten: §c" + Fmt.coins(best.cost()) + " §7| Profit/Fusion: §a" + Fmt.coins(best.profit())
                    + " §7(" + Fmt.pct(best.profit() / best.cost() * 100) + ")");
            d.add("§7Absatz: §f~" + fmtPerDay(best.perDay()) + " Fusionen/Tag §7-> §a" + Fmt.coins(best.daily()) + "/Tag");
            d.add("§8 (" + Fmt.amount(cfg.marketSharePercent) + " % Marktanteil am Volumen von Zutaten und Ergebnis"
                    + (cfg.maxBudget > 0 ? ", Budget" : "") + ")");
            d.add("§7Ergebnis-Volumen/Woche: §f" + Fmt.num(outP.minWeeklyVolume()));
            if (options.size() > 1) {
                d.add("§7Andere Ergebnisse dieses Paares:");
                for (Calc c : options) {
                    if (c == best) continue;
                    d.add("§8 " + c.f().outputAmount() + "x " + c.f().output().name() + ": "
                            + (c.profit() >= 0 ? "§a+" : "§c") + Fmt.coins(c.profit()) + "§8/Fusion, ~" + fmtPerDay(c.perDay()) + "/Tag");
                }
            }
            d.add("§8Daten: skyshards.com | Preise: " + priceMode(cfg));
            String info = f.input1().fuseAmount() + "x " + f.input1().name() + " + " + f.input2().fuseAmount() + "x "
                    + f.input2().name() + " | ~" + fmtPerDay(best.perDay()) + "/Tag = " + Fmt.coins(best.daily()) + "/Tag";
            String title = f.outputAmount() + "x " + f.output().name() + " Shard";
            bestScore.put(outKey, best.daily());
            bestPerOutput.put(outKey, new FlipEntry(title, info, best.profit(), best.cost(), best.daily(), d,
                    "bz " + f.input1().name()));
        }
        return new ArrayList<>(bestPerOutput.values());
    }

    /**
     * Wie viele dieser Fusionen sich pro Tag realistisch umsetzen lassen: begrenzt durch das Tagesvolumen,
     * mit dem die Zutaten eingekauft und das Ergebnis verkauft werden kann, und durch das Budget.
     * Orders: Buy Orders werden von Insta-Sells gefüllt, Sell Offers von Insta-Buys.
     */
    static double fusionsPerDay(SkyShardsData.Fusion f, BazaarProduct a, BazaarProduct b, BazaarProduct o,
                                double cost, ModConfig cfg) {
        double outDaily = (cfg.useOrders ? o.buyVolumeWeek() : o.sellVolumeWeek()) / 7.0 / f.outputAmount();
        double inA = (cfg.useOrders ? a.sellVolumeWeek() : a.buyVolumeWeek()) / 7.0;
        double inB = (cfg.useOrders ? b.sellVolumeWeek() : b.buyVolumeWeek()) / 7.0;
        double inDaily = f.input1().key().equals(f.input2().key())
                ? inA / (f.input1().fuseAmount() + f.input2().fuseAmount())
                : Math.min(inA / f.input1().fuseAmount(), inB / f.input2().fuseAmount());
        double perDay = Math.min(outDaily, inDaily) * cfg.marketSharePercent / 100.0;
        if (cfg.maxBudget > 0) perDay = Math.min(perDay, Math.floor(cfg.maxBudget / cost));
        return perDay;
    }

    private static String fmtPerDay(double v) {
        return v >= 10 ? Fmt.amount(Math.floor(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private static String ingredientLine(SkyShardsData.Shard s, Map<String, BazaarProduct> bz, ModConfig cfg) {
        double c = bz.get(s.bazaarId()).buyCost(cfg.useOrders) * s.fuseAmount();
        return "§f " + s.fuseAmount() + "x " + s.name() + " Shard §7(" + rarity(s.rarity()) + "§7) = §c" + Fmt.coins(c);
    }

    private static String rarity(String r) {
        return switch (r.toLowerCase()) {
            case "common" -> "§fCommon";
            case "uncommon" -> "§aUncommon";
            case "rare" -> "§9Rare";
            case "epic" -> "§5Epic";
            case "legendary" -> "§6Legendary";
            default -> "§7" + r;
        };
    }

    /** Referenzliste aller Shard-Preise (wenn noch keine Rezepte eingetragen sind). */
    public static List<FlipEntry> shardPrices(Map<String, BazaarProduct> bz, Map<String, ItemInfo> items, ModConfig cfg) {
        List<FlipEntry> out = new ArrayList<>();
        for (BazaarProduct p : bz.values()) {
            if (!p.id().startsWith("SHARD_") || !p.tradeable()) continue;
            String n = name(p.id(), items);
            List<String> d = List.of(
                    "§7Bazaar-ID: §f" + p.id(),
                    "§7Insta-Buy: §f" + Fmt.coins(p.instaBuy()) + " §7| Insta-Sell: §f" + Fmt.coins(p.instaSell()),
                    "§7Volumen/Woche: §f" + Fmt.num(p.minWeeklyVolume()));
            out.add(new FlipEntry(n, "Kauf " + Fmt.coins(p.instaBuy()) + " | Verkauf " + Fmt.coins(p.instaSell()),
                    p.instaBuy(), p.instaBuy(), p.instaBuy(), d, "bz " + n.replace(" Shard", "")));
        }
        out.sort(Comparator.comparingDouble(FlipEntry::score).reversed());
        return out;
    }

    // ------------------------------------------------------------------ Bazaar-Flips

    /** Buy Order setzen, mit Sell Offer weiterverkaufen (Spread-Flip). */
    public static List<FlipEntry> bazaarFlips(Map<String, BazaarProduct> bz, Map<String, ItemInfo> items, ModConfig cfg) {
        List<FlipEntry> out = new ArrayList<>();
        for (BazaarProduct p : bz.values()) {
            if (!p.tradeable() || p.minWeeklyVolume() < cfg.minWeeklyVolume) continue;
            double buy = p.instaSell() + 0.1;      // Buy Order knapp über höchster Order
            double sell = p.instaBuy() - 0.1;      // Sell Offer knapp unter niedrigstem Angebot
            double perItem = sell * cfg.taxFactor() - buy;
            if (perItem <= 0) continue;
            // Schutz vor Preisfallen: unrealistische Margen und dünne Order-Bücher aussortieren
            if (cfg.maxMarginPercent > 0 && perItem / buy * 100 > cfg.maxMarginPercent) continue;
            if (p.buyOrders() < cfg.minOrders || p.sellOrders() < cfg.minOrders) continue;
            double hourly = p.minWeeklyVolume() / 168.0;
            double amount = Math.floor(Math.min(Math.min(hourly, MAX_ORDER), budgetCap(cfg, buy)));
            if (amount < 1) continue;
            double profit = perItem * amount;
            if (profit < cfg.minProfit) continue;
            String n = name(p.id(), items);
            List<String> d = List.of(
                    "§7Buy Order bei: §f" + Fmt.coins(buy),
                    "§7Sell Offer bei: §f" + Fmt.coins(sell),
                    "§7Profit/Stk (nach Steuer): §a" + Fmt.coins(perItem),
                    "§7Marge: §f" + Fmt.pct(perItem / buy * 100),
                    "§7Volumen/h: §f" + Fmt.num(hourly) + " §8(min. aus Kauf/Verkauf)",
                    "§7Offene Orders: §f" + p.buyOrders() + " Buy §7/ §f" + p.sellOrders() + " Sell",
                    "§7Menge (1h Volumen, Budget): §f" + Fmt.num(amount),
                    "§7Kapital: §f" + Fmt.coins(buy * amount),
                    "§7Profit gesamt: §a" + Fmt.coins(profit),
                    "§8Hinweis: Orders können überboten werden.");
            String info = Fmt.coins(perItem) + "/Stk | " + Fmt.pct(perItem / buy * 100) + " | " + Fmt.num(hourly) + "/h";
            out.add(new FlipEntry(n, info, profit, buy * amount, profit, d, "bz " + n));
        }
        return out;
    }

    // ------------------------------------------------------------------ NPC-Flips

    /** Auf dem Bazaar kaufen, an einen NPC verkaufen. */
    public static List<FlipEntry> npcFlips(Map<String, BazaarProduct> bz, Map<String, ItemInfo> items, ModConfig cfg) {
        List<FlipEntry> out = new ArrayList<>();
        for (BazaarProduct p : bz.values()) {
            ItemInfo info = items.get(p.id());
            if (info == null || info.npcSellPrice() <= 0) continue;
            double buy = p.buyCost(cfg.useOrders);
            if (buy <= 0) continue;
            double perItem = info.npcSellPrice() - buy;
            if (perItem <= 0) continue;
            long weekly = cfg.useOrders ? p.sellVolumeWeek() : p.buyVolumeWeek();
            if (weekly < cfg.minWeeklyVolume) continue;
            double hourly = weekly / 168.0;
            double amount = Math.floor(Math.min(Math.min(hourly, MAX_ORDER), budgetCap(cfg, buy)));
            if (amount < 1) continue;
            double profit = perItem * amount;
            if (profit < cfg.minProfit) continue;
            List<String> d = List.of(
                    "§7Bazaar-Kauf: §f" + Fmt.coins(buy) + " §8(" + priceMode(cfg) + ")",
                    "§7NPC-Verkauf: §f" + Fmt.coins(info.npcSellPrice()),
                    "§7Profit/Stk: §a" + Fmt.coins(perItem),
                    "§7Volumen/h: §f" + Fmt.num(hourly),
                    "§7Menge: §f" + Fmt.num(amount) + " §7| Kapital: §f" + Fmt.coins(buy * amount),
                    "§7Profit gesamt: §a" + Fmt.coins(profit));
            String row = Fmt.coins(perItem) + "/Stk | NPC " + Fmt.coins(info.npcSellPrice()) + " | " + Fmt.num(hourly) + "/h";
            out.add(new FlipEntry(info.name(), row, profit, buy * amount, profit, d, "bz " + info.name()));
        }
        return out;
    }

    // ------------------------------------------------------------------ Auktionshaus

    /** Gebühren beim Verkauf im AH: Listing-Fee je nach Preis + 1 % Claim-Steuer über 1M. */
    public static double ahFees(double price) {
        double listing = price >= 100_000_000 ? 0.025 : price >= 10_000_000 ? 0.02 : 0.01;
        double claim = price > 1_000_000 ? 0.01 : 0;
        return price * (listing + claim);
    }

    /** Niedrigster BIN pro Item-Schlüssel (für Craft-Flips). */
    public static Map<String, Double> lowestBins(List<BinAuction> auctions) {
        Map<String, Double> out = new HashMap<>();
        for (BinAuction a : auctions) out.merge(a.key(), a.pricePerItem(), Math::min);
        return out;
    }

    /** Niedrigster BIN deutlich unter dem zweitniedrigsten = Snipe-Kandidat. */
    public static List<FlipEntry> auctionFlips(List<BinAuction> auctions, ModConfig cfg) {
        Map<String, List<BinAuction>> byKey = new HashMap<>();
        for (BinAuction a : auctions) byKey.computeIfAbsent(a.key(), k -> new ArrayList<>()).add(a);
        List<FlipEntry> out = new ArrayList<>();
        for (Map.Entry<String, List<BinAuction>> e : byKey.entrySet()) {
            List<BinAuction> list = e.getValue();
            if (list.size() < cfg.minAuctionCount) continue;
            list.sort(Comparator.comparingDouble(BinAuction::pricePerItem));
            BinAuction low = list.get(0);
            if (low.count() != 1) continue;
            double lowest = low.price();
            double second = list.get(1).pricePerItem();
            if (cfg.maxBudget > 0 && lowest > cfg.maxBudget) continue;
            double resale = second - 1;
            double profit = resale - ahFees(resale) - lowest;
            if (profit < cfg.minProfit) continue;
            // Median der günstigsten 5 als Plausibilitäts-Check gegen manipulierte Preise
            double median = list.get(Math.min(list.size() - 1, 2)).pricePerItem();
            String risk = second > median * 1.5 ? "§cHoch" : list.size() >= 20 ? "§aNiedrig" : "§eMittel";
            List<String> d = List.of(
                    "§7Schlüssel: §8" + e.getKey(),
                    "§7Niedrigster BIN: §f" + Fmt.coins(lowest),
                    "§7Zweitniedrigster BIN: §f" + Fmt.coins(second),
                    "§7Gebühren beim Weiterverkauf: §c" + Fmt.coins(ahFees(resale)),
                    "§7Profit: §a" + Fmt.coins(profit) + " §7(" + Fmt.pct(profit / lowest * 100) + ")",
                    "§7Aktive BINs: §f" + list.size() + " §7| Risiko: " + risk,
                    "§8Reforge, Enchants, Gems etc. werden nicht berücksichtigt.");
            String info = "BIN " + Fmt.coins(lowest) + " -> " + Fmt.coins(second) + " | " + list.size() + " BINs";
            double score = profit * Math.min(1.0, list.size() / 20.0);
            out.add(new FlipEntry(low.displayName(), info, profit, lowest, score, d, "viewauction " + low.uuid()));
        }
        return out;
    }

    // ------------------------------------------------------------------ Craft-/Forge-Flips

    public static List<FlipEntry> craftFlips(List<RecipeRepo.Recipe> recipes, Map<String, BazaarProduct> bz,
                                             Map<String, Double> bins, Map<String, ItemInfo> items, ModConfig cfg) {
        Map<String, FlipEntry> best = new HashMap<>();
        for (RecipeRepo.Recipe r : recipes) {
            double cost = 0;
            boolean ok = true;
            List<String> d = new ArrayList<>();
            d.add("§7Zutaten (Bazaar):");
            for (Map.Entry<String, Integer> in : r.inputs().entrySet()) {
                BazaarProduct p = bz.get(in.getKey());
                if (p == null || p.buyCost(cfg.useOrders) <= 0) { ok = false; break; }
                double c = p.buyCost(cfg.useOrders) * in.getValue();
                cost += c;
                d.add("§f " + in.getValue() + "x " + name(in.getKey(), items) + " §7= §c" + Fmt.coins(c));
            }
            if (!ok || cost <= 0) continue;
            if (cfg.maxBudget > 0 && cost > cfg.maxBudget) continue;

            double value;
            String where;
            BazaarProduct outP = bz.get(r.outputId());
            if (outP != null) {
                if (!outP.tradeable() || outP.minWeeklyVolume() < cfg.minWeeklyVolume) continue;
                value = outP.sellValue(cfg.useOrders) * r.outputCount() * cfg.taxFactor();
                where = "Bazaar";
            } else {
                Double bin = bins.get(r.outputId());
                if (bin == null) continue;
                double resale = bin - 1;
                value = (resale - ahFees(resale)) * r.outputCount();
                where = "AH (Lowest BIN)";
            }
            double profit = value - cost;
            if (profit < cfg.minProfit) continue;

            String n = name(r.outputId(), items);
            boolean forge = r.type() == RecipeRepo.Type.FORGE;
            d.add("§7Ergebnis: §f" + r.outputCount() + "x " + n + " §7-> §a" + Fmt.coins(value) + " §8(" + where + ", nach Gebühren)");
            d.add("§7Kosten: §c" + Fmt.coins(cost) + " §7| Profit: §a" + Fmt.coins(profit) + " §7(" + Fmt.pct(profit / cost * 100) + ")");
            double score = profit;
            String extra = "";
            if (forge && r.durationSeconds() > 0) {
                double hours = r.durationSeconds() / 3600.0;
                double perHour = profit / hours;
                d.add("§7Forge-Dauer: §f" + String.format(java.util.Locale.ROOT, "%.1fh", hours) + " §7| Profit/h: §a" + Fmt.coins(perHour));
                extra = " | " + Fmt.coins(perHour) + "/h";
            }
            d.add("§8Klick: Rezept anzeigen");
            String info = (forge ? "§6Forge§7 " : "§bCraft§7 ") + "Kosten " + Fmt.coins(cost) + " | " + Fmt.pct(profit / cost * 100) + extra;
            FlipEntry fe = new FlipEntry(n, info, profit, cost, score, d, "viewrecipe " + r.outputId());
            best.merge(r.type() + ":" + r.outputId(), fe, (a, b) -> a.profit() >= b.profit() ? a : b);
        }
        return new ArrayList<>(best.values());
    }
}
