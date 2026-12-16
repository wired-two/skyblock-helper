package dev.skyblockhelper.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skyblockhelper.SkyblockHelper;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Alle Einstellungen des Mods. Wird als config/skyblockhelper/config.json gespeichert. */
public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // --- Scan-Intervalle ---
    /** Sekunden zwischen Bazaar-Scans (Hypixel aktualisiert die API ca. alle 10-20 s). */
    public int bazaarIntervalSeconds = 20;
    /** Sekunden zwischen Auktionshaus-Scans (lädt alle AH-Seiten, daher länger). */
    public int auctionIntervalSeconds = 90;
    /** Stunden, nach denen die Craft-Rezepte (NEU-Repo) neu geladen werden. */
    public int recipeRefreshHours = 24;

    // --- Features ---
    public boolean auctionFlipsEnabled = true;
    public boolean craftFlipsEnabled = true;

    // --- Berechnung ---
    /** Bazaar-Steuer in Prozent beim Verkaufen (1.25 % Standard, weniger mit Bazaar Flipper Upgrade). */
    public double bazaarTaxPercent = 1.25;
    /** true = mit Buy Orders/Sell Offers rechnen (günstiger, aber Wartezeit); false = Insta-Buy/-Sell. */
    public boolean useOrders = true;
    /** Mindestgewinn pro Eintrag in Coins. */
    public double minProfit = 10_000;
    /** Maximales Kapital pro Flip in Coins (0 = unbegrenzt). */
    public double maxBudget = 0;
    /** Mindest-Handelsvolumen pro Woche (Bazaar) damit ein Item angezeigt wird. */
    public long minWeeklyVolume = 50_000;
    /** Höchste glaubwürdige Marge bei Bazaar-Flips in Prozent (0 = kein Limit). Höhere Margen sind meist Preisfallen. */
    public double maxMarginPercent = 100;
    /** Mindestanzahl offener Buy Orders und Sell Offers, damit ein Bazaar-Flip angezeigt wird. */
    public int minOrders = 5;

    // --- Shard-Fusion ---
    /** Mindestens so viele Fusionen pro Tag müssen sich absetzen lassen (Volumen von Zutaten und Ergebnis). */
    public double minFusionsPerDay = 1;
    /** Welchen Anteil des Marktvolumens du realistisch bekommst (andere Spieler handeln mit). */
    public double marketSharePercent = 10;

    // --- Benachrichtigungen ---
    public boolean notifyEnabled = true;
    /** Ab diesem Profit gibt es eine Chat-Nachricht mit Ton. */
    public double notifyMinProfit = 1_000_000;

    /** Mindestanzahl BIN-Auktionen eines Items, damit ein AH-Flip als verlässlich gilt. */
    public int minAuctionCount = 5;

    // --- Interface ---
    public boolean hudEnabled = true;
    /** 0 = links oben, 1 = links Mitte, 2 = rechts oben, 3 = rechts Mitte */
    public int hudPosition = 0;
    /** HUD und Scans nur auf Hypixel (spart Datenvolumen im Singleplayer/auf anderen Servern). */
    public boolean onlyOnHypixel = true;
    public int hudLines = 3;
    /** Welcher Tab im HUD angezeigt wird (0 = Fusions, 1 = Bazaar, 2 = Craft, 3 = NPC, 4 = AH). */
    public int hudTab = 1;
    /** Klick auf einen Eintrag führt /bz bzw. /viewauction aus (manuell, kein Auto-Kauf). */
    public boolean clickRunsCommand = true;

    // ------------------------------------------------------------------

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("skyblockhelper");
    }

    private static Path file() {
        return dir().resolve("config.json");
    }

    public static ModConfig load() {
        try {
            Files.createDirectories(dir());
            if (Files.exists(file())) {
                try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                    ModConfig cfg = GSON.fromJson(r, ModConfig.class);
                    if (cfg != null) {
                        cfg.sanitize();
                        cfg.save();
                        return cfg;
                    }
                }
            }
        } catch (Exception e) {
            SkyblockHelper.LOGGER.error("Config konnte nicht geladen werden, nutze Standardwerte", e);
        }
        ModConfig cfg = new ModConfig();
        cfg.save();
        return cfg;
    }

    public void sanitize() {
        bazaarIntervalSeconds = Math.max(10, bazaarIntervalSeconds);
        auctionIntervalSeconds = Math.max(60, auctionIntervalSeconds);
        recipeRefreshHours = Math.max(1, recipeRefreshHours);
        hudLines = Math.max(1, Math.min(10, hudLines));
        hudTab = Math.max(0, Math.min(4, hudTab));
        hudPosition = Math.max(0, Math.min(3, hudPosition));
        bazaarTaxPercent = Math.max(0, Math.min(10, bazaarTaxPercent));
        minAuctionCount = Math.max(2, minAuctionCount);
        maxMarginPercent = Math.max(0, maxMarginPercent);
        minOrders = Math.max(0, minOrders);
        minFusionsPerDay = Math.max(0, minFusionsPerDay);
        marketSharePercent = Math.max(1, Math.min(100, marketSharePercent));
        notifyMinProfit = Math.max(0, notifyMinProfit);
    }

    public void save() {
        try {
            Files.createDirectories(dir());
            try (Writer w = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (Exception e) {
            SkyblockHelper.LOGGER.error("Config konnte nicht gespeichert werden", e);
        }
    }

    public double taxFactor() {
        return 1.0 - bazaarTaxPercent / 100.0;
    }
}
