# Fehlerliste FFA

Stand: Branch `FFA`, Commit `26a4f5e50`. Geprüft von Sacrates. Es wurde **nichts behoben** und nichts im Spiel gestartet.

## Zusammenfassung

| Schweregrad | Anzahl |
|---|---|
| kritisch | 2 |
| mittel | 11 |
| klein | 28 |
| **gesamt** | **41** |

**Die schlimmsten drei:**
1. Fässer und Tanks nehmen die HBM-Behälter (Fässer, Kanister, Gasflaschen) nicht an (K1).
2. Dem Katalytischen Reformer fehlen 9 von 11 Fächern (K2).
3. 69 Geräusche sind stumm (M1).

**Hauptursache:** Beim Merge `ab86420b9` (25.10.2026) wurde in rund 300 Dateien die FFA-Fassung ganz durch die ältere machines-Fassung ersetzt. Mit `8fb276da7` (6.11.2026) kam das in FFA an. Ein Teil wurde seither zurückgeholt, der Rest steht hier.

**So sind die Angaben gemeint**
- *FFA:* Pfade beginnen, wenn nichts anderes steht, bei `src/main/java/com/hbm_m/`.
- *Original:* Pfade beginnen bei `src/main/java/com/hbm/` im 1.7.10-Projekt.
- *Alter Stand:* FFA direkt vor dem Merge, `8fb276da7^1` (= `ac2965120`).
- „Durch Test belegt" stützt sich auf das vorhandene Protokoll des GameTest-Laufs. Ich habe selbst keinen Test gestartet.

**Geprüft:** Maschinen (Fächer, Fenster, Energie, Tanks, Beute), Rezepte der wichtigsten Maschinen, Registrierungen, Gas-Blöcke, Geräusche, Client-Anzeigen, Protokolle und GameTests.
**Nur stichprobenweise oder nicht geprüft:** siehe ganz unten.

---

## 1. Maschinen

### K1 – Fässer und Tanks nehmen HBM-Behälter nicht an · **kritisch**
- **Was der Spieler merkt:** Volle HBM-Fässer, HBM-Tanks, Kanister und Gasflaschen lassen sich nicht in das Füllfach legen, leere nicht ins Entleerfach. Trichter scheitern ebenso. Solange am Tank keine Flüssigkeit eingestellt ist, wird gar kein Behälter angenommen. Rohre sind nicht betroffen.
- **Richtig:** Im Original sind die Fächer offen (`inventory/container/ContainerBarrel.java:18-23`). Im alten Stand fragte `BarrelSteelMenu` `FluidItemAccess.isFluidContainer`, das die HBM-Behälter kennt.
- **FFA:** `blockentity/machines/MachineFluidTankBlockEntity.java:823-850` prüft nur die Forge-Schnittstelle, welche diese Behälter nicht haben. Benutzt in `inventory/menu/BarrelSteelMenu.java:77-95`.
- **Ursache:** durch Merge. **Sicherheit:** im Code und durch Test belegt (`menuslotsaccepthbmcontainers`, `allmachinefluidslotsaccepthbmcontainers`).

### K2 – Katalytischer Reformer: 9 von 11 Fächern fehlen, Anzeige falsch · **kritisch**
- **Was der Spieler merkt:** Nur Batterie und Katalysator lassen sich einlegen. Es fehlen alle Kanister-Fächer und das Fach für die Flüssigkeits-Kennung, also kann man im Fenster die Eingangsflüssigkeit nicht einstellen. Die Tankanzeigen sind um eine Stelle verschoben, der Eingangstank fehlt.
- **Richtig:** Original `inventory/gui/GUIMachineCatalyticReformer.java:68-71` zeigt vier Tanks. Im alten Stand hatte das Menü alle 11 Fächer.
- **FFA:** `inventory/menu/MachineCatalyticReformerMenu.java:41-42`, `inventory/gui/GUIMachineCatalyticReformer.java:59-61`. Die Maschine selbst kann noch alle 11 (`MachineCatalyticReformerBlockEntity.java:41,74-82`).
- **Ursache:** durch Merge. **Sicherheit:** im Code belegt. Ob er über Rohre noch läuft, ist nur im Spiel prüfbar.

### M2 – Unendliches Fass füllt nicht · **mittel**
- **Was der Spieler merkt:** Das unendliche Fass im Füllfach füllt den Tank nicht.
- **Richtig:** Original `inventory/fluid/tank/FluidLoaderInfinite.java`, `emptyItem`: Menge direkt in den Tank.
- **FFA:** `inventory/fluid/tank/FluidLoaderInfinite.java:34-56`.
- **Ursache:** durch Merge. **Sicherheit:** durch Test belegt (`fluidbarrelandinfinitefilltank`: Füllstand 0).

