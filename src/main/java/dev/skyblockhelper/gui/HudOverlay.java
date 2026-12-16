package dev.skyblockhelper.gui;

import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.calc.Fmt;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.DataManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.DeltaTracker;

import java.util.ArrayList;
import java.util.List;

/** Kleine Box mit den Top-Einträgen eines Tabs. */
public class HudOverlay implements HudElement {

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, DeltaTracker tickCounter) {
        Minecraft mc = Minecraft.getInstance();
        ModConfig cfg = SkyblockHelper.CONFIG;
        if (!cfg.hudEnabled || mc.gui.hud.isHidden() || mc.player == null) return;
        if (cfg.onlyOnHypixel && !SkyblockHelper.isOnHypixel()) return;

        DataManager.Tab tab = DataManager.Tab.values()[cfg.hudTab];
        List<FlipEntry> entries = SkyblockHelper.DATA.results(tab);
        Font tr = mc.font;

        List<String> left = new ArrayList<>();
        List<String> right = new ArrayList<>();
        left.add("§6§lSB Helper §7- " + tab.label);
        right.add("");
        if (entries.isEmpty()) {
            left.add("§7Noch keine Daten ...");
            right.add("");
        } else {
            boolean priceList = tab == DataManager.Tab.FUSION && SkyblockHelper.DATA.fusionShowsPriceList();
            for (int i = 0; i < Math.min(cfg.hudLines, entries.size()); i++) {
                FlipEntry e = entries.get(i);
                left.add("§e" + (i + 1) + ". §f" + trim(tr, e.title(), 130));
                right.add(Double.isNaN(e.profit()) ? "§c?" : priceList ? "§f" + Fmt.coins(e.profit())
                        : (e.profit() >= 0 ? "§a+" : "§c") + Fmt.coins(e.profit()));
            }
        }

        int w = 0;
        for (int i = 0; i < left.size(); i++) {
            w = Math.max(w, tr.width(left.get(i)) + (right.get(i).isEmpty() ? 0 : 8 + tr.width(right.get(i))));
        }
        int h = left.size() * 10 + 4;
        int sw = ctx.guiWidth(), sh = ctx.guiHeight();
        int x = cfg.hudPosition >= 2 ? sw - w - 8 : 4;
        int y = cfg.hudPosition % 2 == 0 ? 4 : sh / 2 - h / 2;

        ctx.fill(x - 2, y - 2, x + w + 4, y + h, 0x90000000);
        ctx.fill(x - 2, y - 2, x + w + 4, y - 1, 0xFFFFAA00);
        for (int i = 0; i < left.size(); i++) {
            int ly = y + 1 + i * 10;
            ctx.text(tr, left.get(i), x + 1, ly, 0xFFFFFFFF);
            String r = right.get(i);
            if (!r.isEmpty()) ctx.text(tr, r, x + w + 1 - tr.width(r), ly, 0xFFFFFFFF);
        }
    }

    static String trim(Font tr, String s, int maxWidth) {
        if (tr.width(s) <= maxWidth) return s;
        return tr.plainSubstrByWidth(s, maxWidth - tr.width("..")) + "..";
    }
}
