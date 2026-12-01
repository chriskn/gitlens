# Struktur

**Stand:** 2026-12-01 (0.2.0)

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
│   ├── cli/                                  # AnalysisRunner, Subcommands, ReportTools (check, diff, offboard)
│   ├── config/                               # Settings, SettingsLoader, DurationParser, CliOverrides, SettingsHash
│   ├── reader/                               # GitCli, GitLogReader, HistoryBuilder, SnapshotCache, BlobReader, GitBlame, BlameCache
│   ├── anonymizer/                           # Pseudonymizer
│   ├── filter/                               # CommitFilter, PathFilter
│   ├── index/                                # SourceIndex
│   ├── analyzer/                             # Metriken, Coupling, Insights, FileHistory, AuthorStats
│   ├── model/                                # History, Zeilen, Summary, AnalysisResult
│   └── export/table/                         # Tables, Writer, MetricText
├── src/test/kotlin/…/gitlens/                # Tests spiegeln die Packages; fixtures/TestRepo.kt baut Test-Repos
├── src/test/resources/golden/                # shop_classes.csv, shop_packages.csv
└── .planning/                                # Planung: ROADMAP, STATE, codebase/, phases/<n>-<name>/
```

## Wo man etwas hinlegt

- Eine neue **Spalte oder Tabelle:** heute in `Tables.kt` und im Zeilentyp unter `model`; mit Phase 16-03 zuerst ein Eintrag in der Registry. Spalten kommen hinten, Namen sind Vertrag (PRD).
- Ein neuer **Insight:** eine Klasse in `analyzer`, eine Zeilen-Klasse in `model`, eine Tabelle in `Tables`, ein Eintrag in `KNOWN_INSIGHTS` (`config`) und in der Konfiguration; Name und Definition in `PLAN-PRD.md` §2.7 und `research/METRICS-VERIFICATION.md`.
- Ein neuer **Wert aus der History:** nach 16-02 in `FileFacts`, nie in einem Insight neu berechnet.
- Eine neue **Option oder Konfiguration:** `Settings` und `SettingsLoader`, ungültige Werte geben Exit-Code 1; `gitlens.yml.example` und README ziehen mit, `ExampleConfigTest` prüft das Beispiel.
