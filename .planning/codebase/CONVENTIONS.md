# Regeln und Konventionen

**Diese Datei wandert mit jeder Regeländerung.** Ein Commit, der eine Regel, eine Absicherung oder ein Limit des Codes hinzufügt, ändert oder streicht, ändert diese Datei im selben Commit. Kein Werkzeug prüft das; Entwickler und PO tun es. **Stand:** 2026-12-01 (nach Phase 16, Plan 16-05; Release 0.3.0 steht aus).

## Die Regeln und was sie hält

**T** = ein Werkzeug bricht den Build, **Pa** = teilweise, **P** = nur Prosa, **geplant** = Plan nennt die Absicherung. Quellen: `PLAN-PRD.md`, `.planning/phases/16-architecture-rules/16-CONTEXT.md`, `ARCHITECTURE.md`, `TESTING.md`.

| # | Regel | Quelle | Gehalten von |
|---|---|---|---|
| 1 | Schichten: Root, Cli / Index / Reader, Filter, Analyzer, Anonymizer, Export / Pipeline / Config, Model; jede Schicht nutzt nur die erlaubten darunter. Seit 16-01: Pipeline nutzt Config und Model; Reader, Filter, Index und Analyzer nutzen Pipeline; Index nutzt zusätzlich Reader und Filter (sein Step liest Blobs und wendet den Pfadfilter an) | PLAN-PRD §3; `ArchitectureTest` | T |
| 2 | Export nutzt nur Model | PLAN-PRD §3 | T (Teil der Regel 1) |
| 3 | Keine Zyklen zwischen Packages, auf jeder Ebene (Schichten und alle Tiefen) | 16-CONTEXT | T: `ArchitectureTest` (zwei Slice-Regeln) |
| 4 | Library-Grenzen: JGit nur in `reader`, kaml nur in `config`, POI nur in `ExcelWriter`, kotlinx.html nur in `HtmlReportWriter`, Clikt nur in `cli` und Root | 16-CONTEXT | T: `ArchitectureTest`, eine Regel je Library; die Grenzen galten schon vor der Regel |
| 5 | Steps leben in `reader`, `filter`, `index`, `analyzer` und nutzen keinen anderen Step; Schlüssel von Model-Typen liegen in `pipeline/Keys.kt` (Stage-Objekte; die Blame-Kette `BlameStage` ist dort, weil ihre Steps in Reader, Index und Analyzer liegen), Schlüssel von Analyzer-Typen im Analyzer, nie in einer Step-Klasse. Ergebnistypen, die Steps verschiedener Schichten teilen (`ReadWindow`, `CachedHistory`, `FilterResult`, `SourceSet`), liegen in `model/RunModel.kt` | 16-CONTEXT (D37) | T: `ArchitectureTest` (Steps nur in `reader`, `filter`, `index`, `analyzer`; ein Step nutzt keinen anderen Step) |
| 6 | Die Pipeline hat typisierte Ergebnisse; Steps nennen ihre Eingänge; der `Pipeline`-Konstruktor prüft die Reihenfolge vor dem Lauf, der Runner lässt einen Step nur lesen, was er in `needs` nennt | D37 | T: `PipelineTest`; Schicht `Pipeline` (nutzt keine andere) im `ArchitectureTest`; die Steps selbst folgen in 16-01, Schritte 2 bis 5 |
| 7 | **Compute once (R1):** jede Metrik wird je Lauf einmal berechnet (`FileFacts`, `PackageFacts`, `CommitFacts` in `Facts`); alle anderen lesen sie; nur `FactsBuilder` und `FactsStep` nutzen `FileHistory` und `Touch` und entfernen doppelte Commits (`distinctBy`) | 16-CONTEXT | T für die Dateihistorie: `ArchitectureTest` (Abhängigkeit von `FileHistory`/`Touch`) und Quellscan nach `distinctBy {` außerhalb `FactsBuilder.kt`. P für die übrige Berechnung (andere Metriken, Roh-History in `Reader`/`Filter`); geplant 16-05 |
| 8 | Writer lesen nur: kein Rechnen, Aggregieren, Urteilen | 16-CONTEXT | T: Regel 2 sperrt Importe; `FormatEquivalenceTest` vergleicht die Werte aller vier Formate (Klassen, Package, Coupling, Churn-Größe); ein Quellscan im `ArchitectureTest` findet keine Summe, kein Mittel, kein Maximum und keine Gruppierung im Export (freigegeben: die zwei `maxOf` des Excel-Layouts) |
| 9 | **Descriptions am Model (R2):** Name, Beschreibung, Typ, Einheit je Spalte stehen in der Registry `Metric`; jede Metrik hat eine nicht leere Description (Konstruktor ohne Standardwert, `require` im `init`); `Column` liest die Metrik; die Legende wird daraus erzeugt | 16-CONTEXT (D38) | T: `MetricRegistryTest` (Description mit mindestens vier Wörtern, keine zwei gleich, keine interne Entscheidungsnummer `(D<n>)`, kein Verweis auf die nicht beschriebene Tabelle `gitlens_offboarding`; jede Metrik kommt in einer Tabelle, im Summary oder im Offboarding vor; Summary-Felder und Registry gleich, in Dateireihenfolge). Die Summary behält ihre `@SerialName`-Literale (Konstanten), der Test bindet sie an die Registry. Die Legende `gitlens_metrics_legend` (CSV, JSON, Excel-Sheet, HTML-Abschnitt; Spalten `table`, `column`, `type`, `unit`, `description`) kommt immer und listet jede Spalte der geschriebenen Tabellen und jedes Summary-Feld: `LegendTest`. README-Abgleich: Regel 13 |
| 10 | Eine Formatregel für Zahlen (`MetricText`: drei Nachkommastellen, HALF_UP, wirft bei nicht endlichen Werten; Anteil in Meldungen für Menschen als ganze Prozent, `MetricText.percent`) in CSV, JSON, Excel, HTML, Summary, `check`, `diff` | PRD §5; 16-04 | T: `MetricTextTest`, `ReportToolsTest` (Text der `check`-Meldungen) und ein Quellscan im `ArchitectureTest`: kein `String.format`, `DecimalFormat`, `setScale` oder Zahlformat außerhalb `MetricText.kt` (Hex mit `%02x` ist erlaubt). PO 2026-12-01: `check` bleibt bei ganzen Prozent, nicht drei Dezimalstellen |
| 11 | Der Output-Vertrag (Dateinamen, Spaltennamen und -reihenfolge, `SCHEMA_VERSION`) ändert sich nur mit ausdrücklicher Entscheidung; neue Spalten kommen hinten | PRD §3, §4 | Pa: Golden-Dateien `shop_classes.csv`, `shop_packages.csv` (`ClassTableTest`); Summary-Felder und Spalten bindet `MetricRegistryTest` an die Registry; Coupling, Insights und die anderen Formate hält der Vergleich zweier Jars (Regel 14), kein Test |
| 12 | Ausgabe ist deterministisch: gleicher Input, gleiche Bytes | PRD §5 | Pa: Golden-Test; `ReadingPipelineTest` (zwei Läufe geben dieselben Dateien Byte für Byte, außer der Erstellzeit im Workbook); `-Dgitlens.equivalence=true` prüft den Reader am echten Repo |
| 13 | Die README-Spaltenliste und die Registry nennen dieselben Spalten | D39 | T: `ReadmeColumnsTest` (beide Richtungen, die Tabelle als Ganzes, nicht Zeile für Zeile) |
| 14 | Ein Refactoring-Commit ändert keine Ausgabe; Refactoring und Feature nie im selben Commit | 16-CONTEXT | P; Beweis: `compare_outputs.py` (`.planning/phases/16-architecture-rules/`, mit Selbsttests) gegen ein Jar des alten Commits |
| 15 | Ausgabe-Eigenheiten bleiben, ein Fehler geht an den PO | 16-CONTEXT | P |
| 16 | detekt mit `maxIssues: 0` | Phase 17 | geplant (17) |
| 17 | Coverage-Gates, global und je Package, nur anheben | Phase 17 | geplant (17) |
| 18 | Der Hook führt detekt und Tests aus | Phase 17 | geplant (17); heute gibt es keinen Hook |
| 19 | Testdaten kommen aus dem `TestRepo`-Fixture (`fixtures/TestRepo.kt`) | `TESTING.md` | P |
| 20 | Keine Mutationstests | D42 | P (Entscheidung) |

