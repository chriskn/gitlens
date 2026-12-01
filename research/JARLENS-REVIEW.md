# jarlens: Review gegen die eigenen Architektur- und Code-Vorgaben

Stand: 2026-12-01 (jarlens 0.16.0, `C:\workspace\jarlens`)
Zweck: Vorlage für gitlens. Was ist an jarlens übernehmbar, was nicht. Begleitend zu `.planning/phases/16-architecture-rules/` (früher der Entwurf `PLAN-ARCH.md`, am 2026-12-01 gelöscht, nur noch in der Git-History).

> **Historie:** gitlens hat die Lehren in Phase 16 umgesetzt (`.planning/phases/16-architecture-rules/`); das Dokument wird nicht mehr gepflegt.

> **Nachtrag 2026-12-01:** jarlens hat die Befunde in seiner Phase 23 behoben (0.16.1): V1, V2, V4, V5, V6 (Test), V7 (ArchUnit-Regel 2b), tote Parameter und die widersprüchlichen Dokumente; V3, V8 und V9 sind zurückgestellt bzw. akzeptiert. Die Zahlen und Zeilen unten sind der Stand vor der Korrektur. Maßgeblich für die Übernahme ist jarlens' `.planning/codebase/CONVENTIONS.md` (lebende Regeldatei) und `.planning/phases/23-review-findings/`.

> **Grenzen der Prüfung:** Reine Leseprüfung durch einen Explore-Agenten. Es wurden weder Builds noch Tests ausgeführt. Zeilennummern stammen aus den Quellen zum Prüfzeitpunkt und sind nicht per Lauf bestätigt. Vor einer Übernahme einzelner Befunde in andere Dokumente die Stelle prüfen.

---

## 1. Herkunft der Regeln

jarlens hat kein `CLAUDE.md` für den Code (es beschreibt nur das GSD-Tool). Die Regeln stehen in `.planning/codebase/` (`ARCHITECTURE.md`, `STRUCTURE.md`, `TESTING.md`, `CONVENTIONS.md`) und in den Phasen-Kontexten `18-CONTEXT.md` (Architektur-Refactoring), `19-CONTEXT.md` (Writer) und `20-CONTEXT.md` (Judgment), dazu `STATE.md`. Entscheidungen heißen dort Q1 bis Q16 (18-CONTEXT §9), ArchUnit-Regeln 1 bis 7 und datierte „PO decisions“. Es gibt keine D1..Dn-Nummern.

## 2. Regelkatalog und Durchsetzung

Legende: **T** = Tool bricht den Build, **Pa** = teilweise, **P** = nur Prosa.

