# gitlens — Session-Stand

Stand: 2026-11-26 (PoC-Stand von 2026-10-20 nach Phase 7a + 7b; Plan und PRD am 2026-11-26 abgestimmt, Phase 8 abgeschlossen)
Zweck: Einstiegsdokument für Fortsetzung in einer späteren Sitzung.

---

## Aktueller Status

**Implementierung:** PoC-Phasen 0–7b abgeschlossen. Produktplan: `PLAN-PRD.md`, Phasen 8 bis 15. **Phasen 8 bis 12 sind abgeschlossen:** `gitlens -i <repo> -o <out>` liest die Historie (paralleler `git log`), pseudonymisiert, filtert und schreibt `gitlens_summary.json` sowie Klassen-, Package- und Change-Coupling-Tabellen. 350 Tests grün (2 davon nur mit `-Dgitlens.equivalence=true`), **nur JUnit 5**. Join gegen jarlens 0.14.0 auf Checkstyle: 100 % der Klassen mit Quelle. Phase 14a (Excel und HTML) ist umgesetzt, 14b ist abgeschlossen (Code Insights `churn_size`, `repeat_offenders`, `bugfix_storms`, `ownership_doa` mit Truck Factor, `history_risk_score`, Blame mit Cache); 14c (Work Insights) und 14d (Subcommands `check`, `diff`, `offboard` auf den JSON-Berichten) sind ebenfalls fertig; als Nächstes folgt **Phase 15 (Abnahme, README, Version 0.2.0)**. Alle Tests nutzen AssertJ (D35).

**Git-Stand:** Dokumente (`96726b0`), JUnit-5-Umstellung (`23c77a3`) und Phase 9 (`9db94e8`) sind committet. Phase 10 ist committet (`8f839ff`), Phase 11 ist committet (`0b02791`), Phase 12 steht im Arbeitsverzeichnis und wird committet, sobald ein sauberer Checkout sie baut. Die PoC-Änderungen von Phase 7a/7b (`app-data.json`-Exporter, `PackageRollupAnalyzer`, `PackageChangeCouplingAnalyzer`, Reader-Anpassungen) bleiben uncommittet, weil Phasen 9 bis 14 sie ersetzen (`PLAN-PRD.md`, Phase 8).

**Dokumente:** `Anforderungsdokument Gitlens.md` (PRD 1.1, Änderungen in 1.3), `PLAN-PRD.md` (Plan, Entscheidungen D1 bis D34 in §9, alle getroffen), `research/METRICS-VERIFICATION.md` (Namen und Definitionen gegen die Literatur), `research/phase8/` (Messprogramme und Rohdaten), `research/LITERATURE.md` (Hintergrund), `PLAN.md` (PoC-Plan, nur Historie).

**Benchmark-Repos:** `C:\workspace\examples\checkstyle` und `C:\workspace\examples\beam` (Clone ohne Checkout, 1,2 GB). Die gemessenen Werte stehen in `PLAN-PRD.md`, Phase 8.

**Nicht entschieden:** nichts im Plan. Offene Quellen zur Literaturprüfung stehen in `research/METRICS-VERIFICATION.md` unter „Noch nicht gelesen“.

---

## Entscheidungen 2026-11-26 (Details in `PLAN-PRD.md`)

