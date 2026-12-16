# Skyblock Helper

Fabric-Mod für **Minecraft 26.2** und Hypixel Skyblock. Er scannt Bazaar und Auktionshaus in kurzen Abständen
und zeigt dir die profitabelsten Möglichkeiten in einem übersichtlichen Menü im Spiel:

| Tab | Was er zeigt |
|---|---|
| **Fusion** | Profitabelste Shard-Fusionen, automatisch aus allen ~130.000 Fusionen von [SkyShards](https://skyshards.com) berechnet: pro Ergebnis-Shard das profitabelste Input-Paar. |
| **Bazaar** | Spread-Flips: Buy Order setzen und mit einem Sell Offer weiterverkaufen. |
| **Craft** | Craft- und Forge-Rezepte, deren Zutaten im Bazaar billiger sind als das Ergebnis (Bazaar oder Lowest BIN). Bei Forge-Rezepten auch Profit pro Stunde. |
| **NPC** | Items, die du im Bazaar kaufen und teurer an einen NPC verkaufen kannst. |
| **AH** | BIN-Snipes: niedrigster BIN deutlich unter dem zweitniedrigsten, nach Abzug der AH-Gebühren. |

> Der Mod **zeigt nur an** und kauft oder verkauft nichts selbst. Ein Klick auf einen Eintrag führt höchstens
> `/bz <Item>`, `/viewauction <id>` oder `/viewrecipe <id>` aus (oder kopiert den Befehl, falls du das in den
> Optionen einstellst). So bleibt er innerhalb der Hypixel-Regeln für erlaubte Mods.

![Bazaar](docs/bazaar.png)

## Installation

**Mit der Modrinth App** (empfohlen):
1. Neue Instanz erstellen: Loader **Fabric**, Version **26.2**.
2. In der Instanz unter *Inhalte hinzufügen* die **Fabric API** suchen und installieren.
3. Die Jar herunterladen: Auf GitHub unter **Actions → Build → neuester Lauf → Artifacts → skyblock-helper**
   (oder bei einem Release unter **Releases**). ZIP entpacken.
4. `skyblock-helper-2.0.0.jar` ins Fenster der Instanz ziehen (oder über ⋮ → Ordner öffnen in `mods` legen).
5. Instanz starten und auf `mc.hypixel.net` gehen.

**Mit dem normalen Launcher:** [Fabric Loader](https://fabricmc.net/use/) für 26.2 installieren, die
[Fabric API](https://modrinth.com/mod/fabric-api) und `skyblock-helper-2.0.0.jar` in `.minecraft/mods` legen und das
Fabric-Profil starten.

> Version 1.x des Mods war für Minecraft 1.21.11 und ist im Git-Verlauf (Tag-freier Commit `6ad2849`) noch vorhanden.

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

## Shard-Fusionen

Die Fusion-Rezepte lädt der Mod automatisch von [skyshards.com](https://skyshards.com) (`fusion-data.json`).
Sie werden alle 6 Stunden aktualisiert und unter `config/skyblockhelper/skyshards-fusion-data.json` zwischengespeichert.
Gerechnet wird nach den Regeln der [Attribute Fusion](https://hypixelskyblock.minecraft.wiki/w/Attribute_Fusion):

- **Einsatz pro Input**: Jeder Input-Shard verbraucht seine eigene Menge. Chameleon braucht 1,
  Reptile/Amphibian/Elemental 2, alle anderen 5.
- **Ergebnis**: 1 Shard bei ID- und Chameleon-Fusion, 2 Shards bei Special-Fusion.
- **Auswahl**: Ein Input-Paar hat bis zu 3 mögliche Ergebnisse, von denen du eins wählst. Der Mod nimmt das
  profitabelste; die anderen stehen im Tooltip.
- **Profit** = Ergebnis-Menge × Verkaufspreis × (1 − Bazaar-Steuer) − Summe(Input-Menge × Einkaufspreis)
- **Absatz pro Tag**: wie viele Fusionen sich realistisch umsetzen lassen. Das ist das Minimum aus dem
  Tagesvolumen, mit dem du die Zutaten kaufen und das Ergebnis verkaufen kannst, mal deinem **Marktanteil**
  (Standard 10 %, weil andere Spieler mithandeln). Daraus ergibt sich der **Profit pro Tag**, nach dem *Beste*
  sortiert. Fusionen unter *Min. Fusionen/Tag* werden ausgeblendet.
- Pro Ergebnis-Shard wird nur das beste Input-Paar angezeigt. Ein Klick öffnet `/bz` für die erste Zutat.
- Nicht eingerechnet ist der Bonus von *Pure Reptile* (2–20 % Chance auf doppeltes Ergebnis).

![Fusion](docs/fusion.png)

### Eigene Rezepte (optional)

Zusätzliche Rezepte kannst du in `config/skyblockhelper/shard_fusions.json` eintragen
(*Optionen → Config-Ordner öffnen*), danach `/sbh reload`:

```json
{
  "recipes": [
    {
      "name": "Meine Fusion",
      "inputs":  [ { "id": "SHARD_GRIFFIN", "amount": 5 }, { "id": "Bal", "amount": 5 } ],
      "outputs": [ { "id": "SHARD_TIAMAT", "amount": 1 } ],
      "enabled": true
    }
  ]
}
```

Als `id` geht die Bazaar-ID (`SHARD_BAL`) oder der Name (`Bal`). Die Shards im Beispiel sind nur Platzhalter.

## Benachrichtigungen

Taucht ein **neuer** Flip auf, dessen Profit über *Melden ab Profit* liegt (Standard 1M), bekommst du eine
Chat-Nachricht mit Ton. Klickst du sie an, wird der passende Befehl ausgeführt. Fährst du mit der Maus darüber,
siehst du alle Details. Gegen Spam gelten 15 Minuten Pause pro Eintrag und höchstens 3 Nachrichten pro Scan.
Beim Einloggen gibt es keine Meldungen für Flips, die schon vorher da waren.

![HUD und Benachrichtigungen](docs/hud.png)

## Wie gerechnet wird

- **Bazaar-Steuer**: 1,25 % auf Verkäufe (einstellbar auf 1,125 / 1,0 % für das Bazaar-Flipper-Upgrade).
- **Orders-Modus**: Einkauf zu *höchste Buy Order + 0,1*, Verkauf zu *niedrigstes Sell Offer − 0,1*.
- **Schutz vor Preisfallen** bei Bazaar-Flips: Margen über *Max. Marge* (Standard 100 %) und Items mit weniger als
  *Min. Orders* (Standard 5) offenen Buy Orders bzw. Sell Offers werden ausgeblendet. Das sind fast immer
  manipulierte oder kaum gehandelte Items.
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
| Max. Marge (Bazaar) | 100 % | höhere Margen gelten als Preisfalle |
| Min. Orders (Bazaar) | 5 | Mindestanzahl offener Orders auf beiden Seiten |
| Min. Fusionen/Tag | 1 | Fusionen mit weniger Absatz ausblenden |
| Marktanteil | 10 % | dein Anteil am Handelsvolumen für den Profit pro Tag |
| Benachrichtigung | an | Chat-Nachricht und Ton bei neuen Flips |
| Melden ab Profit | 1M | Mindestprofit für eine Benachrichtigung |
| Nur auf Hypixel | ja | Scans und HUD nur auf Hypixel (spart Datenvolumen) |

## Bauen

GitHub Actions baut die Jar bei jedem Push automatisch und führt die Tests aus. Für ein Release einen Tag pushen,
z.B. `git tag v2.0.0 && git push origin v2.0.0`. Die Jar hängt dann unter *Releases*.

Voraussetzung ist Java 25.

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
- `skyshards.com/fusion-data.json` für alle Shard-Fusion-Rezepte
- NotEnoughUpdates-REPO (GitHub) für Craft- und Forge-Rezepte
