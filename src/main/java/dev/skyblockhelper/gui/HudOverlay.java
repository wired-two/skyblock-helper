package dev.skyblockhelper.gui;

import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.calc.Fmt;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.DataManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;

import java.util.ArrayList;
import java.util.List;

/** Kleine Box mit den Top-Eintraegen eines Tabs. */
public class HudOverlay implements HudElement {

    @Override
    public void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig cfg = SkyblockHelper.CONFIG;
        if (!cfg.hudEnabled || mc.options.hudHidden || mc.player == null) return;
        if (cfg.onlyOnHypixel && !SkyblockHelper.isOnHypixel()) return;

        DataManager.Tab tab = DataManager.Tab.values()[cfg.hudTab];
        List<FlipEntry> entries = SkyblockHelper.DATA.results(tab);
        TextRenderer tr = mc.textRenderer;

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
            w = Math.max(w, tr.getWidth(left.get(i)) + (right.get(i).isEmpty() ? 0 : 8 + tr.getWidth(right.get(i))));
        }
        int h = left.size() * 10 + 4;
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        int x = cfg.hudPosition >= 2 ? sw - w - 8 : 4;
        int y = cfg.hudPosition % 2 == 0 ? 4 : sh / 2 - h / 2;

        ctx.fill(x - 2, y - 2, x + w + 4, y + h, 0x90000000);
        ctx.fill(x - 2, y - 2, x + w + 4, y - 1, 0xFFFFAA00);
        for (int i = 0; i < left.size(); i++) {
            int ly = y + 1 + i * 10;
            ctx.drawTextWithShadow(tr, left.get(i), x + 1, ly, 0xFFFFFFFF);
            String r = right.get(i);
            if (!r.isEmpty()) ctx.drawTextWithShadow(tr, r, x + w + 1 - tr.getWidth(r), ly, 0xFFFFFFFF);
        }
    }

    static String trim(TextRenderer tr, String s, int maxWidth) {
        if (tr.getWidth(s) <= maxWidth) return s;
        return tr.trimToWidth(s, maxWidth - tr.getWidth("..")) + "..";
    }
}
