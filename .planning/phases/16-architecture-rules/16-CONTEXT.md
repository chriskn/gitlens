# Phase 16: Architektur-Regeln (compute once, Descriptions am Model, einheitliche Formatierung)

**Status:** umgesetzt 2026-12-01 (Pläne 16-01 bis 16-05, `16-SUMMARY.md`), nicht released. Offene Fragen stehen in der Liste unten und werden bei der Umsetzung geprüft. **Eingang:** `research/JARLENS-REVIEW.md` (Stand jarlens 0.16.0; jarlens hat die Befunde in seiner Phase 23 behoben und ist weiter die Vorlage), gegen den gitlens-Code am selben Tag geprüft (siehe unten). **Pläne:** `16-01` bis `16-05`. **Folgephase:** `17-tooling` (detekt, JaCoCo, Hook). **Abgelöst:** `PLAN-ARCH.md` im Root (Entwurf, Inhalt ist hier und in den Plänen aufgegangen).

## Warum
gitlens (0.2.0, rund 9.700 Zeilen) hat die strukturellen Regeln nur teilweise (ein ArchUnit-Layertest, kein Zyklen- und kein Library-Test) und die inhaltlichen Regeln gar nicht: Dieselben Werte werden an vielen Stellen neu berechnet, und die Spaltentexte stehen als Literale in `Tables.kt`, im README und im PRD. jarlens zeigt, wo das hinführt: Die inhaltlichen Regeln standen dort als Prosa und wurden genau an den Stellen gebrochen, die kein Werkzeug sieht (V1 und V2 im Review). Diese Phase führt zwei Regeln ein und sichert sie durch Tests, nicht durch Prosa.

- **R1 compute once:** Jede Metrik wird je Lauf genau einmal berechnet. Alle anderen Verbraucher lesen den Wert.
- **R2 Descriptions am Model, ein Format:** Name, Beschreibung, Typ und Einheit je Wert stehen an einer Stelle. Alle Writer, `check` und `diff` nutzen sie und `MetricText`.

## Vom PO entschieden (2026-12-01)
- **D37:** Typisierte Pipeline wie in jarlens (`Step`, `Stage`, `ResultKey`, Runner prüft die Reihenfolge vor dem Lauf). Die Facts sind ein Step darin. Preis: `AnalysisRunner.run` (rund 130 Zeilen, Zeilen 93 bis 226) wird zerlegt; das ist der größte Umbau der Phase und kommt deshalb zuerst (Plan 16-01), damit die Facts nicht zweimal angefasst werden.
- **D39:** Die README-Spaltenliste bleibt von Hand geschrieben. Ein Test prüft, dass jede Spalte der Registry dort vorkommt und umgekehrt. Kein Gradle-Generator.
- **D41:** detekt, JaCoCo-Gates und Hook kommen als eigene Phase 17 nach dem Erzwingen der Regeln, nicht in dieser Phase.
- **D42:** Keine Mutationstests (kein PIT), auch nicht als Messung.
- **Ablage:** jarlens-Layout unter `.planning/`; `PLAN-PRD.md`, `PLAN.md` und `Anforderungsdokument Gitlens.md` bleiben unverändert im Root (Historie bzw. Vertrag), der alte `STATE.md` liegt als `.planning/STATE-ARCHIVE.md`.

## Regeln, die gelten
- Refactoring-Commits ändern keine Ausgabe. Der Beweis ist ein Skript, kein Augenschein (Plan 16-01, Schritt 0). Refactoring und Feature nie im selben Commit; ein Fund unterwegs geht an den PO.
- Ein Commit je Aufgabe, Dateien einzeln gestagt, nie `git add .` oder `-A`. Commit-Form `type(16-0n): subject`, Englisch, Nachricht in eine Datei und `git commit -F`. Push, Tag und Release nur auf Zuruf.
- Vor jedem Commit `gradlew clean test` (volle Suite). Refactoring-Releases erhöhen die Patch-Nummer, Features die Minor-Nummer.
- Die Tests ändern sich in Refactoring-Commits nicht, außer sie zeigen eine Stelle, die der Commit entfernt. Neue Tests stehen in eigenen `test`-Commits und werden einmal an einem absichtlich falschen Fall rot gesehen (nicht committet).
- Der Output-Vertrag (Dateinamen, Spaltennamen und -reihenfolge, `SCHEMA_VERSION`) ändert sich nur durch ausdrückliche Entscheidung. Neue Spalten und Dateien werden hinten bzw. zusätzlich angefügt.

