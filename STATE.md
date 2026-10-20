# gitlens — Session-Stand

Stand: 2026-10-20 (aktualisiert nach Phase 6)
Zweck: Einstiegsdokument für Fortsetzung in einer späteren Sitzung.

---

## Aktueller Status

**Implementierung:** Phasen 0–6 vollständig abgeschlossen (build-verifiziert, alle Tests grün).

**Nächste Session startet mit:** Phase 7 — Doku + Release

---

## Was ist fertig (build-verifiziert, alle Tests grün)

### Phase 0–5 — vollständig implementiert und smoke-getestet
- CLI-Subcommands: `scan`, `analyze`, `check`, `diff`, `offboard`, `suggest-mailmap`
- GitHistoryReader mit parallelem Blame (4 Threads), since/until-Bugfix
- BasicMetricsAnalyzer, OwnershipAnalyzer
- CommitMessageAnalyzer, TruckFactorAnalyzer, ChangeCouplingAnalyzer, FeatureFootprintAnalyzer
- CodeHealthScorer, OffboardingSimulator
- JsonExporter, CsvExporter, HtmlReportBuilder
- HotspotAnalyzer, RepeatOffenderAnalyzer, CoAuthorshipGraphAnalyzer
- SocialGravityAnalyzer, CommitRhythmAnalyzer, ChurnMatrixAnalyzer
- RiskPerCommitAnalyzer, BugFixStormAnalyzer
- ThresholdChecker (check-Subcommand), DeltaAnalyzer (diff-Subcommand)
- Flags: `--no-cache`, `--no-blame`, `--anonymize`

### Phase 6 — Smoke-Tests + Unit-Tests

**Smoke-Tests (alle bestanden, exit 0):**
| Kommando | Repo | Ergebnis |
|---|---|---|
| `analyze --no-blame` | `C:\workspace\examples\checkstyle` | 18018 commits, 767 authors, alle 15 Analyzer ✓ |
| `analyze --no-blame` | `C:\workspace\gitlens` | 4 commits, 1 author ✓ |
| `check` | checkstyle-out | 1 FAIL, 1 WARN (korrekte Ausgabe) |
| `diff` | gitlens-out vs checkstyle-out | Strukturierter Delta-Report ✓ |

**Unit-Tests** (alle grün, 44 Tests total):
| Datei | Tests |
|---|---|
| `HotspotAnalyzerTest` | 4 |
| `RepeatOffenderAnalyzerTest` | 4 |
| `CommitRhythmAnalyzerTest` | 4 |
| `BugFixStormAnalyzerTest` | 4 |
| `RiskPerCommitAnalyzerTest` | 4 |
| `ThresholdCheckerTest` | 6 |
| `DeltaAnalyzerTest` | 5 |
| (pre-existing) BasicMetricsAnalyzerTest, OwnershipAnalyzerTest, CodeHealthScorerTest, etc. | 13 |

---

## Phase 7 — Ausstehend

### Phase 7a — Erweiterte Datei-Metriken (Priorität 1)
Neue Felder in `AppFile` / `files.csv` (kein neuer Analyzer, nur Exporter-Joins):
- `distinctAuthors`, `recentAuthors`, `authorList` (Top-N)
- `coCommitterCount` (Co-Authored-By auf Datei-Ebene)
- `hotspotScore` + `hotspotRank` (bisher nur in `hotspots.csv`)
- `fixRatio` (RepeatOffender), `bugFixStormCount`, `avgCommitRisk`, `maxCommitRisk`
- `fileTruckFactor` (intern vorhanden, nicht exportiert)

### Phase 7b — Package-Rollup (Priorität 2)
- `PackageRollupAnalyzer`: aggregiert alle Datei-Metriken auf Verzeichnis-Ebene
- `PackageChangeCouplingAnalyzer`: leitet Package-Coupling aus Datei-Coupling ab
- Neue Output-Dateien: `packages.csv`, `package-coupling.csv`
- Neue `app-data.json`-Sektion: `packages[]`
- HTML-Report: neue Packages-Sektion mit sortierbarer Tabelle
- Flag `--source-root`: strips Prefix für FQN-ähnliche Package-Namen

### Priorität 3: Code-Health-Kalibrierung
Checkstyle zeigt fast alles grün → Gewichte anpassen.

### Priorität 4: Doku + Release
README, `gitlens.yml.example`, `--version`, Help-Texte.

---

## Dateistruktur (Stand Ende Phase 6)

```
src/main/kotlin/com/github/chriskn/gitlens/
├── cli/
│   ├── AnalyzeCommand.kt
│   ├── CheckCommand.kt        ← lenientJson-Warnung behoben
│   ├── DiffCommand.kt
│   ├── OffboardCommand.kt
│   ├── ScanCommand.kt
│   └── SuggestMailmapCommand.kt
├── analyzer/
│   ├── BasicMetricsAnalyzer.kt, BugFixStormAnalyzer.kt, ChurnMatrixAnalyzer.kt
│   ├── CoAuthorshipGraphAnalyzer.kt, CodeHealthScorer.kt, CommitMessageAnalyzer.kt
│   ├── CommitRhythmAnalyzer.kt, DeltaAnalyzer.kt, FeatureFootprintAnalyzer.kt
│   ├── HotspotAnalyzer.kt, OwnershipAnalyzer.kt, RepeatOffenderAnalyzer.kt
│   ├── RiskPerCommitAnalyzer.kt, SocialGravityAnalyzer.kt, ThresholdChecker.kt
│   └── TruckFactorAnalyzer.kt
├── config/, export/, model/, reader/, anonymizer/

src/test/kotlin/com/github/chriskn/gitlens/
├── analyzer/
│   ├── BasicMetricsAnalyzerTest.kt, BugFixStormAnalyzerTest.kt
│   ├── CodeHealthScorerTest.kt, CommitRhythmAnalyzerTest.kt
│   ├── DeltaAnalyzerTest.kt, HotspotAnalyzerTest.kt
│   ├── OwnershipAnalyzerTest.kt, RepeatOffenderAnalyzerTest.kt
│   ├── RiskPerCommitAnalyzerTest.kt, ThresholdCheckerTest.kt
├── config/ConfigLoaderTest.kt
└── fixtures/
```

---

## Verbindliche Entscheidungen (unverändert seit Planung)

Stack: Kotlin 2.x + JGit + shadowJar + Clikt + kotlinx-serialization.
CSV-Spalten: Code-Maat-Vokabular.
Sprache: Englisch im Report, Deutsch in Tickets/Kommentaren.
