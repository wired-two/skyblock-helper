package dev.skyblockhelper.gui;

import dev.skyblockhelper.SkyblockHelper;
import dev.skyblockhelper.calc.FlipEntry;
import dev.skyblockhelper.calc.Fmt;
import dev.skyblockhelper.config.ModConfig;
import dev.skyblockhelper.data.DataManager;
import dev.skyblockhelper.data.DataManager.Tab;
import dev.skyblockhelper.data.FusionRecipes;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;

/**
 * Hauptmenü: Tabs oben, darunter Suche/Sortierung und eine scrollbare Liste.
 * Hover = Details, Klick = /bz, /viewauction bzw. /viewrecipe (oder in die Zwischenablage).
 */
public class HelperScreen extends Screen {
    private enum Sort {
        BEST("Beste", Comparator.comparingDouble(FlipEntry::score).reversed()),
        PROFIT("Profit", Comparator.comparingDouble((FlipEntry e) -> Double.isNaN(e.profit()) ? -1e18 : e.profit()).reversed()),
        MARGIN("Marge", Comparator.comparingDouble(FlipEntry::marginPercent).reversed()),
        CHEAP("Billigste", Comparator.comparingDouble(FlipEntry::cost));

        final String label;
        final Comparator<FlipEntry> cmp;
        Sort(String label, Comparator<FlipEntry> cmp) { this.label = label; this.cmp = cmp; }
    }

    private static final int ROW_H = 24;
    private static final int C_PANEL = 0xE0101018;
    private static final int C_BORDER = 0xFFFFAA00;

    // Zustand bleibt zwischen dem Öffnen erhalten
    private static Tab lastTab = Tab.BAZAAR;
    private static boolean lastSettings = false;
    private static Sort sort = Sort.BEST;
    private static String search = "";

    private Tab tab;
    private boolean settings;
    private double scroll;
    private int px, py, pw, ph, listTop, listBottom;
    private List<FlipEntry> visible = List.of();
    private TextFieldWidget searchField;

    public HelperScreen(@Nullable Tab tab) {
        super(Text.literal("Skyblock Helper"));
        this.tab = tab != null ? tab : lastTab;
        this.settings = tab == null && lastSettings;
    }

    private ModConfig cfg() {
        return SkyblockHelper.CONFIG;
    }

    // ------------------------------------------------------------------ Aufbau

    @Override
    protected void init() {
        SkyblockHelper.DATA.refreshIfStale();
        pw = Math.min(width - 20, 460);
        ph = Math.min(height - 20, 320);
        px = (width - pw) / 2;
        py = (height - ph) / 2;

        // Tab-Leiste
        Tab[] tabs = Tab.values();
        int n = tabs.length + 1;
        int tw = (pw - 8 - (n - 1) * 2) / n;
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            ButtonWidget b = ButtonWidget.builder(Text.literal(t.label), btn -> switchTo(t, false))
                    .dimensions(px + 4 + i * (tw + 2), py + 18, tw, 18).build();
            b.active = settings || t != tab;
            addDrawableChild(b);
        }
        ButtonWidget sb = ButtonWidget.builder(Text.literal("Optionen"), btn -> switchTo(tab, true))
                .dimensions(px + 4 + tabs.length * (tw + 2), py + 18, tw, 18).build();
        sb.active = !settings;
        addDrawableChild(sb);

        if (settings) {
            initSettings();
            return;
        }

        // Werkzeugleiste: Suche, Sortierung, Preismodus
        int ty = py + 40;
        searchField = new TextFieldWidget(textRenderer, px + 4, ty, pw - 8 - 2 * 112, 16, Text.literal("Suche"));
        searchField.setPlaceholder(Text.literal("§7Suchen ..."));
        searchField.setText(search);
        searchField.setChangedListener(s -> { search = s; scroll = 0; });
        addDrawableChild(searchField);
        addDrawableChild(ButtonWidget.builder(Text.literal("Sort: " + sort.label), btn -> {
            sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
            btn.setMessage(Text.literal("Sort: " + sort.label));
            scroll = 0;
        }).dimensions(px + pw - 4 - 2 * 110 - 2, ty - 1, 110, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(cfg().useOrders ? "Preise: Orders" : "Preise: Insta"), btn -> {
            cfg().useOrders = !cfg().useOrders;
            changed(false);
            btn.setMessage(Text.literal(cfg().useOrders ? "Preise: Orders" : "Preise: Insta"));
        }).dimensions(px + pw - 4 - 110, ty - 1, 110, 18).build());

