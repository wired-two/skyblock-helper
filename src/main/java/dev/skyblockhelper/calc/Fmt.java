package dev.skyblockhelper.calc;

import java.util.Locale;

/** Zahlenformatierung: 1.2k, 3.4M, 1.1B */
public final class Fmt {
    private Fmt() {}

    public static String coins(double v) {
        double a = Math.abs(v);
        String s;
        if (a >= 1e9) s = String.format(Locale.ROOT, "%.2fB", a / 1e9);
        else if (a >= 1e6) s = String.format(Locale.ROOT, "%.2fM", a / 1e6);
        else if (a >= 1e3) s = String.format(Locale.ROOT, "%.1fk", a / 1e3);
        else s = String.format(Locale.ROOT, "%.1f", a);
        return (v < 0 ? "-" : "") + s;
    }

    /** Mengen: unter 1000 als ganze Zahl, darueber kompakt (1.2k, 3.4M). */
    public static String amount(double v) {
        return Math.abs(v) < 1000 ? String.valueOf(Math.round(v)) : coins(v);
    }

    public static String num(double v) {
        return String.format(Locale.GERMANY, "%,.0f", v);
    }

    public static String pct(double v) {
        return String.format(Locale.ROOT, "%.1f%%", v);
    }
}