## Was die Vorbereitung ergab (nur gelesen, 2026-12-01)
**Bestätigt**
- `distinctBy { it.sha }` auf der Commit-Liste einer Datei steht in `ClassMetricsAnalyzer:37`, `PackageMetricsAnalyzer:18`, `OwnershipInsight:56`, `HistoryRiskInsight:31`, `CodeInsights:34, 60, 84` und, in der Form `distinctBy { c -> c.sha }`, `WorkInsights:169`. Das sind acht Stellen; eine Suche nach dem ersten Muster findet `WorkInsights` nicht.
- `ChurnSizeInsight` (`CodeInsights:34-39`) rechnet Commit-Zahl, Tage seit der letzten Änderung und mittleren Abstand neu, `RepeatOffendersInsight` (60-61) und `BugfixStormsInsight` (84) die Bugfix-Commits. Churn (`added + deleted`) steht in `HistoryRiskInsight:27`, `PackageMetricsAnalyzer:24` und `ClassMetricsAnalyzer:39-40`. `AuthorStats.of` wird in `ClassMetricsAnalyzer:38`, `PackageMetricsAnalyzer:19`, `HistoryRiskInsight:31` und `WorkInsights:169` gebaut.
- `AnalysisRunner:214` zählt die Bugfix-Commits für die Summary neu, `:193` die Commits mit Issue-Key. `run` verkettet `ownership_doa` und `history_risk_score` von Hand (147 bis 169).
- `cli/ReportTools.kt:12` hat ein eigenes `percent()` (`%.0f%%`). `Column` hat nur `name`, `type`, `value`. Die Spaltennamen sind Literale in `export/table/Tables.kt`, `Summary` trägt `@SerialName`-Strings ohne Beschreibung.

**Gegenüber dem Entwurf korrigiert oder ergänzt**
- Weitere Leser der Roh-History: `CouplingAnalyzer:46` und `WorkInsights:35, 152, 173`. Die Regel „kein Analyzer außer dem Facts-Step liest `history`“ muss sie einschließen.
- `SummaryWriter:27` baut das `JsonUnquotedLiteral` aus `MetricText.decimal`: keine eigene Rundung, aber dieselbe Zeile wie `TableWriters:80-81` (doppelter Code, kein doppelter Wert). `ExcelWriter:96-97` rundet über den Umweg `BigDecimal(MetricText.decimal(v))`; auch das nutzt `MetricText`, gehört aber als Zahlfunktion dorthin.
- Es gibt schon `ArchitectureTest` (ein Layer-Test über alle Pakete; Export darf nur Model nutzen, Analyzer nur Config, Index, Model) und Golden-Dateien (`src/test/resources/golden/shop_classes.csv`, `shop_packages.csv`, geprüft in `ClassTableTest`). Das Golden deckt nur Klassen und Packages eines kleinen Test-Repos ab, nicht Coupling, Insights, Summary, Excel und HTML. Es ersetzt den Vergleich zweier Jars nicht.
- `-Dgitlens.equivalence=true` (`EquivalenceTest`) prüft den Reader gegen ein echtes Repo, nicht die Ausgabe.
- Die README-Spaltentabelle beginnt bei Zeile 88, nicht 91.
- gitlens hat weder detekt noch JaCoCo noch einen Hook (`.git/hooks` hat nur die Beispiele). Das ist Phase 17.

**Nicht gelesen, zu prüfen beim Anfassen:** Einzelheiten in `OwnershipInsight`, `WorkInsights` (außer den genannten Zeilen), `Tables.kt` ab Zeile 90, `HtmlReportWriter`, `ReportReader`.

