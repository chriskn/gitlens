# Architektur

**Stand:** 2026-12-01 (0.2.0, vor Phase 16). Die Ziel-Architektur steht in `.planning/phases/16-architecture-rules/`; dieses Dokument beschreibt, was der Code heute ist, und wird mit jedem Plan der Phase 16 nachgezogen. Vertrag nach außen: `Anforderungsdokument Gitlens.md` (PRD), Entscheidungen D1 bis D36 in `PLAN-PRD.md` §9.

## Muster

gitlens liest die Git-History eines Repos und schreibt Tabellen zu Klassen und Packages (und Insights), die extern über `class_fqn` und `package_name` mit jarlens gejoint werden. Der Ablauf steht heute als eine lange Methode in `cli/AnalysisRunner.run`:

```
Read → Message-Merkmale → Mailmap → Anonymize → Filter → Index → FileHistory → Metrics / Coupling / Insights → Summary → Writers
```

| Stufe | Paket | Klassen |
|---|---|---|
| Read | `reader` | `GitCli`, `GitLogReader` (paralleler `git log`), `HistoryBuilder` (Mailmap, Merkmale), `MessageFeatureExtractor`, `SnapshotCache`, `BlobReader`, `GitBlame`, `BlameCache` |
| Anonymize | `anonymizer` | `Pseudonymizer` |
| Filter | `filter` | `CommitFilter`, `PathFilter` |
| Index | `index` | `SourceIndex` (Klassen-FQN aus Datei und `package`-Zeile) |
| Facts heute | `analyzer` | `FileHistory` (Touches je Datei entlang der Renames), `AuthorStats`; die Commit-Liste je Datei wird in acht Stellen neu gebildet (Phase 16-02) |
| Metrics | `analyzer` | `ClassMetricsAnalyzer`, `PackageMetricsAnalyzer`, `CouplingAnalyzer`, `TruckFactorCalculator` |
| Insights | `analyzer` | `CodeInsights` (Churn-Größe, Wiederholungstäter, Bugfix-Stürme), `OwnershipInsight`, `HistoryRiskInsight`, `WorkInsights` |
| Ergebnis | `model` | `AnalysisResult` (`Success`, `Failure`), `Summary`, Zeilen (`Rows.kt`, `InsightRows.kt`, `WorkInsightRows.kt`) |
| Writers | `export/table` | `Tables` (jede Spalte einmal), `CsvWriter`, `JsonTableWriter`, `ExcelWriter`, `HtmlReportWriter`, `SummaryWriter`, `MetricText`, `ReportReader` |

Die Subcommands `check`, `diff`, `offboard`, `scan`, `suggest-mailmap` liegen in `cli` und lesen die JSON-Berichte (`check`, `diff`, über `ReportReader`) bzw. die Historie.

## Schichten (`ArchitectureTest`)

```
Root → Cli → Reader, Filter, Index, Analyzer, Export, Anonymizer → Config, Model
```

Erlaubt: Root nutzt Cli, Config, Model; Cli nutzt alle; Reader nutzt Config, Anonymizer, Model; Filter nutzt Config, Model; Index nutzt Model; Analyzer nutzt Config, Index, Model; Export nutzt nur Model; Anonymizer nutzt Config, Model; Config und Model nutzen nichts. Zyklen und Library-Grenzen prüft heute kein Test.

## Das Model

Reine Daten: `HistoryCommit`, `FileChange`, `Identity`, `SourceFile`, die Zeilen der Tabellen, `Summary`, `AnalysisResult`. Spaltenname, Typ und Beschreibung stehen **nicht** am Model, sondern als Literale in `Tables.kt` (Phase 16-03 ändert das).

## Writer

Jede Tabelle ist eine `TableDef` mit `Column(name, type, value)`; CSV, JSON, Excel und HTML lesen sie. Eine Formatregel für Zahlen: `MetricText` (drei Nachkommastellen, HALF_UP, wirft bei nicht endlichen Werten). Ausnahme: `check` und `diff` formatieren Anteile mit eigenem `percent()` (`ReportTools:12`). Schema-Version: `SCHEMA_VERSION = 1` (`TableWriters.kt`).

## Fehlerbehandlung

`AnalysisResult` ist versiegelt; `GitException` wird zu `Failure` mit Exit-Code 1; ungültige Konfiguration endet vor jeder Ausgabe mit Exit-Code 1. Dateien, die nicht gelesen werden können, werden mit Warnung ausgelassen.