        listTop = ty + 22 + (tab == Tab.FUSION ? 12 : 0);
        listBottom = py + ph - 16;
    }

    private void switchTo(Tab t, boolean toSettings) {
        tab = t;
        settings = toSettings;
        lastTab = t;
        lastSettings = toSettings;
        scroll = 0;
        clearAndInit();
    }

    private void changed(boolean reschedule) {
        cfg().sanitize();
        cfg().save();
        if (reschedule) SkyblockHelper.DATA.reschedule();
        SkyblockHelper.DATA.recomputeAsync();
    }

    // ------------------------------------------------------------------ Einstellungen

    private int settingIndex;

    private void initSettings() {
        settingIndex = 0;
        settingRows.clear();
        ModConfig c = cfg();
        toggle("Preise", () -> c.useOrders, v -> c.useOrders = v, "Orders", "Insta", false);
        preset("Min. Profit", new double[]{0, 1e3, 1e4, 5e4, 1e5, 2.5e5, 5e5, 1e6, 5e6},
                () -> c.minProfit, v -> c.minProfit = v, Fmt::coins, false);
        preset("Max. Budget", new double[]{0, 1e6, 5e6, 1e7, 5e7, 1e8, 5e8, 1e9},
                () -> c.maxBudget, v -> c.maxBudget = v, v -> v <= 0 ? "unbegrenzt" : Fmt.coins(v), false);
        preset("Min. Volumen/Woche", new double[]{0, 1e3, 1e4, 5e4, 1e5, 5e5, 1e6, 5e6},
                () -> c.minWeeklyVolume, v -> c.minWeeklyVolume = (long) v, Fmt::coins, false);
        preset("Bazaar-Steuer", new double[]{1.25, 1.125, 1.0},
                () -> c.bazaarTaxPercent, v -> c.bazaarTaxPercent = v, v -> String.format(Locale.ROOT, "%.3f%%", v), false);
        preset("Bazaar-Scan alle", new double[]{10, 20, 30, 60, 120},
                () -> c.bazaarIntervalSeconds, v -> c.bazaarIntervalSeconds = (int) v, v -> v.intValue() + " s", true);
        preset("AH-Scan alle", new double[]{60, 90, 120, 180, 300, 600},
                () -> c.auctionIntervalSeconds, v -> c.auctionIntervalSeconds = (int) v, v -> v.intValue() + " s", true);
        preset("Min. BINs (AH)", new double[]{2, 3, 5, 10, 20},
                () -> c.minAuctionCount, v -> c.minAuctionCount = (int) v, v -> String.valueOf(v.intValue()), false);
        toggle("AH-Flips", () -> c.auctionFlipsEnabled, v -> c.auctionFlipsEnabled = v, "an", "aus", false);
        toggle("Craft/Forge-Flips", () -> c.craftFlipsEnabled, v -> c.craftFlipsEnabled = v, "an", "aus", false);
        toggle("HUD", () -> c.hudEnabled, v -> c.hudEnabled = v, "an", "aus", false);
        String[] tabNames = new String[Tab.values().length];
        for (Tab t : Tab.values()) tabNames[t.ordinal()] = t.label;
        cycle("HUD zeigt", tabNames, () -> c.hudTab, v -> c.hudTab = v);
        cycle("HUD-Position", new String[]{"Links oben", "Links Mitte", "Rechts oben", "Rechts Mitte"},
                () -> c.hudPosition, v -> c.hudPosition = v);
        preset("HUD-Zeilen", new double[]{1, 3, 5, 8, 10},
                () -> c.hudLines, v -> c.hudLines = (int) v, v -> String.valueOf(v.intValue()), false);
        toggle("Klick auf Eintrag", () -> c.clickRunsCommand, v -> c.clickRunsCommand = v,
                "Befehl ausführen", "In Zwischenablage", false);
        preset("Max. Marge", new double[]{0, 50, 100, 200, 500},
                () -> c.maxMarginPercent, v -> c.maxMarginPercent = v, v -> v <= 0 ? "unbegrenzt" : v.intValue() + " %", false);
        preset("Min. Orders", new double[]{0, 2, 5, 10, 25},
                () -> c.minOrders, v -> c.minOrders = (int) v, v -> String.valueOf(v.intValue()), false);
        preset("Min. Fusionen/Tag", new double[]{0, 1, 2, 5, 10, 25},
                () -> c.minFusionsPerDay, v -> c.minFusionsPerDay = v, v -> v <= 0 ? "egal" : String.valueOf(v.intValue()), false);
        preset("Marktanteil", new double[]{5, 10, 25, 50, 100},
                () -> c.marketSharePercent, v -> c.marketSharePercent = v, v -> v.intValue() + " %", false);
        toggle("Benachrichtigung", () -> c.notifyEnabled, v -> c.notifyEnabled = v, "an", "aus", false);
        preset("Melden ab Profit", new double[]{1e5, 2.5e5, 5e5, 1e6, 2.5e6, 5e6, 1e7, 5e7},
                () -> c.notifyMinProfit, v -> c.notifyMinProfit = v, Fmt::coins, false);
        toggle("Nur auf Hypixel", () -> c.onlyOnHypixel, v -> c.onlyOnHypixel = v, "ja", "nein", false);

        int y = py + ph - 24;
        int bw = (pw - 12) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("Fusion-Rezepte neu laden"), btn -> {
            SkyblockHelper.DATA.reloadFusions();
            btn.setMessage(Text.literal("Neu geladen: " + SkyblockHelper.DATA.fusionRecipeCount() + " Rezepte"));
        }).dimensions(px + 4, y, bw, 18).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Config-Ordner öffnen"),
                btn -> Util.getOperatingSystem().open(ModConfig.dir())).dimensions(px + 8 + bw, y, bw, 18).build());
        layoutSettings();
    }

    /** Eine Zeile in den Einstellungen: Beschriftung links, Button rechts. Scrollbar bei kleinen Fenstern. */
    private record SettingRow(String text, int labelX, int baseY, ButtonWidget button) {}
    private final List<SettingRow> settingRows = new ArrayList<>();
    private double settingsScroll;

    private int settingsTop() { return py + 42; }
    private int settingsBottom() { return py + ph - 40; }

    /** Position der nächsten Einstellung (2 Spalten): {buttonX, y, buttonW, labelX}. */
    private int[] nextSlot() {
        int col = settingIndex % 2, row = settingIndex / 2;
        settingIndex++;
        int colW = (pw - 12) / 2;
        int x = px + 4 + col * (colW + 4);
        int bw = Math.min(110, colW / 2);
        return new int[]{x + colW - bw, settingsTop() + 2 + row * 22, bw, x};
    }

    private void addSetting(String label, int[] slot, ButtonWidget button) {
        addDrawableChild(button);
        settingRows.add(new SettingRow(label, slot[3], slot[1], button));
    }

    private int settingsMaxScroll() {
        int rows = (settingRows.size() + 1) / 2;
        return Math.max(0, rows * 22 + 4 - (settingsBottom() - settingsTop()));
    }

    /** Verschiebt die Buttons entsprechend dem Scrollwert und blendet abgeschnittene aus. */
    private void layoutSettings() {
        settingsScroll = Math.max(0, Math.min(settingsScroll, settingsMaxScroll()));
        for (SettingRow r : settingRows) {
            int y = r.baseY() - (int) settingsScroll;
            r.button().setY(y);
            r.button().visible = y >= settingsTop() && y + 18 <= settingsBottom();
        }
    }

    private void toggle(String label, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set,
                        String on, String off, boolean reschedule) {
        int[] s = nextSlot();
        addSetting(label, s, ButtonWidget.builder(Text.literal(get.getAsBoolean() ? "§a" + on : "§c" + off), btn -> {
            set.accept(!get.getAsBoolean());
            changed(reschedule);
            btn.setMessage(Text.literal(get.getAsBoolean() ? "§a" + on : "§c" + off));
        }).dimensions(s[0], s[1], s[2], 18).build());
    }

    private void cycle(String label, String[] names, java.util.function.IntSupplier get, java.util.function.IntConsumer set) {
        int[] s = nextSlot();
        addSetting(label, s, ButtonWidget.builder(Text.literal(names[get.getAsInt()]), btn -> {
            set.accept((get.getAsInt() + 1) % names.length);
            changed(false);
            btn.setMessage(Text.literal(names[get.getAsInt()]));
        }).dimensions(s[0], s[1], s[2], 18).build());
    }

    private void preset(String label, double[] values, DoubleSupplier get, DoubleConsumer set,
                        Function<Double, String> fmt, boolean reschedule) {
        int[] s = nextSlot();
        addSetting(label, s, ButtonWidget.builder(Text.literal(fmt.apply(get.getAsDouble())), btn -> {
            double cur = get.getAsDouble();
            int idx = 0;
            for (int i = 0; i < values.length; i++) if (Math.abs(values[i] - cur) < 1e-9) idx = i;
            boolean back = hasShiftDown();
            idx = (idx + (back ? values.length - 1 : 1)) % values.length;
            set.accept(values[idx]);
            changed(reschedule);
            btn.setMessage(Text.literal(fmt.apply(get.getAsDouble())));
        }).dimensions(s[0], s[1], s[2], 18).build());
    }

    private static boolean hasShiftDown() {
        long win = net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle();
        return org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
                || org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        // Panel
        ctx.fill(px, py, px + pw, py + ph, C_PANEL);
        ctx.fill(px, py, px + pw, py + 1, C_BORDER);
        ctx.fill(px, py + ph - 1, px + pw, py + ph, C_BORDER);
        ctx.drawTextWithShadow(textRenderer, "§6§lSkyblock Helper", px + 6, py + 5, 0xFFFFFFFF);
        String status = statusLine();
        ctx.drawTextWithShadow(textRenderer, status, px + pw - 6 - textRenderer.getWidth(status), py + 5, 0xFFFFFFFF);

        if (settings) {
            layoutSettings();
            super.render(ctx, mouseX, mouseY, delta);
            drawSettingLabels(ctx);
            return;
        }

        super.render(ctx, mouseX, mouseY, delta);

        if (tab == Tab.FUSION) {
            DataManager d = SkyblockHelper.DATA;
            String hint;
            if (d.fusionShowsPriceList()) {
                hint = d.skyShardsError() != null ? "§c" + d.skyShardsError() + " §7- zeige Shard-Preise"
                        : "§7Lade Fusion-Daten von SkyShards ... (solange: Shard-Preise)";
            } else {
                hint = "§7Bestes Paar je Shard aus §f" + Fmt.num(d.skyShardsCount()) + " §7SkyShards-Fusionen"
                        + (d.fusionRecipeCount() > 0 ? " §7+ §f" + d.fusionRecipeCount() + " §7eigene" : "");
            }
            ctx.drawTextWithShadow(textRenderer, HudOverlay.trim(textRenderer, hint, pw - 12), px + 6, listTop - 11, 0xFFFFFFFF);
        }

        visible = filtered();
        int maxScroll = Math.max(0, visible.size() * ROW_H - (listBottom - listTop));
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        FlipEntry hovered = null;
        ctx.enableScissor(px + 2, listTop, px + pw - 2, listBottom);
        int first = (int) (scroll / ROW_H);
        for (int i = first; i < visible.size(); i++) {
            int y = listTop + i * ROW_H - (int) scroll;
            if (y > listBottom) break;
            FlipEntry e = visible.get(i);
            boolean hover = mouseX >= px + 4 && mouseX < px + pw - 10 && mouseY >= y && mouseY < y + ROW_H - 2
                    && mouseY >= listTop && mouseY < listBottom;
            if (hover) hovered = e;
            ctx.fill(px + 4, y, px + pw - 10, y + ROW_H - 2, hover ? 0x60FFFFFF : (i % 2 == 0 ? 0x30FFFFFF : 0x18FFFFFF));
            String rank = "§e" + (i + 1) + ".";
            ctx.drawTextWithShadow(textRenderer, rank, px + 7, y + 3, 0xFFFFFFFF);
            String profit = profitText(e);
            int pwid = textRenderer.getWidth(profit);
            ctx.drawTextWithShadow(textRenderer, HudOverlay.trim(textRenderer, "§f" + e.title(), pw - 50 - pwid),
                    px + 25, y + 3, 0xFFFFFFFF);
            ctx.drawTextWithShadow(textRenderer, profit, px + pw - 14 - pwid, y + 3, 0xFFFFFFFF);
            ctx.drawTextWithShadow(textRenderer, HudOverlay.trim(textRenderer, "§7" + e.info(), pw - 40),
                    px + 25, y + 13, 0xFFFFFFFF);
        }
        ctx.disableScissor();

        // Scrollbalken
        int listH = listBottom - listTop;
        if (maxScroll > 0) {
            int barH = Math.max(15, listH * listH / (visible.size() * ROW_H));
            int barY = listTop + (int) ((listH - barH) * (scroll / maxScroll));
            ctx.fill(px + pw - 7, listTop, px + pw - 4, listBottom, 0x40FFFFFF);
            ctx.fill(px + pw - 7, barY, px + pw - 4, barY + barH, 0xFFFFAA00);
        }

        if (visible.isEmpty()) {
            ctx.drawCenteredTextWithShadow(textRenderer, emptyText(), px + pw / 2, listTop + 20, 0xFFFFFFFF);
        }

        String footer = "§8" + visible.size() + " Einträge | Hover = Details | Klick = "
                + (cfg().clickRunsCommand ? "Befehl ausführen" : "Befehl kopieren") + " | Nur Anzeige, kein Auto-Kauf";
        ctx.drawTextWithShadow(textRenderer, HudOverlay.trim(textRenderer, footer, pw - 12), px + 6, py + ph - 12, 0xFFFFFFFF);

        if (hovered != null) {
            List<Text> lines = new ArrayList<>();
            lines.add(Text.literal("§6§l" + hovered.title()));
            for (String s : hovered.details()) lines.add(Text.literal(s));
            if (hovered.command() != null) {
                lines.add(Text.literal("§e" + (cfg().clickRunsCommand ? "Klick: " : "Klick kopiert: ") + "/" + hovered.command()));
            }
            ctx.drawTooltip(textRenderer, lines, mouseX, mouseY);
        }
    }

    private void drawSettingLabels(DrawContext ctx) {
        for (SettingRow r : settingRows) {
            if (!r.button().visible) continue;
            int maxW = r.button().getX() - r.labelX() - 6;
            ctx.drawTextWithShadow(textRenderer, HudOverlay.trim(textRenderer, "§f" + r.text(), maxW),
                    r.labelX() + 2, r.button().getY() + 5, 0xFFFFFFFF);
        }
        int max = settingsMaxScroll();
        if (max > 0) {
            int top = settingsTop(), bottom = settingsBottom(), h = bottom - top;
            int barH = Math.max(15, h * h / (h + max));
            int barY = top + (int) ((h - barH) * (settingsScroll / max));
            ctx.fill(px + pw - 4, top, px + pw - 2, bottom, 0x40FFFFFF);
            ctx.fill(px + pw - 4, barY, px + pw - 2, barY + barH, C_BORDER);
        }
        String hint = "§8Klick = nächster Wert | Shift+Klick = vorheriger" + (max > 0 ? " | Mausrad = scrollen" : "");
        ctx.drawTextWithShadow(textRenderer, HudOverlay.trim(textRenderer, hint, pw - 12), px + 6, py + ph - 35, 0xFFFFFFFF);
    }

    private String profitText(FlipEntry e) {
        if (Double.isNaN(e.profit())) return "§c? Preis fehlt";
        if (tab == Tab.FUSION && SkyblockHelper.DATA.fusionShowsPriceList()) return "§f" + Fmt.coins(e.profit());
        return (e.profit() >= 0 ? "§a+" : "§c") + Fmt.coins(e.profit());
    }

    private String emptyText() {
        DataManager d = SkyblockHelper.DATA;
        if (d.lastBazaar() == 0) {
            return d.error() != null ? "§c" + d.error() : "§7Lade Bazaar-Daten ...";
        }
        return switch (tab) {
            case AUCTION -> !cfg().auctionFlipsEnabled ? "§7AH-Flips sind in den Einstellungen aus."
                    : d.lastAuction() == 0 ? "§7Scanne Auktionshaus (kann ~30 s dauern) ..." : "§7Keine Flips mit diesen Filtern.";
            case FUSION -> "§7Keine profitablen Fusionen mit diesen Filtern (Min. Profit / Budget prüfen).";
            case CRAFT -> !cfg().craftFlipsEnabled ? "§7Craft-Flips sind in den Einstellungen aus."
                    : d.craftRecipeCount() == 0 ? (d.recipeError() != null ? "§c" + d.recipeError() : "§7Lade Rezepte ...")
                    : "§7Keine Flips mit diesen Filtern.";
            default -> search.isEmpty() ? "§7Keine Flips mit diesen Filtern (Min. Profit / Volumen prüfen)."
                    : "§7Keine Treffer für \"" + search + "\"";
        };
    }

    private String statusLine() {
        DataManager d = SkyblockHelper.DATA;
        if (d.error() != null && d.lastBazaar() == 0) return "§c" + d.error();
        String bz = d.lastBazaar() == 0 ? "§7Bazaar: -" : "§7Bazaar: §a" + ago(d.lastBazaar());
        String ah = d.lastAuction() == 0 ? "§7AH: -" : "§7AH: §a" + ago(d.lastAuction()) + " §8(" + Fmt.num(d.auctionCount()) + ")";
        return bz + " §8| " + ah + (d.error() != null ? " §c(!)" : "");
    }

    private static String ago(long t) {
        long s = (System.currentTimeMillis() - t) / 1000;
        return s < 60 ? s + "s" : (s / 60) + "m";
    }

    private List<FlipEntry> filtered() {
        List<FlipEntry> src = SkyblockHelper.DATA.results(tab);
        String q = search.trim().toLowerCase(Locale.ROOT);
        List<FlipEntry> out = new ArrayList<>(src.size());
        for (FlipEntry e : src) {
            if (q.isEmpty() || e.title().toLowerCase(Locale.ROOT).contains(q)) out.add(e);
        }
        boolean priceList = tab == Tab.FUSION && SkyblockHelper.DATA.fusionShowsPriceList();
        if (!priceList) out.sort(sort.cmp);
        return out;
    }

    // ------------------------------------------------------------------ Eingabe

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        if (settings || click.button() != 0) return false;
        double mx = click.x(), my = click.y();
        if (mx < px + 4 || mx >= px + pw - 10 || my < listTop || my >= listBottom) return false;
        int idx = (int) ((my - listTop + scroll) / ROW_H);
        if (idx < 0 || idx >= visible.size()) return false;
        FlipEntry e = visible.get(idx);
        if (e.command() == null || client == null) return true;
        if (cfg().clickRunsCommand && client.player != null) {
            client.player.networkHandler.sendChatCommand(e.command());
            close();
        } else {
            client.keyboard.setClipboard("/" + e.command());
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (settings) {
            settingsScroll -= verticalAmount * 22;
            layoutSettings();
        } else {
            scroll -= verticalAmount * ROW_H * 2;
        }
        return true;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