## Benennung

- Dateien PascalCase `.kt`, benannt nach der Hauptklasse. Funktionen und Variablen camelCase, Funktionen beginnen mit einem Verb; Typen PascalCase; Konstanten UPPER_SNAKE_CASE.
- Spalten und Dateien des Outputs: `snake_case` (`gitlens_<name>`), Begriffe wie im PRD (Truck Factor, Change Coupling).
- Tests sind JUnit 5 mit AssertJ, benannt nach dem, was sie beweisen, eine Testklasse je Klasse, im gespiegelten Package.

## Sprache

Englisch im Report, im Code und in Commit-Nachrichten; Deutsch in Plänen, Entscheidungen und Kommentaren, die Plan-Abschnitte zitieren (so bisher in `PLAN-PRD.md` und im Code).

## Fehler

- `AnalysisResult` ist versiegelt (`Success`, `Failure(message, exitCode)`). Ungültige Konfiguration oder Optionen enden mit Exit-Code 1 vor jeder Ausgabe (`InvalidValueException`, Clikt). `GitException` wird zu `Failure`.
- Eine Datei, die nicht gelesen werden kann, wird mit Warnung ausgelassen, nicht als Ausnahme (`warnings` im Ergebnis und in der Ausgabe).

## Logging

slf4j ist eingebunden; der Lauf meldet Fortschritt und Warnungen über das Ergebnis, nicht über Logger-Aufrufe (bestätigt 2026-12-01: keine Klasse importiert slf4j oder ruft einen Logger auf; Phase 17 prüft das mit detekt).

## Kommentare

KDoc auf öffentlichen Klassen und auf Funktionen, deren Verhalten der Name nicht zeigt; ein Kommentar sagt warum, nicht was. Quellen von Formeln und Entscheidungen stehen als `PLAN-PRD §…` bzw. `D…` im Kommentar.

## Commits

- Typen: `feat`, `fix`, `test`, `refactor`, `perf`, `chore`, `docs`. Form `type(phase-plan): subject` (ab Phase 16; davor `type: subject`), Englisch; Release: `chore: release x.y.z` mit CHANGELOG und Version. Eine Aufgabe, ein Commit.
- Dateien werden einzeln gestagt, nie `git add .` oder `-A`. Nachricht in eine Datei und `git commit -F`. Push, Tag und Release nur, wenn der PO es sagt.
- Refactoring ändert keine Ausgabe (null Unterschiede im Vergleich mit dem alten Jar); Feature und Fix werden gegen die gewollten Unterschiede verglichen. Refactoring-Releases erhöhen die Patch-Nummer.
- Plan- und Phasendokumente liegen in `.planning/phases/<n>-<name>/`; die Zusammenfassung eines Plans listet die Commits.
