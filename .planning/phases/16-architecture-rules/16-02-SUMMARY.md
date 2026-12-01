# Plan 16-02 Zusammenfassung: FileFacts als Step (R1)

**Status:** umgesetzt 2026-12-01, **nicht released** (kein Release geplant: PO 2026-12-01). Vorgesehene Version 0.2.2.

## Commits
| Commit | Inhalt |
|---|---|
| `3ec6326` | `FileFacts`, `PackageFacts`, `CommitFacts`, `Facts`, `FactsBuilder`, `FactsStep` ohne Verbraucher; `AuthorStats` nach `model` |
| `8a86520` | Test: Facts gegen Handwerte (Renames, Commit mit zwei Berührungen, Reihenfolge, Coupling-Limit, Package-Vereinigung, Datei ohne Historie) |
| `8e168d7` | Klassen- und Package-Zeilen lesen Facts |
| `8d2410e` | Churn-Größe, Wiederholungstäter, Bugfix-Stürme lesen Facts |
| `ee6ee89` | Ownership und History Risk lesen Facts |
| `d5a5cbe` | Work-Insights, Autorengraphen, Coupling und Summary-Zahlen lesen Facts |
| `695a1c0` | `FileHistoryStep` entfällt; `FactsStep` baut Historie und Facts; Blame-Schlüssel über `FactsBuilder.lastTouchingCommits` |
| `d8c4bd4` | Test: nur `FactsBuilder`/`FactsStep` nutzen `FileHistory` und `Touch`; Quellscan nach `distinctBy {`; `CONVENTIONS.md` Regel 7 |

## Ergebnis
- Jede Metrik, die aus der Dateihistorie folgt, entsteht einmal im `FactsStep`. Außerhalb von `FactsBuilder.kt` kommt `distinctBy {` nicht mehr vor (vorher acht Stellen); ein Test hält das.
- **Null Unterschiede** zum 0.2.0-Jar (`compare_outputs.py`) auf `gitlens` und `checkstyle` (Standardlauf, `--blame`, vier Insight-Teilmengen, alle Formate) nach den Schritten 3, 4 bis 6 und 7. Der Vergleich nach Schritt 3 lief einzeln, 4 bis 6 zusammen, der nach `695a1c0` noch einmal.
- Die Reihenfolge der Facts folgt den bisherigen Analyzern (erstes Vorkommen bleibt), keine Formel hat sich geändert.
- `gradlew clean test` grün vor jedem Commit.

## Abweichungen vom Plan
1. **Reihenfolge der Schritte 1 und 2:** Die Facts-Tests brauchen die API, deshalb steht der `refactor`-Commit mit `FileFacts` vor dem `test`-Commit. Der Test wurde an einer falschen Erwartung rot gesehen.
2. **`FileHistoryStep` entfernt** (Plan: „bleiben, aber nur der FactsBuilder liest sie“). Die Berührungen sind jetzt ein Zwischenwert innerhalb von `FactsStep`; der Blame-Schlüssel nutzt dafür `FactsBuilder.lastTouchingCommits`.
3. **Vergleichsumfang:** Die Vergleiche der Schritte 4 bis 6 liefen zusammen, nicht je Commit. Der `beam`-Vergleich und die Zeitmessung nach 16-02 wurden auf Wunsch des PO abgebrochen, weil sie zu lange dauern; ab 16-03 vergleicht der PO-Beschluss nur noch `gitlens` mit `--blame` je Commit, `checkstyle` und `beam` erst vor einem Release.
4. **Eine theoretische Abweichung:** `WorkContext.commitClasses` listet eine Klasse je Commit einmal; vorher doppelt, wenn ein Commit dieselbe Datei zweimal berührte. `numstat` meldet einen Pfad einmal je Commit, kein Lauf zeigt einen Unterschied. Nur `withRiskAggregates` (Mittelwert) wäre betroffen.
5. **`AuthorStats` nach `model`** (Plan: `AuthorSummary`); es hält dieselben Werte, ein Test änderte nur seinen Import.

## Offen für den PO
- Laufzeit und Heap gegen 0.2.0 wurden für 16-02 nicht gemessen (abgebrochen); vor einem Release nachholen.
- Release 0.2.1/0.2.2: Version, CHANGELOG, Tag stehen aus.
