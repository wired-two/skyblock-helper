package dev.skyblockhelper.gui;

import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.calc.Fmt;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.DataManager.Tab;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Meldet neu aufgetauchte Flips ab einem Mindestprofit im Chat (mit Ton).
 * Beim ersten Ergebnis eines Tabs wird nichts gemeldet, damit es beim Einloggen keine Nachrichtenflut gibt.
 */
public final class Notifier {
    private static final long COOLDOWN_MS = 15 * 60 * 1000L;
    private static final int MAX_PER_ROUND = 3;

    private final Set<Tab> seeded = EnumSet.noneOf(Tab.class);
    private final Map<Tab, Set<String>> present = new HashMap<>();
    private final Map<String, Long> lastNotified = new HashMap<>();

    /** Wird nach jeder Neuberechnung aufgerufen (Scanner-Thread). */
    public synchronized void onResults(Map<Tab, List<FlipEntry>> results, boolean fusionIsPriceList) {
        ModConfig cfg = SkyblockHelper.CONFIG;
        long now = System.currentTimeMillis();
        List<Object[]> fresh = new ArrayList<>();
        for (Map.Entry<Tab, List<FlipEntry>> e : results.entrySet()) {
            Tab tab = e.getKey();
            if (tab == Tab.FUSION && fusionIsPriceList) continue;
            Set<String> now_present = new HashSet<>();
            Set<String> before = present.getOrDefault(tab, Set.of());
            for (FlipEntry f : e.getValue()) {
                if (Double.isNaN(f.profit()) || f.profit() < cfg.notifyMinProfit) continue;
                String key = tab + ":" + f.title() + ":" + f.command();
                now_present.add(key);
                if (seeded.contains(tab) && !before.contains(key)
                        && now - lastNotified.getOrDefault(key, 0L) > COOLDOWN_MS) {
                    fresh.add(new Object[]{tab, f, key});
                }
            }
            present.put(tab, now_present);
            if (!e.getValue().isEmpty()) seeded.add(tab);
        }
        if (fresh.isEmpty() || !cfg.notifyEnabled) return;
        fresh.sort(Comparator.comparingDouble((Object[] o) -> ((FlipEntry) o[1]).profit()).reversed());
        List<Object[]> send = fresh.subList(0, Math.min(MAX_PER_ROUND, fresh.size()));
        for (Object[] o : send) lastNotified.put((String) o[2], now);
        List<Object[]> copy = new ArrayList<>(send);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> show(mc, copy));
    }

    private static void show(Minecraft mc, List<Object[]> entries) {
        if (mc.player == null) return;
        if (SkyblockHelper.CONFIG.onlyOnHypixel && !SkyblockHelper.isOnHypixel()) return;
        for (Object[] o : entries) {
            Tab tab = (Tab) o[0];
            FlipEntry f = (FlipEntry) o[1];
            MutableComponent hover = Component.literal("§6§l" + f.title());
            for (String line : f.details()) hover.append(Component.literal("\n" + line));
            Style style = Style.EMPTY.withHoverEvent(new HoverEvent.ShowText(hover));
            if (f.command() != null) style = style.withClickEvent(new ClickEvent.RunCommand("/" + f.command()));
            MutableComponent msg = Component.literal("§6[SB Helper] §eNeuer " + tab.label + "-Flip: §f" + f.title()
                    + " §a+" + Fmt.coins(f.profit()) + (f.command() != null ? " §7[Klick]" : "")).setStyle(style);
            mc.gui.hud.getChat().addClientSystemMessage(msg);
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.5f));
    }
}
