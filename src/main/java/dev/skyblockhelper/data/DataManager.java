package dev.skyblockhelper.data;

import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.calc.Calculators;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.config.ModConfig;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Scannt Bazaar und Auktionshaus in Intervallen im Hintergrund und berechnet daraus alle Listen.
 * Die GUI liest nur die fertigen (unveränderlichen) Ergebnis-Listen.
 */
public final class DataManager {
    public enum Tab {
        FUSION("Fusion"), BAZAAR("Bazaar"), CRAFT("Craft"), NPC("NPC"), AUCTION("AH");

        public final String label;
        Tab(String label) { this.label = label; }
    }

    private final ModConfig cfg;
    private final dev.skyblockhelper.gui.Notifier notifier = new dev.skyblockhelper.gui.Notifier();
    private final ScheduledExecutorService exec = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "SkyblockHelper-Scanner");
        t.setDaemon(true);
        return t;
    });
    private ScheduledFuture<?> bazaarTask, auctionTask;

    private volatile Map<String, BazaarProduct> bazaar = Map.of();
    private volatile Map<String, ItemInfo> items = Map.of();
    private volatile List<BinAuction> auctions = List.of();
    private volatile Map<String, Double> lowestBins = Map.of();
    private volatile List<RecipeRepo.Recipe> craftRecipes = List.of();
    private volatile List<FusionRecipes.Recipe> fusionRecipes = List.of();
    private volatile List<SkyShardsData.Fusion> skyShards = List.of();
    private volatile String skyShardsError;
    private volatile Map<Tab, List<FlipEntry>> results = new EnumMap<>(Tab.class);

    private volatile long lastBazaar, lastAuction;
    private final java.util.concurrent.atomic.AtomicBoolean ahRunning = new java.util.concurrent.atomic.AtomicBoolean();
    private volatile String bazaarError, auctionError, recipeError;
    private volatile boolean fusionShowsPriceList = true;

    private final java.util.function.BooleanSupplier active;

    public DataManager(ModConfig cfg, java.util.function.BooleanSupplier active) {
        this.cfg = cfg;
        this.active = active;
    }

    /** Sofort scannen, wenn die Daten älter als das Intervall sind (z.B. beim Öffnen des Menüs). */
    public void refreshIfStale() {
        long now = System.currentTimeMillis();
        if (now - lastBazaar > cfg.bazaarIntervalSeconds * 1000L) exec.execute(this::refreshBazaar);
        if (now - lastAuction > cfg.auctionIntervalSeconds * 1000L) exec.execute(this::refreshAuctions);
    }

    public void start() {
        fusionRecipes = FusionRecipes.load();
        exec.execute(this::refreshItems);
        exec.scheduleAtFixedRate(this::refreshItems, 6, 6, TimeUnit.HOURS);
        exec.execute(this::refreshSkyShards);
        exec.scheduleAtFixedRate(this::refreshSkyShards, 6, 6, TimeUnit.HOURS);
        exec.execute(this::refreshRecipes);
        exec.scheduleAtFixedRate(this::refreshRecipes, cfg.recipeRefreshHours, cfg.recipeRefreshHours, TimeUnit.HOURS);
        reschedule();
    }

    /** Startet die Scan-Timer neu (nach Änderung der Intervalle). */
    public synchronized void reschedule() {
        if (bazaarTask != null) bazaarTask.cancel(false);
        if (auctionTask != null) auctionTask.cancel(false);
        bazaarTask = exec.scheduleWithFixedDelay(this::refreshBazaar, 1, cfg.bazaarIntervalSeconds, TimeUnit.SECONDS);
        auctionTask = exec.scheduleWithFixedDelay(this::refreshAuctions, 5, cfg.auctionIntervalSeconds, TimeUnit.SECONDS);
    }

    public void reloadFusions() {
        fusionRecipes = FusionRecipes.load();
        exec.execute(this::recompute);
    }

    public void recomputeAsync() {
        exec.execute(this::recompute);
    }

    private void refreshItems() {
        try {
            items = HypixelApi.fetchItems();
            recompute();
        } catch (Exception e) {
            SkyblockHelper.LOGGER.warn("Item-Daten konnten nicht geladen werden: {}", e.toString());
        }
    }

    private void refreshSkyShards() {
        try {
            skyShards = SkyShardsData.load(dev.skyblockhelper.config.ModConfig.dir(), 6);
            skyShardsError = null;
            SkyblockHelper.LOGGER.info("{} Shard-Fusionen von SkyShards geladen", skyShards.size());
            recompute();
        } catch (Exception e) {
            skyShardsError = "SkyShards: " + e.getMessage();
            SkyblockHelper.LOGGER.warn("SkyShards-Daten konnten nicht geladen werden (neuer Versuch in 10 min): {}", e.toString());
            exec.schedule(this::refreshSkyShards, 10, TimeUnit.MINUTES);
        }
    }

    private void refreshRecipes() {
        if (!cfg.craftFlipsEnabled) return;
        try {
            craftRecipes = RecipeRepo.load(cfg.recipeRefreshHours);
            recipeError = null;
            recompute();
        } catch (Exception e) {
            recipeError = "Rezepte: " + e.getMessage();
            SkyblockHelper.LOGGER.warn("Rezepte konnten nicht geladen werden (neuer Versuch in 10 min): {}", e.toString());
            exec.schedule(this::refreshRecipes, 10, TimeUnit.MINUTES);
        }
    }

    private void refreshBazaar() {
        if (!active.getAsBoolean()) return;
        try {
            bazaar = HypixelApi.fetchBazaar();
            lastBazaar = System.currentTimeMillis();
            bazaarError = null;
            recompute();
        } catch (Exception e) {
            bazaarError = "Bazaar: " + e.getMessage();
            SkyblockHelper.LOGGER.warn("Bazaar-Scan fehlgeschlagen: {}", e.toString());
        }
    }

    private void refreshAuctions() {
        if (!active.getAsBoolean()) return;
        if (!cfg.auctionFlipsEnabled && !cfg.craftFlipsEnabled) return;
        if (!ahRunning.compareAndSet(false, true)) return; // läuft schon
        try {
            List<BinAuction> list = HypixelApi.fetchBinAuctions();
            auctions = list;
            lowestBins = Calculators.lowestBins(list);
            lastAuction = System.currentTimeMillis();
            auctionError = null;
            recompute();
        } catch (Exception e) {
            auctionError = "AH: " + e.getMessage();
            SkyblockHelper.LOGGER.warn("AH-Scan fehlgeschlagen: {}", e.toString());
        } finally {
            ahRunning.set(false);
        }
    }

    private synchronized void recompute() {
        try {
            Map<String, BazaarProduct> bz = bazaar;
            Map<String, ItemInfo> it = items;
            Map<Tab, List<FlipEntry>> r = new EnumMap<>(Tab.class);
            if (bz.isEmpty()) {
                results = r;
                return;
            }
            List<FlipEntry> fusion = new java.util.ArrayList<>(Calculators.fusions(fusionRecipes, bz, it, cfg));
            fusion.addAll(Calculators.skyShardsFusions(skyShards, bz, cfg));
            fusionShowsPriceList = fusion.isEmpty() && skyShards.isEmpty();
            r.put(Tab.FUSION, fusionShowsPriceList ? Calculators.shardPrices(bz, it, cfg) : sorted(fusion));
            r.put(Tab.BAZAAR, sorted(Calculators.bazaarFlips(bz, it, cfg)));
            r.put(Tab.NPC, sorted(Calculators.npcFlips(bz, it, cfg)));
            r.put(Tab.CRAFT, cfg.craftFlipsEnabled
                    ? sorted(Calculators.craftFlips(craftRecipes, bz, lowestBins, it, cfg)) : List.of());
            r.put(Tab.AUCTION, cfg.auctionFlipsEnabled ? sorted(Calculators.auctionFlips(auctions, cfg)) : List.of());
            results = r;
            notifier.onResults(r, fusionShowsPriceList);
        } catch (Exception e) {
            SkyblockHelper.LOGGER.error("Berechnung fehlgeschlagen", e);
        }
    }

    private static List<FlipEntry> sorted(List<FlipEntry> in) {
        in.sort(Comparator.comparingDouble(FlipEntry::score).reversed());
        return List.copyOf(in);
    }

    // ------------------------------------------------------------------ Getter für GUI

    public List<FlipEntry> results(Tab tab) {
        return results.getOrDefault(tab, List.of());
    }

    public boolean fusionShowsPriceList() {
        return fusionShowsPriceList;
    }

    public int fusionRecipeCount() {
        return fusionRecipes.size();
    }

    public int skyShardsCount() {
        return skyShards.size();
    }

    public String skyShardsError() {
        return skyShardsError;
    }

    public int craftRecipeCount() {
        return craftRecipes.size();
    }

    public long lastBazaar() { return lastBazaar; }
    public long lastAuction() { return lastAuction; }
    public int auctionCount() { return auctions.size(); }
    public int bazaarCount() { return bazaar.size(); }

    public String recipeError() {
        return recipeError;
    }

    public String error() {
        if (bazaarError != null) return bazaarError;
        if (auctionError != null) return auctionError;
        if (skyShardsError != null) return skyShardsError;
        return recipeError;
    }
}