## Modell (Entwurf, Stand 2026-12-01; Code gibt es noch nicht)

Datenfluss: `FileFacts` → Zeilen (typisierte Data Classes wie heute) → `Column` → Writer. Die Registry ordnet jede Spalte ein und trägt ihre Description.

### Pipeline (Vorlage: jarlens `pipeline/Step.kt`, `Pipeline.kt`, `PipelineRunner.kt`, zusammen 169 Zeilen)

```kotlin
class ResultKey<T : Any>(private val name: String)            // eine Konstante je Ergebnis, Vergleich per Identität
interface Results { operator fun <T : Any> get(key: ResultKey<T>): T }

interface Step<T : Any> {
    val name: String
    val produces: ResultKey<T>
    val needs: Set<ResultKey<*>>
    fun run(results: Results): T                              // liest nur, was in needs steht
}
class StepFailure(override val message: String) : RuntimeException(message)
class Stage(val name: String, val steps: List<Step<*>>)
class Pipeline(val stages: List<Stage>, val input: PipelineInput)   // init prüft die Reihenfolge vor dem Lauf
sealed interface PipelineRun { class Completed(val results: Results); data class Failed(val step: String, val message: String) }
```

- Der `Pipeline`-Konstruktor prüft: jeder Schlüssel wird einmal erzeugt, jeder Eingang stammt vom Input oder von einem früheren Step. Der Runner lässt einen Step nur lesen, was er in `needs` nennt. Ein `StepFailure` stoppt den Lauf; `GitException` wird dazu, am Ende `AnalysisResult.Failure(message, 1)` wie heute.
- **Weggelassen gegenüber jarlens:** `StageMode.PARALLEL` (jarlens führt es auch nur sequentiell aus; gitlens parallelisiert schon im Reader).
- Schlüssel liegen in Stage-Objekten (`object Facts { val FILE_FACTS = ResultKey<FileFacts>("fileFacts") }`), nie in einer Step-Klasse, sonst kennt ein Step die Klasse eines anderen (Regel 5).

| Stufe | Step → Ergebnis | braucht |
|---|---|---|
| Window | `ResolveWindow` → `Window` (sha, Ende, `ReadWindow`) | Settings, Optionen |
| History | `LoadHistory` → `LoadedHistory` (Commits, Mapping, Zähler, `shallow`) | Window |
| Filter | `FilterCommits` → `FilteredHistory` | LoadedHistory |
| Index | `IndexSources` → `SourceSet` (Dateien, übrige Pfade, analysierter Commit) | Window |
| Facts | `BuildFacts` → `FileFacts` | FilteredHistory, SourceSet |
| Metrics | `ClassRows`, `PackageRows`, `Coupling` | FileFacts |
| Blame | `BlameStep` → `BlameData` (nur mit `--blame`) | LoadedHistory, SourceSet |
| Insights | je Insight ein Step → seine Zeilen | Facts, Rows, ggf. BlameData |
| Summary | `BuildSummary` → `Summary` | alles Nötige |

`LoadHistory` ist **ein** Step: Der Snapshot-Cache speichert die Historie erst nach Mailmap und Anonymisierung. Lesen, Mailmap und Anonymisieren zu trennen würde den Cache-Schlüssel berühren (Risiko in 16-01).

### Facts

```kotlin
data class FileFacts(
    val path: String,
    val commits: List<HistoryCommit>,            // dedupliziert, einmal je Lauf
    val commitCountTotal: Int, val commitCountWindow: Int,
    val linesAdded: Long, val linesDeleted: Long, val linesChurned: Long,
    val bugfixCommits: Int,
    val firstChange: LocalDate?, val lastChange: LocalDate?,
    val authors: AuthorSummary,                  // Hauptautor, Anteil, Mehrheitsautoren, Fractal Value, Anzahl
    val couplingCommits: Set<String>,            // sha-Menge unterhalb maxFilesPerCommit
)
```