| # | Regel | Quelle | Durchsetzung |
|---|---|---|---|
| 1 | Schichten: cli → export / analyzer → parser / reader → filter → pipeline → model, nur von oben genutzt | ARCHITECTURE; `ArchitectureTest` Regel 1 | T |
| 2 | Keine Zyklen zwischen Top-Level-Packages | Regel 2 | T, nur Top-Level |
| 3 | Model nutzt nur sich selbst, JDK, kotlin, JGraphT, Annotationen; kein kotlinx.serialization im Model | Regeln 3a, 3b | T |
| 4 | Library-Grenzen: ASM nur reader/parser, JGraphT nur model.graph/analyzer, kaml nur `ThresholdLoader`, POI nur Excel-Klassen, kotlinx.html nur `HtmlReportGenerator` | Regeln 4a bis 4e | T |
| 5 | Nur model, analyzer, export, cli nutzen `model.thresholds` | Regel 5 | T |
| 6 | Steps liegen in reader/parser/analyzer und nutzen keinen anderen Step | Regel 6 | T |
| 7 | export nutzt kein anderes jarlens-Package außer model | Regel 7 | T |
| 8 | **Compute once:** jede Metrik steht in `MetricMetadata` mit genau einer Ebene und Kategorie, wird einmal in `analyzer.metrics.*Metrics` berechnet, alle Ausgaben lesen die angehängten Werte | 18-CONTEXT §2, §6 | P (teils durch Tests) |
| 9 | Exporter lesen nur: kein Rechnen, Aggregieren, Urteilen | 19-CONTEXT; ARCHITECTURE | Pa: Regel 7 sperrt Imports, aber keine Arithmetik im Writer |
| 10 | Urteilen nur im Judgment-Schritt, Exporter mappen nur auf Farben und Texte | 18-CONTEXT §7 | P |
| 11 | Keine Schwellwert-Zahl im Code, jeder Regelwert steht in `default-thresholds.yaml` | 18-CONTEXT §7; 20-CONTEXT Entscheidung 4 | P (nur `MagicNumber`, in Schlüsseldateien unterdrückt) |
| 12 | Descriptions und Spaltentexte aus `MetricMetadata`, `ValueDescriptor`, `MetricText`; jede Spalte einmal in den Rows-Objekten; neue Spalten hinten anhängen; Bedeutungsänderung erhöht `schemaVersion` | STRUCTURE; ARCHITECTURE; STATE | Pa: `MetricInventoryTest`, `CrossFormatConsistencyTest` |
| 13 | Model ist reine Daten, Formeln raus aus den Gettern | 18-CONTEXT §6; CONVENTIONS | P |
| 14 | Pipeline: typisierte Ergebnisse, nicht persistiert, Steps nennen ihre Eingänge, Runner prüft die Reihenfolge | ARCHITECTURE; 18-CONTEXT §5 | T |
| 15 | Refactoring-Commits ändern keinen Output, Refactor und Feature nie mischen, feste Commit-Typen | 18-CONTEXT §8 | P |
| 16 | Coverage-Gates (global und pro Package), nur anheben | TESTING; `build.gradle.kts` | T |
| 17 | detekt `maxIssues: 0`, Pre-Commit-Hook | CONVENTIONS | T lokal; kein CI; Hook führt nur detekt aus |
| 18 | Größenlimits (Klasse 600, Methode 60, Funktionen 11, Parameter 6/7, CC 15, Verschachtelung 4, Zeile 120) | `detekt.yml` | T, aber siehe V3 |
| 19 | Testdaten aus `testdata/TestData.kt`-Buildern | TESTING | P |
| 20 | KDoc auf öffentlichen Klassen, „no null returns“, „no varargs“ | CONVENTIONS | P, großteils veraltet |
| 21 | Output-Stabilität: Wert-Eigenheiten bleiben, Bugs gehen an den PO | 18-CONTEXT §3 | P (Golden-Test am 2026-11-20 gelöscht) |

## 3. Befunde, nach Gewicht

### Hart

**V1: HTML-Writer rechnet Package-Metriken neu.** `export/html/HtmlReportGenerator.kt:1544-1596` und `6244-6251` bilden pro Package-Zeile Durchschnitt und Maximum von WMC, LCOM4, Methoden-CC und Instructions mit `.average()`, `.maxOfOrNull`, `.sum()`. Die Registry hat dafür bereits `AVG_CLASS_WMC`, `MAX_CLASS_WMC`, `AVG_LCOM4`, `MAX_METHOD_CC_PKG`, `TOTAL/AVG/MAX_INSTRUCTION_COUNT_PKG` (`MetricMetadata.kt:512-566`). Verletzt 8, 9, 12. Kein Tool fängt es: Regel 7 prüft nur Imports, und der Konsistenztest greift nur, solange beide Rechnungen übereinstimmen.

**V2: `analyzer/ViolationDetector.kt:151-157` rechnet den CBO-Durchschnitt pro Package neu,** obwohl `AVG_CBO_PKG` existiert (`MetricMetadata.kt:722`). Dazu `Severity.MEDIUM` als Literal. Verletzt 8 und 11.

**V3: Größenregeln formal erfüllt, inhaltlich nicht.** `HtmlReportGenerator.kt` hat rund 6.400 Zeilen, davon rund 4.000 (2171 bis 6203) als ein Raw-String-JavaScript-Block in `renderScript`. Die Klasse trägt `@Suppress("LargeClass","TooManyFunctions")`, dazu acht `LongMethod`-Unterdrückungen mit „naturally verbose“. Insgesamt 38 `@Suppress` in `src/main`. detekt sieht in Raw-Strings nichts, die 4.000 JS-Zeilen sind ungeprüft (gleiches gilt für `ReportStyles.kt`, 54 Zeilen über 120 Zeichen).