### M3 – Druckwasserreaktor (PWR) läuft auch bei halb geladener Umgebung · **mittel**
- **Was der Spieler merkt:** Der Reaktor arbeitet sofort, auch wenn die Nachbar-Chunks mit der Kühlung noch nicht geladen sind. Er kann so beim Betreten der Gegend überhitzen.
- **Richtig:** Original `tileentity/machine/TileEntityPWRController.java:182-201` wartet 60 Ticks.
- **FFA:** `blockentity/machines/PWRControllerBlockEntity.java:106` – die Variable `unloadDelay` ist da, wird aber nie benutzt.
- **Ursache:** durch Merge. **Sicherheit:** Fehlen im Code belegt, die Überhitzung nur Vermutung.

### M4 – Sojus-Startrampe: Fenster passt nicht zu den Fächern · **mittel**
- **Was der Spieler merkt:** Altes, kleineres Hintergrundbild (176×222); die Fächer liegen daneben, teils ausserhalb des Fensters. Füllstand- und Energie-Infos beim Überfahren fehlen.
- **Richtig:** Original `inventory/gui/GUISoyuzLauncher.java`: 194×244, Bild `gui/machine/gui_soyuz.png`.
- **FFA:** `inventory/gui/GUISoyuzLauncher.java:28-34`, Fächer in `inventory/menu/SoyuzLauncherMenu.java:60-108`.
- **Ursache:** durch Merge. **Sicherheit:** im Code belegt.

### M5 – Lagerfass (Storage Drum): Fenster ohne Bild, Inventar hängt heraus · **mittel**
- **Was der Spieler merkt:** Nur eine graue Fläche ohne Fächerrahmen. Sie ist 186 hoch, das Spieler-Inventar beginnt bei 152 und reicht bis unter den Rand.
- **Richtig:** Original `inventory/gui/GUIStorageDrum.java:23-51`: 176×234 mit Bild `gui_drum.png` (Bild ist vorhanden).
- **FFA:** `inventory/gui/GUIMachineStorageDrum.java:26-41`.
- **Ursache:** durch Merge. **Sicherheit:** im Code belegt.

### M6 – Abgebautes Multiblock-Teil gibt die Maschine nicht zurück · **mittel**
- **Was der Spieler merkt:** Wird ein Randteil ohne Spieler zerstört (z. B. Explosion), verschwindet die Maschine, ohne dass ihr Gegenstand gefunden wird. Beim Abbau durch Spieler gibt es einen eigenen Weg.
- **Richtig:** laut Test soll der Gegenstand fallen.
- **FFA:** `block/UniversalMachinePartBlock.java`, `onRemove`. Den genauen Grund habe ich nicht gefunden.
- **Ursache:** unklar. **Sicherheit:** durch Test belegt (`partbreakcascadedropsitem`, Batteriesockel); für andere Maschinen nur Vermutung.

### Kleine Punkte bei Maschinen
| Nr. | Was ist falsch | Richtig | FFA | Ursache | Sicherheit |
|---|---|---|---|---|---|
| S1 | E-Presse: älteres Fenster, Fächer anders angeordnet, Upgrade-Fach ohne Rahmen | Original `container/ContainerMachineEPress.java:26-34` | `inventory/gui/GUIMachineEPress.java`, `inventory/menu/MachineEPressMenu.java:40-46` | Merge | im Code belegt |
| S2 | Mikrowelle: Fenster 186 statt 168 hoch, Balken an falscher Stelle | Original `gui/GUIMicrowave.java:25-68` | `inventory/gui/GUIMachineMicrowave.java` | Merge | im Code belegt |
| S3 | Bergbaulaser: Öltank wird nicht angezeigt | Original `gui/GUIMiningLaser.java:48` | `inventory/gui/GUIMachineMiningLaser.java` | Merge | im Code belegt |
| S4 | Radiolyse: keine Infos beim Überfahren von Tanks und Energie | alter Stand, gleiche Datei | `inventory/gui/GUIMachineRadiolysis.java` | Merge | im Code belegt |
| S5 | Einfache Farbbalken statt der Originalgrafik: Elektroofen, Belichtungskammer, DFC-Kern, DFC-Stabilisator, Brutreaktor | z. B. Original `gui/GUIMachineExposureChamber.java:47-59` | `inventory/gui/GUIMachineElectricFurnace.java`, `GUIMachineExposureChamber.java`, `GUIDFCCore.java`, `GUIDFCStabilizer.java`, `GUIMachineBreeder.java` | Merge | im Code belegt |
| S6 | Brennstoff-Boni fehlen für Dreifach-Presto-Festbrennstoff und für Koks ausser Petrolkoks | Original `module/ModuleBurnTime.java`, `getMod` | `module/ModuleBurnTime.java`, `getCategory` | Merge | im Code belegt |
| S7 | Trichter (Funnel): verdichtet pro Tick nur ein Fach, also langsamer | alter Stand: alle 9 | Trichter-BlockEntity in `blockentity/machines/` | Merge | im Code belegt |
| S8 | Turbofan: Fächer neu nummeriert, in alten Welten liegt Inhalt im falschen Fach | alter Stand | Turbofan-BlockEntity in `blockentity/machines/` | Merge | nur Vermutung, im Spiel prüfen |
| S9 | Alte Zentrifuge `hbm_m:centrifuge` fehlt in alten Strukturen und Welten (heisst jetzt `machine_centrifuge`) | alter Name | Test `alllegacyblockstatesparse`, 16 Zustände | unklar | durch Test belegt |