- Begriffe bleiben **Truck Factor** und **Change Coupling** (PRD umbenannt: `gitlens_change_coupling_*`, `class_majority_authors`/`package_majority_authors` statt Bus Factor, Config-Block `changeCoupling`).
- `since`/`until` bleiben wie im PoC (Reader bricht am Fensterrand ab). `*_total` ist relativ zum gelesenen Zeitraum, ohne `since` volle Historie, kein Default `12m`.
- Keine Methoden-Ebene (PRD 3.2 entfällt), keine Unterfenster, keine Ausschlussliste für Ticket-Keys, keine Zuordnung von Keys aus Merge-Messages. CLI-Flags für Muster: nur `--bugfix-pattern` und `--issue-key-pattern`.
- Alle Muster (Bugfix, Ignore, Issue-Key, Conventional Commits, Feature-Tags) kommen aus `gitlens.yml`, ungültige Ausdrücke ergeben Exit-Code 1. Features = Commits mit gleichem Ticket-Key, Join-Tabelle `gitlens_insight_feature_classes`.
- Umbenannt (PRD, Plan): `age_days` → `days_since_first_commit`, Insight `hotspots` → `churn_size` (Spalte `churn_size_score`), MTBC → `mean_days_between_changes`, `code_health` → `history_risk_score`. `active_authors_ratio` neu definiert über `analysis.activeAuthorPeriod` (Dauer, Default `2m`; ein Format für alle Dauern: `t`, `w`, `m`, `j`, gilt auch für `since`). PoC-Code wird nur umbenannt, wenn er ins Produkt übernommen wird (Regel 2026-11-26), das geschieht während der Migration in den Phasen 9 bis 14.
- Zweite Umbenennung (PRD, Plan §2.7): `orphan` → `main_author_inactive`, `knowledge_island` → `single_author_file`, `social_gravity` → `coordination_gap_ratio`, `churn_matrix` → `cross_owner_changes`, Nachtcommits → `late_night_commits` (lokale Zeit, `insights.lateNightHours`, Default `0-4`), Blame-Minor-Contributors → `minor_contributors_blame`, `commit_risk` mit Spalte `risk_score`; SOC entfällt; DoA wird bei der Migration nach Avelino gerechnet (PoC rechnet `DL` und `AC` anders). PoC-Code unverändert.
- Umsetzungsreife (Prüfung 2026-11-26, D24 bis D30): `maxFilesPerCommit` nur für Coupling, Committer-Datum in UTC als Zeitbasis, Cache nur bei exakt gleichem Schlüssel, `loc` aus dem Blob statt aus Blame, Pipeline `Read → Message-Merkmale → Mailmap → Anonymize → Filter → Index → Analyze → Writers` mit Anonymisierung in Phase 10, vollständiges CLI-/Config-/Summary-Schema in `PLAN-PRD.md` §2.8 und §2.9 (Tests im Default ausgeschlossen), jarlens-Spalte `Source File` als Vorbedingung für Phase 11. Alle Entscheidungen D1 bis D32 sind getroffen; das 20-s-Ziel entfällt als Anforderung (D31), der Reader ist entschieden (D3).
- Metriknamen sind gegen die Literatur geprüft, Ergebnis und umgesetzte Namensvorschläge in `research/METRICS-VERIFICATION.md`.
- `window_start_date` ist ohne `since` leer. Der Snapshot-Cache gilt nur bei exakt gleichem Schlüssel (D26, `PLAN-PRD.md` §2.3, Punkt 7).
- Phase 8 (D3): Historie über parallelen `git log`-Subprozess, JGit nur für Blobs und Blame, `git` ist Pflicht (D3). Das 20-Sekunden-Ziel entfällt als Anforderung (D31). Blame wird nur für Insights gebraucht und vor der Umsetzung optimiert, ohne Abhängigkeit von `git-files-blame` (D32).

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

**Unit-Tests** (alle grün, 47 Tests nach Phase 7a):

### Phase 7a — Erweiterte Datei-Metriken ✓

**Neue Felder in `AppFile` / `files.csv` (kein neuer Analyzer, nur Exporter-Joins):**
- `distinctAuthors`, `recentAuthors`, `authorList` (Top-10 nach Commit-Anteil)
- `coCommitterCount` (Co-Authored-By Trailer auf Datei-Ebene)
- `hotspotScore` + `hotspotRank` (1-indexed, aus HotspotAnalyzer)
- `fixRatio` (RepeatOffenderAnalyzer), `bugFixStormCount`, `avgCommitRisk`, `maxCommitRisk`
- `fileTruckFactor` (Anzahl DoA-Owner pro Datei)

**Geänderte Dateien:**
- `GitlensConfig.kt` — `ThresholdsConfig.recentMonths: Int = 12`, `sourceRoot: String? = null`
- `RiskPerCommitAnalyzer.kt` — `RiskPerCommitResult.riskByCommitSha: Map<String, Double>` (alle Commits)
- `JsonExporter.kt` — neue `AppFile`-Felder + `buildFileExtras`-Helper + `config`-Parameter
- `CsvExporter.kt` — erweiterter CSV-Header + Spalten + `config`-Parameter
- `AnalyzeCommand.kt` — `cfg` an Exporter übergeben

