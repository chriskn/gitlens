# Struktur

**Stand:** 2026-12-01 (nach 16-04, vor einem Release 0.3.0)

```
gitlens/
├── build.gradle.kts, gradle/                 # Kotlin 2.3, JGit (nur Blobs und Blame), Clikt, kaml, kotlinx-serialization, POI, kotlinx.html, JUnit 5, AssertJ, ArchUnit
├── Anforderungsdokument Gitlens.md           # der Vertrag nach außen (PRD)
├── PLAN-PRD.md, PLAN.md                      # Produktplan (Phasen 8 bis 15, D1 bis D36) und PoC-Plan (Historie)
├── README.md, CHANGELOG.md                   # Ausgabevertrag und Nutzerdoku; wandern mit dem Code
├── gitlens.yml.example                       # Beispielkonfiguration (geprüft in ExampleConfigTest)
├── research/                                 # Literatur, Metrikprüfung, Messungen (phase8, phase11), Review von jarlens
├── src/main/kotlin/com/github/chriskn/gitlens/
│   ├── Main.kt, GitlensCommand.kt            # Einstieg und Hauptkommando
│   ├── cli/                                  # AnalysisRunner (baut die Pipeline), Subcommands, ReportTools (check, diff, offboard)
│   ├── pipeline/                             # Step, ResultKey, Pipeline, PipelineRunner und Keys.kt (Schlüssel von Model-Typen)
│   ├── config/                               # Settings, SettingsLoader, DurationParser, CliOverrides, SettingsHash
│   ├── reader/                               # GitCli, GitLogReader, HistoryBuilder, SnapshotCache, BlobReader, GitBlame, BlameCache; Steps ResolveWindow, LoadHistory, Blame
│   ├── anonymizer/                           # Pseudonymizer
│   ├── filter/                               # CommitFilter, PathFilter; Step FilterCommits
│   ├── index/                                # SourceIndex; Steps IndexSources, TextFiles
│   ├── analyzer/                             # Steps (Facts, Metriken, Coupling, Blame-Schlüssel, Insights, Summary), FactsBuilder, FileHistory
│   ├── model/                                # History, Zeilen, Summary, AnalysisResult, FileFacts, AuthorStats, Metric (Registry), RunModel
│   └── export/table/                         # Tables (mit Legende), Writer, MetricText
├── src/test/kotlin/…/gitlens/                # Tests spiegeln die Packages; fixtures/TestRepo.kt baut Test-Repos
├── src/test/resources/golden/                # shop_classes.csv, shop_packages.csv
└── .planning/                                # Planung: ROADMAP, STATE, codebase/, phases/<n>-<name>/
```

## Wo man etwas hinlegt

- Eine neue **Spalte oder Tabelle:** zuerst ein Eintrag in `Metric` (mit Description, Einheit, Ebene, Kategorie), dann die Spalte in `Tables.kt` (`Column(metric, …)`) und im Zeilentyp unter `model`; die README-Spaltentabelle von Hand nachziehen (`ReadmeColumnsTest`). Spalten kommen hinten, Namen sind Vertrag (PRD). Die Legende folgt von selbst.
- Ein neuer **Insight:** eine Klasse in `analyzer`, ein Step in `InsightSteps` (mit Schlüssel in `InsightStage` und Eintrag in `CollectInsights`), eine Zeilen-Klasse in `model`, eine Tabelle in `Tables` (und in `Tables.all`), Einträge in `Metric`, ein Eintrag in `KNOWN_INSIGHTS` (`config`) und in der Konfiguration; Name und Definition in `PLAN-PRD.md` §2.7 und `research/METRICS-VERIFICATION.md`.
- Ein neuer **Wert aus der History:** in `FileFacts` (`FactsBuilder`), nie in einem Insight neu berechnet; außerhalb von `FactsBuilder.kt` darf kein `distinctBy {` stehen. Ein neuer **Step:** in `reader`, `filter`, `index` oder `analyzer`, seine Schlüssel in `pipeline/Keys.kt` bzw. dem Stage-Objekt des Analyzers, nie in der Step-Klasse.
- Eine neue **Option oder Konfiguration:** `Settings` und `SettingsLoader`, ungültige Werte geben Exit-Code 1; `gitlens.yml.example` und README ziehen mit, `ExampleConfigTest` prüft das Beispiel.