---

## 2. Rezepte

### M7 – Sechs Förderband-Rezepte liefern nichts · **mittel**
- **Was der Spieler merkt:** Die Montagerezepte für Förderband (normal, doppelt, dreifach, Express, Lift, Rutsche) ergeben Luft. Die Förderband-Stäbe funktionieren.
- **Richtig:** Das Ergebnis müsste ein Gegenstand sein, z. B. der passende Stab.
- **FFA:** `datagen/recipes/custom/AssemblerRecipeGenerator.java:225-253`; die Blöcke haben keinen Gegenstand (`block/ModBlocks.java:2623-2633`).
- **Ursache:** vorher schon (auch der alte Stand registriert sie ohne Gegenstand). **Sicherheit:** im Code belegt.

| Nr. | Was ist falsch | FFA | Ursache | Sicherheit |
|---|---|---|---|---|
| S10 | Rezeptbuch meldet bei jedem Beitritt sehr viele Warnungen „Unknown recipe category"; dazu doppelte Einträge in JEI/Kreativmenü | Client-Protokoll | unklar | Protokoll |
| S11 | Handbuch (QMAW): Seite zur Flüssigkeits-Handhabung bricht ab, Auslöser für Rohöl fehlt | Client-Protokoll | unklar | Protokoll |

---

## 3. Bomben, Waffen und Gegner

### M8 – MaskMan und UFO schiessen Platzhalter · **mittel**
- **Was der Spieler merkt:** Statt der richtigen Geschosse fliegen Gegenstands-Symbole, die Raketen verfolgen einen nicht, Klänge sind von Minecraft.
- **Richtig:** Im alten Stand eigene Geschosse mit den Original-Einstellungen (`BulletConfigSyncingUtil`).
- **FFA:** `entity/mob/EntityMaskMan.java:321-358`, `entity/mob/EntityUFO.java:313-329`.
- **Ursache:** durch Merge. **Sicherheit:** im Code belegt.

| Nr. | Was ist falsch | Richtig | FFA | Ursache | Sicherheit |
|---|---|---|---|---|---|
| S12 | RADBeast: Strahl wird zu anderer Zeit gezeigt, zusätzlicher normaler Nahkampf | Original `entity/mob/EntityRADBeast.java`, `attackEntity` | `entity/mob/EntityRADBeast.java:80,151` | Merge | im Code belegt |
| S13 | Mehrzweckbombe: graue Fläche statt Bild, Fächer anders angeordnet | Original `inventory/gui/GUIBombMulti.java`, `container/ContainerBombMulti.java:19-24` | `inventory/gui/GUIBombMulti.java:45-51` | Bild: Merge; Anordnung: vorher schon | im Code belegt |

---

## 4. Gase und Strahlung

