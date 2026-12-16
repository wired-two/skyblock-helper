package dev.skyblockhelper.calc;

import java.util.List;

/**
 * Ein Ergebnis-Eintrag fuer die Liste im GUI/HUD.
 *
 * @param title    Anzeigename
 * @param info     kurze Zusatzinfo (zweite Zeile)
 * @param profit   Gewinn in Coins (fuer die angegebene Menge)
 * @param cost     benoetigtes Kapital
 * @param score    Sortierwert fuer "Beste zuerst"
 * @param details  Tooltip-Zeilen
 * @param command  Befehl ohne "/" bei Klick (oder null)
 */
public record FlipEntry(String title, String info, double profit, double cost, double score,
                        List<String> details, String command) {

    public double marginPercent() {
        return cost > 0 ? profit / cost * 100.0 : 0;
    }
}