Reine Daten, unveränderlich, keine Formel im Getter. Package-Facts entstehen im selben Step, weil sie aus der Vereinigung der Commits der Mitglieder folgen, nicht aus der Summe der Klassenwerte.

### Metrik-Registry

```kotlin
enum class MetricLevel    { CLASS, PACKAGE, COUPLING, COMMIT, AUTHOR, TICKET, SUMMARY }
enum class MetricCategory { CHANGE, FIXES, AUTHORSHIP, COUPLING, OWNERSHIP, RISK, WORK, PROVENANCE }
enum class MetricUnit     { COUNT, LINES, DAYS, RATIO, SCORE, TEXT, NONE }

enum class Metric(
    val id: String,                 // = Spaltenname, z. B. "commit_count_total"
    val type: ColumnType,           // existiert schon
    val unit: MetricUnit,
    val level: MetricLevel,
    val category: MetricCategory,
    val description: String,        // Pflicht, ohne Standardwert
) {
    COMMIT_COUNT_TOTAL("commit_count_total", INTEGER, COUNT, CLASS, CHANGE, "Distinct commits that touched the class in the read period"),
    BUGFIX_RATIO("bugfix_ratio", DECIMAL, RATIO, CLASS, FIXES, "bugfix_commit_count / commit_count_total"),
    // …
}

class Column<R>(val metric: Metric, val value: (R) -> Any?)   // Name und Typ kommen aus der Registry
```

**Jede Metrik hat eine Description. Das ist dreifach gesichert:**
1. Der Konstruktor hat keinen Standardwert; ein Eintrag ohne Description kompiliert nicht.
2. `init { require(description.isNotBlank() && description != id) }` lässt die Registry beim Laden scheitern, nicht erst ein Test.
3. Der Inventartest (16-03, Schritt 1) prüft, dass jede Tabellenspalte und jedes Summary-Feld einen Eintrag hat, und die Legende (`gitlens_metrics_legend`) gibt die Description jeder Metrik aus. Ein Eintrag, der in keinem Output vorkommt, ist nur mit ausdrücklicher Ausnahme erlaubt.

Inhalt der Description: was der Wert misst, die Formel oder Definition, die Einheit und, wo belegt, die Quelle (Literatur oder „eigene Wahl“ nach `research/METRICS-VERIFICATION.md`). Text und Quelle kommen aus README, PRD und METRICS-VERIFICATION; weicht einer vom Code ab, geht der Fall an den PO.

### Abweichungen von jarlens

- **Typisierte Zeilen statt `valuesOf(x)[Metric]`:** jarlens hängt die Werte als Map ans Ergebnis, gitlens behält Data-Class-Zeilen und verbindet sie über `Column` mit der Registry (kleinerer Umbau). Lücke: Eine Zeilen-Property ohne Spalte fällt dem Inventartest nicht auf, er prüft Spalten gegen die Registry, nicht Properties gegen Spalten. Ob 16-05 das per Namensvergleich (Java-Felder der Zeilenklassen gegen `Metric.id` in camelCase) schließt, wird dort anhand des Bestands entschieden; es gilt nur, wo die Namen übereinstimmen.
- **Eine Registry statt zwei (D38):** jarlens trennt `MetricMetadata` von `ValueDescriptor` für Namen, Status und Relationen. Hier gehören sie mit `level` und `category` in `Metric`, bis das nicht mehr passt. Auch Nicht-Metrik-Spalten brauchen dann eine Description.

## Übernommen als Vorgabe (2026-12-01, Einspruch bei der Umsetzung möglich)
- **D38:** Eine Registry (`Metric`) statt zwei wie in jarlens (`MetricMetadata` plus `ValueDescriptor`), bis Nicht-Metrik-Spalten (Namen, Status, Relationen) die Felder `level` und `category` unbrauchbar machen. Dann wird geteilt.
- **D40:** Die Legende (`gitlens_metrics_legend`) gehört immer zur Ausgabe, kein Flag.