### M9 – Gase wirken falsch · **mittel**
- **Kohlenmonoxid:** Der CO-Filter schützt nicht, weil nach einem anderen Schutz gefragt wird. Das Gas steigt ausserdem in einem von fünf Fällen statt immer zu sinken. FFA `block/gas/BlockGasMonoxide.java:27,36`; Original `blocks/gas/BlockGasMonoxide.java:29,37`.
- **Radon aus dem Endlager:** Maske schützt, obwohl sie es nicht darf; Asbest +5 statt +10. FFA `block/gas/BlockGasRadonTomb.java`, `affect`; Original `blocks/gas/BlockGasRadonTomb.java:61-62`.
- **Dichtes Radon:** Asbest +2 statt +5. FFA `block/gas/BlockGasRadonDense.java`, `affect`; Original `blocks/gas/BlockGasRadonDense.java:43`.
- **Alle Gase:** Kolben zerstören sie nicht.
- **Ursache:** durch Merge. **Sicherheit:** im Code und durch fünf `gas_*`-Tests belegt.

### M10 – Giftmüll ist ein fester Block statt radioaktiver Flüssigkeit · **mittel**
- **Was der Spieler merkt:** Platzt ein Atommüllfass, entsteht ein harmloser, begehbarer Block. Betroffen sind auch Strukturen und Meteoriten.
- **Richtig:** Im alten Stand war `toxic_block` die radioaktive Flüssigkeit. Diese heisst jetzt `toxic_fluid_block` (`block/ModBlocks.java:3847`).
- **FFA:** `block/ModBlocks.java:4265`, benutzt in `block/generic/BarrelYellowBlock.java:102`, `world/gen/component/Component.java:1274`, `worldgen/Meteorite.java:143`.
- **Ursache:** durch Merge. **Sicherheit:** im Code belegt.

---

## 5. Geräusche

### M1 – 69 Geräusche sind stumm · **mittel**
- **Was der Spieler merkt:** Unter anderem kein Ton bei Fackel (Gas Flare), grosser Turbine, Türen, Schlössern, Bombern, Werkzeug-Piepsen, Upgrade-Einbau.
- **Richtig:** Im alten Stand 456 Einträge in `sounds.json`. Die Tondateien sind noch da.
- **FFA:** `src/main/resources/assets/hbm_m/sounds.json` (397 Einträge). Aufrufe z. B. `blockentity/machines/MachineFlareStackBlockEntity.java:200`.
- **Ursache:** durch Merge `ab86420b9`. **Sicherheit:** im Code belegt. Einige der 69 werden vielleicht nirgends abgespielt.

<details><summary>Alle 69 Namen</summary>

alarm.classic · block: assemblercut, assembleroperate, assemblerstart, assemblerstop, assemblerstrike, broadcast_random, chemicalplant, chungusturbinerunning, cratebreak, damage, electrichum, fusionreactorrunning, largeturbinerunning, lockhang, lockopen, pipeplaced, pressoperate, reactorstart, reactorstop, sonarping, steamengineoperate, turbofanoperate, vaultscrape, vaultthud · door: alarm6, garage_move, garage_stop, lever, qe_sliding_opened, qe_sliding_opening, qe_sliding_shut, sliding_door_opened, sliding_door_opening, sliding_door_shut, sliding_seal_open, sliding_seal_stop, transitionsealopen, wgh_big_start, wgh_big_stop, wgh_start, wgh_stop, wghstart, wghstop · entity: bombdet, bomberloop, bombersmallloop, bombwhistle, oldexplosion · item: gasmaskscrew, pinbreak, pinunlock, radaway, repair, techbleep, techboop, unpack, upgradeplug · music.transmission · weapon: dflash, explosionlargefar, explosionlargenear, explosionsmallfar, explosionsmallnear, explosiontiny, fire.disintegration, flamethrowershoot, nuclearexplosion, reload.tubefwoomp

</details>

| Nr. | Was ist falsch | Ursache | Sicherheit |
|---|---|---|---|
| S14 | Drei weitere Tonverweise ohne Datei: `weapon/flamethrower_shoot.ogg`, `block/door/transition_seal_close.ogg`, `minecraft:block/electric_hum` | unklar | Protokoll |

---

## 6. Anzeige und Grafik

### M11 – Anzeigen für Dash, Schild und Jetpack fehlen · **mittel**
- **Was der Spieler merkt:** Kein Dash-Balken, kein Schildbalken, keine Jetpack-Treibstoffanzeige.
- **Richtig:** Im alten Stand in `client/ClientSetup.java:1744-1814` angemeldet.
- **FFA:** `client/overlay/OverlayDashShield.java` und `OverlayJetpackFuel` sind da, werden aber nirgends aufgerufen.
- **Ursache:** durch Merge. **Sicherheit:** im Code belegt.