### Drift

**V4:** `export/table/ClassRows.kt:80-82` zählt protected, package-private und private Methoden im Writer, obwohl `PROTECTED_METHOD_COUNT`, `PACKAGE_PRIVATE_METHOD_COUNT`, `PRIVATE_METHOD_COUNT` existieren. Zeilen 14 bis 16 wiederholen deren Beschreibungen als Literale. `cls.methods.size` (Zeile 78, auch `HtmlReportGenerator.kt:1974`) umgeht `METHOD_COUNT`.

**V5:** Regelwerte als Konstanten im Analyzer statt in den Thresholds: `ReportSummaryCalculator.kt:299-300` (`MIN_CLASSES_ZONE_OF_PAIN = 5`, `MIN_CLASSES_DEPENDENT = 3`), `ViolationDetector.kt:393` (`TOP_CRITICAL_COUNT = 10`). Die Zahlen stehen zusätzlich im README (Zeilen 379/380). Widerspricht 18-CONTEXT §7.

**V6:** Rund 73 `"Name" to "Beschreibung"`-Literale in `export/table/*Rows.kt` und `SummaryReport.kt` (u. a. ViolationRows 18, CycleComponentRows 16, DependencyRows 15, SummaryReport 15). Nur Metriken und `ValueDescriptor`s liegen am Model. Die Tabellen aus 0.15.x (nodes, cycle-members, external-dependencies, synthetic-methods) haben keinen Descriptor, `MetricInventoryTest` kann sie nicht prüfen. Violation-Texte („Class has CBO of …“, `impact`, `suggestion`) sind Literale in `ViolationDetector.kt:117-148`.

**V7:** Sub-Package-Zyklen unbewacht. Regel 2 schneidet nur Top-Level. `model` ↔ `model.graph`, `model.dsm`, `model.thresholds` importieren sich gegenseitig. README und 20-CONTEXT nennen „vier Parent/Child-Zyklen“, bekannt und geduldet, aber nichts schlägt an. Zwischen den Top-Level-Packages gibt es keine Zyklen.

**V8:** Model nicht ganz reine Daten. `Method.kt:36-70` (`parameterCount`, `isKotlinDataClassGenerated` per Regex, `isLambda` per Namensregel) und `Class.kt:27` (`coarseType`). Das sind Eigenschaften und Klassifikationen, die 18-CONTEXT erlaubt, aber die Namensregeln stehen quer zu STATE [16] („Method kinds come from the bytecode shape, never names“).

**V9:** Auswahl und Ranking im Writer: `GraphDataBuilder.kt:83-100` („Top-N most coupled“, `sortedByCoupling`). 18-CONTEXT §12 ordnet Rankings den Perzentilen zu. Im HTML fließen nur 8 `thresholds.js(...)`-Aufrufe in rund 4.000 Zeilen JS.

### Grauzone

- `JarSummary` und `JarSummaryCalculator` bilden 35 `jarValues` ein zweites Mal ab (kein Neurechnen, aber eine Parallelstruktur zur Registry).
- Tote Parameter mit `@Suppress("UnusedParameter") // Reserved for future use` (`HtmlReportGenerator.kt:125`, `:212`, `DsmClusterer.kt:89`).
- `DsmDataBuilder.kt:28` kündigt einen Umzug „in 18-03 step 4“ an. Phase 18 ist abgeschlossen, die DSM-Daten entstehen weiter im Export.

## 4. Doku, die dem Code widerspricht

