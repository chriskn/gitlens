# Testen

**Stand:** 2026-12-01 (nach 16-04, vor einem Release 0.3.0)

## Rahmen

JUnit 5 mit AssertJ (D35) und ArchUnit; kein Kotest, kein MockK. `gradlew test` läuft die ganze Suite. Tests nutzen echte Git-Repos, die `fixtures/TestRepo.kt` im Test-Verzeichnis anlegt; `gitlens.home` zeigt auf ein Test-Verzeichnis, nie auf das echte `~/.gitlens`. Es gibt weder JaCoCo noch detekt noch einen Hook (Phase 17).

Auf Anforderung (im Default aus): `-Dgitlens.equivalence=true` (`EquivalenceTest`, Reader gegen ein echtes Repo, rund eine halbe Minute) und `-Dgitlens.blame.bench=<repo>` (`BlameBenchTest`, Messung).

## Ebenen

| Ebene | Was sie beweist | Wo |
|---|---|---|
| Reader-Tests | Log-Parsing, Renames, Binärdateien, Nicht-UTF-8, Shallow-Clone, Blame, Caches | `reader/` |
| Filter, Index, Config, Anonymizer | je Klasse, Randfälle | `filter/`, `index/`, `config/`, `anonymizer/` |
| Metrik- und Insight-Tests | Werte auf kleinen Repos, von Hand geprüft: Klassen, Packages, Coupling, Ownership, Code- und Work-Insights | `analyzer/` |
| Golden | `gitlens_classes.csv` und `gitlens_packages.csv` des Test-Repos „shop“ Byte für Byte | `ClassTableTest`, `resources/golden/` |
| Kommandozeile und Insights | Optionen, Exit-Codes, Insight-Dateien | `CommandLineTest`, `InsightsCliTest`, `ReadingPipelineTest` |
| Berichtswerkzeuge | `check`, `diff`, `offboard`, `scan`, `suggest-mailmap` | `cli/` |
| Export | Tabellen, Formate (`FormatEquivalenceTest` vergleicht die Zellen aller vier Formate), Formatierer (`MetricTextTest`), Registry (`MetricRegistryTest`) | `export/table/` |
| Legende und README | `LegendTest` (jede Spalte der geschriebenen Tabellen und jedes Summary-Feld), `ReadmeColumnsTest` (README-Spaltentabelle gegen Registry) | Root |
| Pipeline und Facts | Reihenfolge, fehlender Eingang, Fehler eines Steps (`PipelineTest`); Facts gegen Handwerte (`FactsBuilderTest`); Cache-Treffer, -Fehlschlag und kein Cache geben dieselbe Ausgabe (`ReadingPipelineTest`) | `pipeline/`, `analyzer/`, Root |
| ArchUnit und Quellscans | Schichten, keine Zyklen, Steps, Library-Grenzen, nur `FactsBuilder` nutzt Touches und `distinctBy`, Zahlen nur in `MetricText`, kein Rechnen im Export (`ArchitectureTest`) | Root |

## Prüfungen je Commit

Die volle Suite (`gradlew clean test`). Es gibt keinen Hook, die Prüfung läuft von Hand.

## Prüfungen je Plan

**Refactoring-Pläne** ändern keine Ausgabe: den alten Jar bauen (nie über `git stash`: in einem zweiten Worktree des alten Commits mit `gradlew shadowJar`, das Jar außerhalb des Repos ablegen, den Worktree entfernen) und `compare_outputs.py` (`.planning/phases/16-architecture-rules/`) gegen den neuen Jar auf denselben Eingaben laufen lassen: `-f csv,json,excel,html`, `--no-cache`, Standardlauf, `--blame` und Insight-Teilmengen, jede Datei Byte für Byte (xlsx je XML-Teil), stdout, stderr, Exit-Code, dazu `--help`, `--version`, fehlendes Repo und leerer Zeitraum; null Unterschiede, immer. Je Commit nur auf gitlens selbst mit `--blame` (PO 2026-12-01), vor einem Release zusätzlich `checkstyle` und `beam` sowie Laufzeit und Heap (abwechselnd gemessen, die Startreihenfolge wechseln).

**Feature-Pläne:** Vorher/Nachher auf denselben Eingaben, jede Abweichung erklärt; Invarianten unabhängig nachgerechnet (`research/phase11/join_check.py` für den Join mit jarlens).