| Nr. | Was ist falsch | FFA | Ursache | Sicherheit |
|---|---|---|---|---|
| S15 | Symbol für den Werkzeugmodus fehlt | `client/ToolAbilityClient`, Overlay nicht angemeldet | Merge | im Code belegt |
| S16 | Heisse und kaputte Gegenstände ohne Glut- bzw. Riss-Anzeige | `HotItemDecorator`, `BrokenItemDecorator` ohne Aufruf | Merge | im Code belegt |
| S17 | Abgebaute Tanks/Maschinen zeigen ihren Inhalt nicht im Text | `PersistentInfoTooltips` ohne Aufruf | Merge | im Code belegt |
| S18 | RBMK-Diagnose-Anzeige fehlt | `RBMKDiagnosticOverlay` ohne Aufruf | Merge | im Code belegt |
| S19 | Befehl `/ntmclient` fehlt | `HbmClientCommandsNT` ohne Aufruf | Merge | im Code belegt |
| S20 | Einfärbung fehlt: Kassetten, Lore-Bücher, eigene Kits, Kran-Router, Balefire, Tabak/Hanf | `client/ClientSetup.java:1495` (`registerColors`); alter Stand 1464-1525 | Merge | im Code belegt |
| S21 | Verbundtexturen fehlen: alle Spezialgläser, verstärktes Glas/Laminat, Plattenmetalle | `client/ClientSetup.java:1263-1276` | Merge | im Code belegt |
| S22 | Schlamm, Säure, Giftmüll und Chlorgas evtl. nicht durchsichtig | `client/ClientSetup.java` | Merge | Anmeldung fehlt im Code; Wirkung im Spiel prüfen |
| S23 | Einstellung „einfache Bewehrung" (renderRebarSimple) ohne Wirkung | `client/` | Merge | im Code belegt |
| S24 | 63 Maschinenmodelle melden „will render doubled" (z. B. Mixer, Kompressor, Türme, RBMK-Säulen) | `client/render/machine/MachineRenderRegistry.java:162` | unklar | Meldung im Protokoll; ob man etwas sieht, nur im Spiel prüfbar |
| S25 | Vier Gegenstände ohne Modell (lila-schwarz): `combine_scrap`, `scrap_nuclear`, `scrap_oil`, `polonium210_block` | Client-Protokoll | unklar | Protokoll |
| S26 | Sojus-Startrampe: Textur `block/soyuz/launcher_legs` fehlt | Client-Protokoll | unklar | Protokoll |

---

## 7. Rest

| Nr. | Was ist falsch | Ursache | Sicherheit |
|---|---|---|---|
| S27 | Drei Erfolge laden nicht: `radiation_200`, `radiation_1000`, `red_room` (Symbol im falschen Format) | unklar | Protokoll |
| S28 | Deutsche, französische und koreanische Übersetzung: je rund 4200 von 8000 Texten fehlen und erscheinen auf Englisch | unklar | im committeten Stand gezählt |

---

## 8. Die 22 fehlgeschlagenen GameTests

| Tests | Zuordnung |
|---|---|
| `menuslotsaccepthbmcontainers`, `allmachinefluidslotsaccepthbmcontainers` | echter Fehler, K1 |
| `fluidbarrelandinfinitefilltank` | echter Fehler, M2 |
| 5 × `gas_*` | echter Fehler, M9 |
| `partbreakcascadedropsitem` | wohl echt, M6 |
| `alllegacyblockstatesparse` | wohl echt, S9 |
| 8 × `cable_*` | Test veraltet: erwartet das alte Kastenkabel, FFA nutzt ein anderes (`ModBlocks.java:3187`) |
| `topobatterybuffermode…` | Test veraltet: erwartet Puffer-Modus, das Original startet ebenfalls im Eingang-Modus |
| `breakkeepscontentsandreplacerestores` | Test wohl veraltet: der Block sichert seinen Inhalt laut Code; im Spiel gegenprüfen |
| `assemblermodule_fullcycle…`, `semantic_getitemtagmutation` | vermutlich Testproblem, Ursache nicht sicher |

## 9. Keine Fehler: Absicht, in Arbeit, harmlos

- **In Arbeit (Aros):** Little Boy, Gadget, Mike und Tsar lassen sich nicht übers Fenster beladen. Thin Man ist neu.
- **Absicht:** HE↔RF-Konverter entfernt; Kastenkabel neu umgesetzt; Strahlungseffekte an anderer Stelle im Code; Atombombe MK5 rechnet nach einem Neustart neu (auch das Original speichert nur das Alter); Pantsir ist eine eigene Ergänzung.
- **Nur umbenannt:** Zentrifuge, Gaszentrifuge, grosser Strommast.
- **Harmlos:** Meldung über fehlende Beute beim Graphitreaktor (Pile) – die Blöcke regeln die Beute selbst.

