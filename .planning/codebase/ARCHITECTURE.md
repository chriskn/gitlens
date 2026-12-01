# Architektur

**Stand:** 2026-12-01 (nach den Plänen 16-01 bis 16-04, vor einem Release 0.3.0). Vertrag nach außen: `Anforderungsdokument Gitlens.md` (PRD), Entscheidungen D1 bis D36 in `PLAN-PRD.md` §9, D37 bis D42 in `.planning/phases/16-architecture-rules/16-CONTEXT.md`.

## Muster

gitlens liest die Git-History eines Repos und schreibt Tabellen zu Klassen und Packages (und Insights), die extern über `class_fqn` und `package_name` mit jarlens gejoint werden. Der Lauf ist eine typisierte Pipeline (D37): `cli/AnalysisRunner.run` baut die Stufen, `PipelineRunner` führt ihre Steps der Reihe nach aus, jeder Step liest nur die Ergebnisse, die er in `needs` nennt, und liefert eines unter seinem `ResultKey`. Der `Pipeline`-Konstruktor prüft die Reihenfolge vor dem Lauf.

```
Window → History (Read, Message-Merkmale, Mailmap, Anonymize oder Cache) → Filter → Index → Metrics (Facts, Klassen, Coupling, Packages) → Blame → Insights → Summary → Writers
```

| Stufe | Step (Paket) | Ergebnis |
|---|---|---|
| Window | `ResolveWindowStep` (`reader`) | `AnalysisWindow` (Commit, Beginn, Ende, `ReadWindow`) |
| History | `LoadHistoryStep` (`reader`) | `LoadedHistory`; Lesen, Mailmap und Anonymisieren sind **ein** Step, weil der Snapshot-Cache die Historie erst danach speichert (`CacheKey` bleibt) |
| Filter | `FilterCommitsStep` (`filter`) | `FilterResult` |
| Index | `IndexSourcesStep` (`index`) | `SourceSet` |
| Metrics | `FactsStep`, `ClassRowsStep`, `CouplingStep`, `PackageRowsStep` (`analyzer`) | `Facts`, Klassenzeilen, `CouplingResult`, Packagezeilen |
| Blame (nur mit `ownership_doa` oder `history_risk_score`) | `TextFilesStep` (`index`), `BlameKeysStep`, `BlameByAuthorStep` (`analyzer`), `BlameStep` (`reader`) | Textdateien, Cache-Schlüssel je Datei, Blame, Zeilen je Autor; vier Steps, weil keine Schicht Reader und Analyzer zugleich sehen darf |
| Insights | `InsightSteps.of(enabled)` (`analyzer`): `Ownership`, `HistoryRisk`, `WorkContext`, `ChurnBase`, `CommitRisk`, `ChurnSize`, `RepeatOffenders`, `BugfixStorms`, `CommitMessages`, `Features`, `Authors`, `AuthorGraphs`, `CollectInsights` | `InsightResults`; ein nicht aktivierter Insight hat keinen Step |
| Summary | `SummaryStep` (`analyzer`) | `Summary` |

Die Schlüssel von Model-Typen stehen in `pipeline/Keys.kt` (Stage-Objekte), die von Analyzer-Typen in `MetricsStage`, `InsightStage` und `SummaryStage`; nie in einer Step-Klasse. Warnungen laufen über einen `Warnings`-Sammler als Eingang. Weitere Klassen: `GitCli`, `GitLogReader` (paralleler `git log`), `HistoryBuilder`, `MessageFeatureExtractor`, `SnapshotCache`, `BlobReader`, `GitBlame`, `BlameCache` (`reader`); `Pseudonymizer` (`anonymizer`); `CommitFilter`, `PathFilter` (`filter`); `SourceIndex` (`index`); `ClassMetricsAnalyzer`, `PackageMetricsAnalyzer`, `CouplingAnalyzer`, `TruckFactorCalculator`, `CodeInsights`, `OwnershipInsight`, `HistoryRiskInsight`, `WorkInsights` (`analyzer`).

Die Subcommands `check`, `diff`, `offboard`, `scan`, `suggest-mailmap` liegen in `cli` und lesen die JSON-Berichte (`check`, `diff`, `offboard`, über `ReportReader`) bzw. die Historie.

## Facts (R1)

`FactsStep` baut aus den gefilterten Commits die Berührungen je Datei entlang der Renames (`FileHistory`) und daraus einmal `Facts`: `FileFacts` je Datei (Commits ohne Duplikate, Daten, Zeilen, Bugfixes, `AuthorStats`, Commits für das Coupling), `PackageFacts` (Vereinigung der Commits, nicht Summe der Klassen) und `CommitFacts` (Zähler für die Summary). Alle Metriken und Insights lesen `Facts`; nur `FactsBuilder` und `FactsStep` nutzen `FileHistory` und `Touch`, und `distinctBy {` steht nur in `FactsBuilder.kt` (beides Tests).

## Schichten (`ArchitectureTest`)

```
Root → Cli → Index → Reader, Filter, Analyzer, Export, Anonymizer, Pipeline → Config, Model
```

Erlaubt: Root nutzt Cli, Config, Model; Cli nutzt alle; Pipeline nutzt Config, Model; Reader nutzt Config, Pipeline, Anonymizer, Model; Filter nutzt Config, Pipeline, Model; Index nutzt Config, Pipeline, Reader, Filter, Model; Analyzer nutzt Config, Pipeline, Index, Model; Export nutzt nur Model; Anonymizer nutzt Config, Model; Config und Model nutzen nichts. Dazu: keine Zyklen zwischen Packages (zwei Regeln), Steps nur in `reader`, `filter`, `index`, `analyzer` und kein Step nutzt einen anderen, JGit nur in `reader`, kaml nur in `config`, POI nur in `ExcelWriter`, kotlinx.html nur in `HtmlReportWriter`, Clikt nur in `cli` und Root.

## Das Model und die Registry (R2)

Reine Daten: `HistoryCommit`, `FileChange`, `Identity`, `SourceFile`, `FileFacts`, die Zeilen der Tabellen, `Summary`, `AnalysisResult`, Laufmodelle (`ReadWindow`, `CachedHistory`, `FilterResult`, `SourceSet`, `Warnings`). Name, Typ, Einheit, Ebene, Kategorie und Beschreibung jedes Werts stehen in `model/Metric.kt` (Enum, ein Eintrag je Bedeutung, Description ohne Standardwert, `require` im `init`, D38). Gleiche Spaltennamen mit anderer Bedeutung (`commit_count` von Ticket und Autor) haben eigene Einträge mit demselben `id`.

## Writer

Jede Tabelle ist eine `TableDef` mit `Column(metric, value)`; Name und Typ kommen aus der Registry. CSV, JSON, Excel und HTML lesen sie. Die Legende `gitlens_metrics_legend` (immer, D40) wird aus den Spalten der geschriebenen Tabellen und den Summary-Feldern erzeugt. Eine Formatregel für Zahlen: `MetricText` (drei Nachkommastellen, HALF_UP, wirft bei nicht endlichen Werten, `rounded` für Excel, `jsonDecimal` für JSON, `percent` für Meldungen von `check` in ganzen Prozent). Schema-Version: `SCHEMA_VERSION = 1` (`TableWriters.kt`).

## Fehlerbehandlung

`AnalysisResult` ist versiegelt; ein `StepFailure` (leerer Zeitraum) und eine `GitException` werden zu `Failure` mit Exit-Code 1; ungültige Konfiguration endet vor jeder Ausgabe mit Exit-Code 1. Dateien, die nicht gelesen werden können, werden mit Warnung ausgelassen.
