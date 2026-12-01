# Testen

**Stand:** 2026-12-01 (0.2.0)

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
| Export | Tabellen und Formate | `export/table/` |
| ArchUnit | Schichten (`ArchitectureTest`) | Root |

## Prüfungen je Commit

Die volle Suite (`gradlew clean test`). Es gibt keinen Hook, die Prüfung läuft von Hand.

## Prüfungen je Plan

**Refactoring-Pläne** ändern keine Ausgabe: den alten Jar mit `gradlew clean shadowJar` bauen (nie über `git stash`, die Aufgabe wäre „up to date“), außerhalb des Repos ablegen und `compare_outputs.py` (`.planning/phases/16-architecture-rules/`, wird in 16-01 Schritt 0 angelegt) gegen den neuen Jar auf denselben Eingaben laufen lassen: `-f csv,json,excel,html`, mit und ohne `--blame`, jede Datei Byte für Byte (xlsx je XML-Teil), stdout, stderr, Exit-Code; null Unterschiede, immer. Eingaben: das Test-Repo, gitlens selbst, `C:\workspace\examples\checkstyle`, vor einem Release `beam`. Je Commit eine Teilmenge, vor dem Release alles; dazu Laufzeit und Heap auf `checkstyle`.

**Feature-Pläne:** Vorher/Nachher auf denselben Eingaben, jede Abweichung erklärt; Invarianten unabhängig nachgerechnet (`research/phase11/join_check.py` für den Join mit jarlens).