## 10. Nicht portiert (im Port keine Entsprechung gefunden)

Sojus-Startplatz (`launchpad_soyuz`) samt Rezept, Netzwerk-Trenner, Stromdetektor, Durchfluss-Pumpe, alte Batterieblöcke (Lithium, Schrabidium, Dineutronium), alte Reaktorblöcke, einige Gegenstände (`ingot_smore`, `ammo_misc`, `siren_track`, „nitra"-Rezept). Anders benannte Entsprechungen sind möglich.

## 11. Was nicht oder nur teilweise geprüft wurde

- **Im Spiel gar nichts**, weil kein Client gestartet werden durfte. Aussehen, Klang und Spielgefühl sind offen.
- **Die rund 300 ersetzten Dateien:** nur die auffälligen einzeln gelesen. Weitere kleine Verluste sind wahrscheinlich.
- **Waffen:** nur Stichproben. **Bomben:** nur Teile (Mehrzweckbombe, Mini-Atombombe, MK5, Solinium).
- **Energie- und Flüssigkeitsnetze:** nur Aufbau angesehen und Tests zugeordnet, nicht Zeile für Zeile verglichen.
- **Render-Umbau `be20ad67d`** (41 Dateien): nicht einzeln geprüft.
- **NeoForge 1.21.1:** nicht geprüft.

---

## 12. Version 26.3 (NeoForge) – Angaben von Charon, von Sacrates nicht geprüft

Quelle: Bericht von Charon (Agent für 26.3) vom 11.12.2026. Ich habe nichts davon selbst nachgeprüft und zähle es nicht in die Zahlen oben. Der Nutzer testet zu Hause am PC, auf dem Laptop sollen keine Spielstarts eingeplant werden.

**Stand:** `compileJava` und `processResources` laufen durch, das Spiel startet bis zum Hauptmenü. In einer Welt ist noch nichts geprüft. Drei Dateien sind noch nicht committet (`LevelCompat`, `GuiGeometry`, `RecordingBufferSource`); ohne sie baut 26.3 nicht. Auf `origin/FFA` steht noch der Merge-Konflikt.

**Offen laut Log vom 11.12. (nach Angabe von Charon)**
- Tür `transition_seal`: Modell lädt nicht. `sliding_blast_door`: DAE-Fehler beim Registrieren.
- `polonium210_block`: kein Modell (gleicher Fehler wie S25 bei 1.20.1).
- Sounddateien fehlen: `flamethrower_shoot`, `electric_hum`, `transition_seal_close` (gleich wie S14), dazu viele fehlende Untertitel.
- 232 Gegenstandsmodelle ohne Partikeltextur (vermutlich nur optisch).

**Bekannt fehlend auf 26.3:** Wärmebild-Vollshader, eigener Himmel, Kopf-Items bei Gegnern, HBM-Batterien und -Fässer in Maschinen anderer Mods. Atompilz-Partikel ungeprüft.

**Geschrieben, im Spiel ungetestet – „zu prüfen", nicht erledigt**
1. Maschinen und Waffen: werden sie gezeichnet, stimmen Tiefe und Helligkeit?
2. Flüssigkeiten in der Welt: Textur; Säure, Schlamm und radioaktive Flüssigkeit verdrängen keine anderen.
3. Gegenstände: 261 ergänzte Definitionen, 26 reparierte Modelle (u. a. Rüstung ajro/bismuth/dns/t51), Spawn-Eier, `scrap_oil`, `scrap_nuclear`, `combine_scrap`.
4. Getragene Rüstung: Textur, auch bei Gegnern; Reparatur im Amboss.
5. Raketen: auf der Rampe, im Flug und im Menü der Startrampe.
6. 3D-Vorschauen in Menüs: Waffentisch, Raketenmontage, Geister-Gegenstände.
7. Umrisse grosser Maschinen beim Platzieren und Anschauen.
8. Waffen in der Hand von Gegnern (z. B. FBI).
9. Trichter, Truhen und fremde Rohre/Kabel an HBM-Maschinen; auf verlorene oder verdoppelte Gegenstände achten.
10. Rezepte mit Sand, Stein, Bruchstein, Glas oder Schleimbällen.

**Weitere Unterlagen:** `docs/porting/26.3-neoforge-port.md` (Portierungsdokument, von mir nicht gelesen).