## Offene Fragen, bei der Umsetzung geprüft
Sie blockieren den Start nicht. Jede wird am genannten Punkt gegen den Code beantwortet; eine Antwort, die den Plan ändert, geht an den PO, bevor weitergearbeitet wird.

| Frage | Geprüft in |
|---|---|
| Ändert der Wechsel auf `MetricText` die Meldungen von `check`/`diff` so, dass Skripte oder Tests sie maschinell lesen? Wenn ja, bleibt `%` als Einheit „Anteil“ mit dokumentierter Form | 16-04, Schritt 3 |
| Weicht ein README- oder PRD-Text von der Definition im Code ab? Dann geht der Fall an den PO, die Registry wird nicht angepasst | 16-03, Schritte 2 bis 4 |
| Schließt 16-05 die Lücke „Zeilen-Property ohne Spalte“ per Namensvergleich? | 16-05, Schritt 3 |
| Gelten die Library-Grenzen heute schon (JGit nur `reader`, kaml nur `config`, POI, kotlinx.html, Clikt)? Ein Verstoß wird gemeldet, nicht still verschoben | 16-05, Schritt 2 |
| Läuft der Scan nach Rechnen im Export ohne Fehlalarme? Sonst entfällt er | 16-05, Schritt 4 |
| Bleibt der Cache-Schlüssel (`CacheKey`) beim Zerlegen von `run` gleich? Test: Cache-Treffer und -Fehlschlag geben dieselbe Ausgabe | 16-01, Schritt 2 |
| Stimmen die nicht gelesenen Stellen mit dem Befund überein (`OwnershipInsight`, `WorkInsights`, `Tables.kt` ab Zeile 90, `HtmlReportWriter`, `ReportReader`)? | beim jeweiligen Umbau, 16-02 bis 16-04 |
| Rechnet ein Insight leicht anders als die Zeile (Tage bis Fensterende gegen Tage seit letztem Commit)? Der Unterschied bleibt, der PO entscheidet | 16-02, Schritte 4 bis 6 |
| Wie groß sind Laufzeit und Heap der Pipeline gegen 0.2.0? | 16-01 vor dem Release |
| Stimmt die Aussage in `CONVENTIONS.md` zum Logging (slf4j eingebunden, keine Logger-Aufrufe)? | 16-05, Schritt 5 |
| Gilt der Join mit jarlens 0.16.x unverändert (letzte Prüfung gegen 0.14.0)? | vor dem Release 0.3.0, `research/phase11/join_check.py` |
| `PLAN-ARCH.md` im Root löschen oder als Historie behalten? | PO 2026-12-01: gelöscht (Git-History) |

## Schnitt in Pläne

| Plan | Inhalt | Release |
|---|---|---|
| 16-01 | Vergleichswerkzeug und typisierte Pipeline (D37), Ausgabe unverändert | 0.2.1 |
| 16-02 | `FileFacts` als Step (R1), Ausgabe unverändert | 0.2.2 |
| 16-03 | Registry und Descriptions (R2 Teil 1); Legende als neue Ausgabe | 0.3.0 mit 16-04 |
| 16-04 | Einheitliche Formatierung (R2 Teil 2); `check`/`diff` formatieren wie die Reports | 0.3.0 mit 16-03 |
| 16-05 | Erzwingen: ArchUnit-Erweiterung, Konsistenz- und Wertetests, Doku-Pflege | keiner |

## Risiken
- Reihenfolge und Sortierung der Facts können Werte verschieben (`distinctBy` behält das erste Vorkommen). Gegenmittel: Vergleich nach jedem Commit, Facts nehmen die Reihenfolge der bisherigen Analyzer.
- Die Registry ist Pflegelast. Der Inventartest muss klare Meldungen liefern.
- Der Formatwechsel von `check` und `diff` ist die einzige gewollte Ausgabeänderung in den Plänen 16-01 und 16-02 sowie 16-04; die Meldungen könnten maschinell gelesen werden (zu prüfen).
- Falsche Annahmen über Stellen, die nicht gelesen sind (siehe oben).
