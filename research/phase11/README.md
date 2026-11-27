# Phase 11: Join-Test gegen jarlens

Ergebnis und Einordnung stehen in `PLAN-PRD.md` (Phase 11 und §11). Dieses Verzeichnis enthält das Skript, mit dem die Abnahme wiederholt wird.

```
python research/phase11/join_check.py <jarlens classes.csv> <gitlens_classes.csv> --own-prefix com.puppycrawl. [--unmatched fehlt.csv] [--top 8]
python research/phase11/test_join_check.py
```

- `join_check.py` zählt, wie viele Klassen des Projekts im jarlens-Bericht eine Zeile in `gitlens_classes.csv` haben (zuerst über `class_fqn`, dann über Package und `Source File`), nennt die Ursache der Fehltreffer und endet mit Exit-Code 1 unter 95 % (ohne generierte Klassen). `--top` zeigt zum Vorzeigen die Klassen mit den meisten Commits mal WMC.
- `test_join_check.py` prüft das Skript mit kleinen synthetischen Tabellen (innere Klassen, Kotlin-Dateiklasse, mehrere Klassen je Datei, Bibliotheken außerhalb des Präfixes, Zielwert, Hotspot-Liste). Standardbibliothek, kein Zusatzpaket.

**Wichtig:** Der Quellstand muss zum JAR passen, aus dem der jarlens-Bericht stammt. Gitlens kann dafür einen Tag oder Commit lesen (`-b checkstyle-14.4.0`), ohne das Repository zu ändern.

Gemessen am 2026-11-27 (jarlens 0.14.0, `checkstyle-14.4.0-all.jar`): Quelle am Tag 14.4.0: 502 von 510 über `class_fqn`, die 8 übrigen sind generierte ANTLR-Klassen (100 % ohne generierte). Quelle `7092d5fe55` (14.3.0 + 199 Commits): 498 von 510, vier Klassen sind erst in 14.4.0 entstanden (99,2 %).

Kotlin-Projekt (2026-11-27, jarlens 0.14.0 auf `gitlens-0.2.0-all.jar`, gitlens auf `3c70512`, `--own-prefix com.github.chriskn.gitlens.`): 159 Top-Level-Klassen, 41 über `class_fqn`, 118 nur über Package und `Source File` (14 Dateiklassen `…Kt`, 104 weitere Klassen in Dateien mit anderem Namen), 0 nicht gefunden: 100 %. Alle Klassen einer Datei teilen sich die Werte der Datei.

Mit `--merge-nested`: gleiche Trefferquote, 159 statt 204 Zeilen, bei 40 Klassen ein anderes `WMC` (`AnalysisResult` 0 auf 47). Das ist die empfohlene Einstellung für den Hotspot-Join.
