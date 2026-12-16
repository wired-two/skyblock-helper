# Skyblock Helper

Fabric-Mod für **Minecraft 1.21.11** und Hypixel Skyblock. Er scannt Bazaar und Auktionshaus in kurzen Abständen
und zeigt dir die profitabelsten Möglichkeiten in einem übersichtlichen Menü im Spiel:

| Tab | Was er zeigt |
|---|---|
| **Fusion** | Profit deiner Shard-Fusion-Rezepte (Kosten der Zutaten gegen den Wert des Ergebnisses, nach Steuer). Ohne Rezepte siehst du eine Preisliste aller Shards. |
| **Bazaar** | Spread-Flips: Buy Order setzen und mit einem Sell Offer weiterverkaufen. |
| **Craft** | Craft- und Forge-Rezepte, deren Zutaten im Bazaar billiger sind als das Ergebnis (Bazaar oder Lowest BIN). Bei Forge-Rezepten auch Profit pro Stunde. |
| **NPC** | Items, die du im Bazaar kaufen und teurer an einen NPC verkaufen kannst. |
| **AH** | BIN-Snipes: niedrigster BIN deutlich unter dem zweitniedrigsten, nach Abzug der AH-Gebühren. |

> Der Mod **zeigt nur an** und kauft oder verkauft nichts selbst. Ein Klick auf einen Eintrag führt höchstens
> `/bz <Item>`, `/viewauction <id>` oder `/viewrecipe <id>` aus (oder kopiert den Befehl, falls du das in den
> Optionen einstellst). So bleibt er innerhalb der Hypixel-Regeln für erlaubte Mods.

![Bazaar](docs/bazaar.png)

## Installation