- `CONVENTIONS.md` (2026-02-07) ist fast komplett veraltet: nennt `BytecodeParser`, `ClassAnalyzer.enrich…`, `GraphDataBuilder` im Export, Formeln als Getter in `Class.kt`, „Logging: not used“, „no varargs, no null returns“. Seit 0.10 nicht mehr gepflegt.
- `STRUCTURE.md` und `ARCHITECTURE.md` (Stand „0.10.0 in progress“) kennen `Percentiles`, `DistributionCalculator`, `ReviewCandidateCalculator`, `ExternalDependencies`, `RunInfo`, `NodeRows`, `SyntheticMethodRows`, `CycleMemberRows` und die Threshold-Abschnitte `distributions` und `reviewCandidates` nicht. Der Code steht bei 0.16.0.
- README: Zeile 98 nennt `--html` (seit 0.13.0 entfernt, Zeile 79 sagt `--format html`), Zeile 577 `analysis.json` (seit 0.9.0 weg), Zeile 696 `app-data.json` und Server-Report (seit 0.9.0 weg).
- `TESTING.md` nennt „1,400+ tests“ (veraltet).
- `STATE.md` widerspricht sich bei der Version („Phase 21 complete (0.11.0)“ gegen „0.16.0“) und trägt überholte Blöcke (Phase 12 bis 14, „48 plans completed“).
- `18-CONTEXT.md` steht auf „planned, not started“ und führt Judgment als Pipeline-Stage, im Code ist es ein zweiter Schritt auf dem Ergebnis (`withJudgment`).
- `CLAUDE.md` behauptet „No automated test suite“, es gibt aber 109 Testdateien.
- Untracked im Repo-Root: `jarlens-bug-dollar-classes-external.md` (Bug seit 0.15.2 behoben), `relf-report/`. `src/test/resources/jarlens.jar` ist ein getracktes echtes JAR. Der Agent war sich bei `hibernate-core-7.3.0.CR2.jar` im Root nicht sicher, ob es getrackt ist.

## 5. Gesamtbild

jarlens hält die **strukturellen** Regeln gut ein: Schichten, Library-Grenzen, reines Model, Step-Disziplin und „export sieht nur model“ sind ArchUnit-Tests ohne eingefrorene Verstöße, dazu eine typisierte Pipeline mit Reihenfolgen-Check und Coverage-Ratchets.

Die **inhaltlichen** Regeln (compute once, Writer rechnen nicht, Descriptions am Model, keine Schwellen im Code) sind nur Prosa. Sie werden in Analyzer und Tabellen-Writern weitgehend eingehalten und genau dort gebrochen, wo Tooling blind ist: im 6.400-Zeilen-HTML-Writer und im Detector. V1 und V2 zeigen das Muster: die Registry berechnet denselben Wert, und Writer oder Detector rechnen ihn noch einmal.

## 6. Übernahme nach gitlens

**Übernehmen**
- Layered-ArchUnit-Test als Daten (Map von Regelbeschreibung zu Regel), einschließlich „Steps nutzen keine anderen Steps“.
- Library-Grenzen-Muster (`library(pkg, allowedClasses)`), das Kotlin-Datei-Fassaden und Nested Classes mitmatcht.
- Regel 7: „export nutzt nur model“. Eine Zeile, bringt den meisten Nutzen.
- Metrik-Registry mit Ebene und Kategorie, `ValueDescriptor` für Nicht-Metriken, Rows-Objekte, die jede Spalte einmal für alle Formate definieren.
- Typisierte Pipeline mit Reihenfolgen-Prüfung vor dem Lauf.
- Coverage-Gates plus Per-Package-Baseline als Ratchet.
- Thresholds als Daten (YAML) mit Test, der die Bänder festhält.
- `MetricText` als einzige Formatregel, `ExcelCells` für Excel-Formate.

**Nicht übernehmen**
- „Compute once“ und „Writer rechnen nicht“ nur als Prosa. Stattdessen ein Test, der jeden Ausgabewert gegen die Registry prüft.
- Eine Präsentationsdatei mit eingebettetem Raw-String-JS. JS und CSS gehören in Resource-Dateien.
- Den Zyklentest nur auf Top-Level-Packages. Er muss alle Ebenen abdecken.
- Regelwerte als Konstanten mit „in-sample“-Etikett im Code.
- Die Doku-Aufteilung: eine veraltete Konventionsdatei, überholte Roadmap-Blöcke und ein falsches `CLAUDE.md`. Eine lebendige Regeldatei, die bei jeder Regeländerung mitwandert.
- Den Hook ohne Tests und das Fehlen von CI.