**Unit-Tests:** `FileMetricsExportTest` (3 Szenarien) — alle grün.

### Phase 7b — Package-Rollup ✓

**Neue Analyzer:**
- `PackageRollupAnalyzer` — aggregiert alle Datei-Metriken auf Verzeichnis-Ebene
- `PackageChangeCouplingAnalyzer` — leitet Package-Coupling aus Datei-Coupling ab
- `derivePackage()` — interne Utility (sourceRoot-Stripping, shared zwischen beiden Analyzern)

**Neue Output-Dateien:**
- `packages.csv` — 24 Spalten (Package, Tiefe, Dateien, Commits, Autoren, TF, Orphan-Ratio, ...)
- `package-coupling.csv` — 5 Spalten (package-a, package-b, support, confidence, file-pair-count)

**Erweiterungen:**
- `app-data.json`: `packages[]` und `packageCoupling[]` in `AppData`
- HTML-Report: neue Packages-Sektion mit sortierbarer Tabelle + Nav-Link
- `AnalyzeCommand.kt`: `--source-root` Flag, neue Analyzer-Aufrufe

**Unit-Tests:**
- `PackageRollupAnalyzerTest` (5 Tests: empty, flat repo, multi-pkg, sourceRoot-Stripping, derivePackage-Unit)
- `PackageChangeCouplingAnalyzerTest` (6 Tests: empty, intra-skip, cross-pkg, sort, sourceRoot, normalized key)

**Gesamt:** 64 Tests, alle grün.

## Ausstehend

Die Phasen 9 bis 15 (Vertrag und Skelett, Reader und Filter, Klassen- und Package-Tabelle, Change Coupling, Formate und Insights, Abnahme) stehen mit Abnahmekriterien in `PLAN-PRD.md` §5. Die frühere Liste (Priorität 3 Code-Health-Kalibrierung, Priorität 4 Doku und Release) ist darin aufgegangen: Der Score heißt `history_risk_score` und bleibt beta, README und `gitlens.yml.example` gehören zu Phase 15.

---

## Dateistruktur (PoC-Stand Ende Phase 7b; Zielstruktur in `PLAN-PRD.md` §3)

```
src/main/kotlin/com/github/chriskn/gitlens/
├── cli/
│   ├── AnalyzeCommand.kt     ← --source-root, PackageRollupAnalyzer, PackageChangeCouplingAnalyzer
│   ├── CheckCommand.kt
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
│   ├── TruckFactorAnalyzer.kt
│   ├── PackageRollupAnalyzer.kt     ← NEU Phase 7b
│   └── PackageChangeCouplingAnalyzer.kt ← NEU Phase 7b
├── config/, export/, model/, reader/, anonymizer/

src/test/kotlin/com/github/chriskn/gitlens/
├── analyzer/
│   ├── BasicMetricsAnalyzerTest.kt, BugFixStormAnalyzerTest.kt
│   ├── CodeHealthScorerTest.kt, CommitRhythmAnalyzerTest.kt
│   ├── DeltaAnalyzerTest.kt, HotspotAnalyzerTest.kt
│   ├── OwnershipAnalyzerTest.kt, RepeatOffenderAnalyzerTest.kt
│   ├── RiskPerCommitAnalyzerTest.kt, ThresholdCheckerTest.kt
│   ├── PackageRollupAnalyzerTest.kt     ← NEU Phase 7b
│   └── PackageChangeCouplingAnalyzerTest.kt ← NEU Phase 7b
├── config/ConfigLoaderTest.kt
├── export/FileMetricsExportTest.kt
└── fixtures/
```


---

## Verbindliche Entscheidungen

Die Entscheidungen D1 bis D34 stehen in `PLAN-PRD.md` §9. Kurzfassung des Stacks: Kotlin 2.x, Clikt, kaml statt Jackson YAML, kotlinx-serialization, JGit nur für Blobs und Blame, Historie über `git log`-Subprozess (D3), shadowJar, **JUnit 5** (ArchUnit und Golden-Files dazu). Spaltennamen in `snake_case` nach PRD (das Code-Maat-Vokabular entfällt). Sprache: Englisch im Report, Deutsch in Tickets, Kommentaren und Plänen.