1. [Fabric Loader](https://fabricmc.net/use/) für 1.21.11 und die [Fabric API](https://modrinth.com/mod/fabric-api) installieren.
2. `skyblock-helper-1.0.0.jar` (siehe unten unter *Bauen*) in den `mods`-Ordner legen.
3. Spiel starten und auf Hypixel gehen.

## Bedienung

| Eingabe | Aktion |
|---|---|
| Taste **B** (änderbar unter Steuerung) | Menü öffnen |
| `/sbh` | Menü öffnen |
| `/sbh fusion` · `bazaar` · `craft` · `npc` · `ah` | Menü direkt im Tab öffnen |
| `/sbh reload` | `shard_fusions.json` neu laden |
| `/sbh hud` | HUD an/aus |
| `/sbh help` | Hilfe im Chat |

Im Menü gilt:
- **Maus über einem Eintrag** zeigt alle Details (Preise, Menge, Kapital, Volumen, Risiko).
- **Klick** öffnet das Item im Bazaar bzw. die Auktion.
- **Suche** filtert nach Namen, **Sort** wechselt zwischen *Beste*, *Profit*, *Marge* und *Billigste*.
- **Preise: Orders/Insta** schaltet zwischen Buy-Order/Sell-Offer-Preisen (günstiger, mit Wartezeit) und Insta-Preisen um.

Das **HUD** zeigt dauerhaft die Top-Einträge eines Tabs (unter *Optionen* einstellbar: welcher Tab, Position, Anzahl Zeilen).

![Optionen](docs/optionen.png)

## Shard-Fusion-Rezepte eintragen

Hypixel stellt die Fusion-Rezepte nicht über die API bereit. Du trägst sie deshalb einmal selbst ein, z.B. aus dem
Forum-Thread. Die Datei liegt nach dem ersten Start unter:

```
.minecraft/config/skyblockhelper/shard_fusions.json
```

(*Optionen → Config-Ordner öffnen* bringt dich direkt dorthin.)

Aufbau (die Shards im Beispiel sind nur Platzhalter, **kein echtes Rezept**):

```json
{
  "recipes": [
    {
      "name": "Beispiel-Fusion",
      "inputs":  [ { "id": "SHARD_GRIFFIN", "amount": 5 }, { "id": "Bal", "amount": 5 } ],
      "outputs": [ { "id": "SHARD_TIAMAT", "amount": 1 } ],
      "source": "https://hypixel.net/threads/...",
      "enabled": true
    }
  ]
}
```

- `id` darf die Bazaar-ID (`SHARD_BAL`) oder einfach der Shard-Name (`Bal` bzw. `Bal Shard`) sein.
  Die IDs siehst du auch im Fusion-Tab, wenn du mit der Maus über einen Shard fährst.
- `amount` ist die benötigte bzw. erhaltene Menge.
- Mehrere Ergebnisse (`outputs`) sind möglich, etwa wenn eine Fusion mehrere Shards liefert.
- Nach dem Speichern `/sbh reload` ausführen. Das mitgelieferte Beispiel ist deaktiviert (`"enabled": false`) und dient nur als Vorlage.

Rezepte mit fehlendem Bazaar-Preis erscheinen rot mit „Preis fehlt“, so fallen Tippfehler sofort auf.

## Wie gerechnet wird

- **Bazaar-Steuer**: 1,25 % auf Verkäufe (einstellbar auf 1,125 / 1,0 % für das Bazaar-Flipper-Upgrade).
- **Orders-Modus**: Einkauf zu *höchste Buy Order + 0,1*, Verkauf zu *niedrigstes Sell Offer − 0,1*.
- **Menge** bei Bazaar- und NPC-Flips: Handelsvolumen einer Stunde (aus dem Wochenvolumen), begrenzt durch das Budget
  und das Order-Limit von 71.680. Der angezeigte Profit gilt für diese Menge.
- **AH-Gebühren**: 1 % (< 10M), 2 % (< 100M), 2,5 % (≥ 100M) Listing-Gebühr plus 1 % Claim-Steuer über 1M.
- **AH-Gruppierung**: gleiche Item-ID, Sterne, Recomb, Shiny, Skin, Ability-Scrolls. Pets nach Typ, Seltenheit, Lvl 100,
  Skin und Held Item; Bücher nach Enchant und Stufe. Reforges, Enchants auf Waffen, Gems und Attribute werden **nicht**
  berücksichtigt, prüf solche Flips deshalb vor dem Kauf. Die Risiko-Anzeige im Tooltip hilft dabei.
- **Craft/Forge-Rezepte** kommen aus dem öffentlichen
  [NotEnoughUpdates-REPO](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO). Es wird einmal am Tag als ZIP
  heruntergeladen und unter `config/skyblockhelper/neu-repo.zip` zwischengespeichert.

## Optionen

Alle Optionen lassen sich im Menü unter **Optionen** ändern (Klick = nächster Wert, Shift+Klick = vorheriger)
und werden in `config/skyblockhelper/config.json` gespeichert:

| Option | Standard | Bedeutung |
|---|---|---|
| Preise | Orders | Orders oder Insta-Buy/-Sell |
| Min. Profit | 10k | kleinere Flips ausblenden |
| Max. Budget | unbegrenzt | maximales Kapital pro Flip |
| Min. Volumen/Woche | 50k | illiquide Bazaar-Items ausblenden |
| Bazaar-Scan alle | 20 s | Scan-Intervall Bazaar |
| AH-Scan alle | 90 s | Scan-Intervall Auktionshaus (lädt alle ~50 Seiten) |
| Min. BINs (AH) | 5 | so viele Vergleichsangebote braucht ein AH-Flip mindestens |
| Nur auf Hypixel | ja | Scans und HUD nur auf Hypixel (spart Datenvolumen) |

## Bauen

Voraussetzung ist Java 21.

```bash
./gradlew build            # Jar liegt danach in build/libs/
./gradlew test             # Unit-Tests der Rechner
./gradlew test -Dlive=true # zusätzlich Live-Test gegen die Hypixel-API
./gradlew runClient        # Testclient starten
```

## Datenquellen

Alles kommt aus öffentlichen Endpunkten, ein API-Key ist nicht nötig:
- `api.hypixel.net/v2/skyblock/bazaar` für Bazaar-Preise und -Volumen
- `api.hypixel.net/v2/skyblock/auctions` für alle aktiven Auktionen
- `api.hypixel.net/v2/resources/skyblock/items` für Item-Namen und NPC-Verkaufspreise
- NotEnoughUpdates-REPO (GitHub) für Craft- und Forge-Rezepte
