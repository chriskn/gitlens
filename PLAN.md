# gitlens — Umsetzungsplan PoC v0.1

Stand: 2026-10-19
Begleitend zu `requirements.txt` und `research/LITERATURE.md`.

> **Historie (Stand 2026-11-26):** Dieser Plan beschreibt den PoC. Maßgeblich sind `PLAN-PRD.md` und das PRD. Abweichungen gegenüber diesem Text: Testframework nur **JUnit 5** (kein Kotest), Begriffe und Spaltennamen nach PRD (`snake_case`), Historie über `git log`-Subprozess statt JGit (D3).

---

## 1. Zielsetzung

CLI-Tool `gitlens` zur Analyse der Git-History eines ausgecheckten Branches.
Erzeugt Reports (HTML / JSON / CSV) analog zu `jarlens`, aber mit Fokus auf
Kollaborations-, Ownership- und Change-Metriken statt statischer Codestruktur.
Zweck: Risiko-Zonen aufspüren, Wissen sichtbar machen, Feature-Spur rekonstruieren.

## 2. Scope

**IN:**
- Ein lokales Git-Repo, ausgechecker Branch.
- Rename- und Mailmap-korrekte Analyse.
- Pseudonymisierter oder Klartext-Modus.
- Reports für Mensch (HTML + CSV), Maschine (JSON), CI (Exit-Code).

**OUT (bewusst):**
- Mehrere Branches / Branch-Vergleich.
- Mehrere Repos gleichzeitig (Ranking kommt später analog zu `jar-analysis`).
- PR-/Review-Daten (keine Plattform-Integration).
- Function-Level / X-Ray (bräuchte Sprach-Parser).
- Komplexitäts-Berechnung (nur optionaler Pluggable Input).
- LLM-Report (später).

## 3. Tech-Stack

| Bereich | Entscheidung |
|---|---|
| Sprache | Kotlin 2.x |
| Build | Gradle Kotlin DSL + `shadowJar` |
| Runtime-Annahme | JDK/JRE 21 vorhanden |
| Git-Zugriff | JGit (`org.eclipse.jgit`) |
| CLI | Clikt |
| JSON | kotlinx-serialization-json |
| YAML (Config) | Jackson Dataformat YAML |
| HTML-Report | Kotlinx HTML (self-contained, Assets inline) |
| Tests | JUnit 5 + Kotest Assertions |

## 4. Architektur

```
cli/           Clikt-Subcommands: scan, analyze, diff, check, suggest-mailmap
reader/        GitHistoryReader, BlameReader, Caching
model/         Commit, FileChange, Author, RepositorySnapshot, Analyses-DTOs
anonymizer/    MailmapReader, AuthorRegistry, Anonymizer
config/        GitlensConfig (gitlens.yml-Loader)
analyzer/      Pro Analyse eine Klasse, stateless, konsumiert RepositorySnapshot
export/        JsonExporter, CsvExporter, HtmlReportBuilder
```

Pipeline: `Reader → Anonymizer → [Analyzer*] → Exporter`.

**CLI-Rollenverteilung:**
- `scan` — nur Reader + Anonymizer, druckt Headline-Zahlen (Commits/Autoren/Dateien/Zeitraum) auf stdout. Kein Analyzer-Lauf, kein Exporter. Dient Smoke-Test und schneller Repo-Inspektion.
- `analyze` — volle Pipeline inkl. Analyzer und Exporter.
- `diff` / `check` / `suggest-mailmap` / `offboard` — konsumieren vorhandene `app-data.json` statt Reader neu zu triggern (siehe Phase 5).

HTML-Report und UI-Texte sind auf **Englisch** (jarlens-Konsistenz). Terminologie-Mapping (DE ↔ EN) in README.

## 5. Terminologie (festgelegt)

- **Truck Factor** (nicht "Bus Factor", auch nicht als Alias; bestätigt 2026-11-26).
- **Change Coupling** (nicht "Co-Change" / "Logical Coupling" / "Temporal Coupling").
- **MTBC** = *Mean Time Between Changes* pro Datei (Tage zwischen aufeinanderfolgenden Commits auf die Datei).
- CSV-Spalten im Code-Maat-Vokabular: `abs-churn`, `rel-churn`, `author-churn`,
  `main-dev`, `main-dev-doa`, `entity-ownership`, `fragmentation`, `soc`,
  `n-minor-contributors`, `n-major-contributors`.

## 6. Konfiguration — `gitlens.yml`

ConfigLoader + Default-Schema werden bereits in **Phase 0** angelegt (leere Config = alle Defaults), damit spätere Analyzer ihre Thresholds nicht nachrüsten müssen.

```yaml
exclude-paths: ["**/*.generated.*", "node_modules/**"]
include-paths: []
issue-key-patterns:
  - '[A-Z]{2,}-\d+'           # Jira
  - '#\d+'                    # GitHub/GitLab
  - 'GH-\d+'
feature-tags:
  "search": ["search", "query", "lucene"]
conventional-commits:
  types: [feat, fix, docs, style, refactor, test, chore, build, ci, perf, revert]
thresholds:
  big-bang-files: 20
  big-bang-lines: 1000
  short-message: 10
  ownership-major-cutoff: 0.05       # Bird: 5%
  truck-factor-coverage: 0.5
  co-change-max-files-per-commit: 20
  co-change-min-support: 5
  orphan-inactive-months: 12
  mtbc-stable-days: 90
  health-refactor: 3
  health-supervise: 6
anonymize:
  mode: off                           # off | pseudonymize | role-only
  salt-file: ".gitlens-salt"
```

## 7. Feature-Inventar

### MUST — Phase 3

| Analyse | Metriken |
|---|---|
| Grundmetriken | Commits, Churn (abs+rel), First/Last-Commit, Datei-Lifecycle, Autor-Lifecycle, MTBC, Code-Age-Cohorts |
| Ownership | Blame-Lines + DoA (Avelino), Major/Minor-Contributors (5%-Cutoff), Fragmentation (Shannon) |
| Truck Factor | DoA-basiert, pro Datei/Modul/Projekt, Orphans, Knowledge Islands, Expertise Gap, Successor-Vorschlag |
| Change Coupling | Support, Confidence (asym.), Lift, SOC; Default-Filter: Merges aus, Big-Bang-Commits aus |
| Feature Footprint | pro Issue-Key/Feature-Tag: Commits, Autoren, Dateien, Module, Zeitspanne |
| Commit Messages | Conventional-Commits-Typ/Scope, Issue-Keys, Hygiene-Flags, Big-Bang, Breaking-Changes, Co-Authored-By-Trailer |
| Code Health | Composite 0–10 pro Datei + Modul, Klassifikation OK/Supervise/Refactor |
| Offboarding | Was-wäre-wenn: Autor X → betroffene Dateien, neuer Truck-Factor |

### SOLL — Phase 5

| Analyse | Zweck |
|---|---|
| Hotspots | Churn × LoC; optional `--complexity-input <file>` für externe Signale |
| Repeat Offender | Dateien, überrepräsentiert in `fix:`-Commits |
| Co-Authorship-Graph | JSON (Cytoscape-kompatibel), keine UI im PoC |
| Social Gravity | Autor-Paare mit hohem gemeinsamen File-Touch aber selten gemeinsamen Commits |
| Commit Rhythm | Heatmap Wochentag × Uhrzeit, Nacht-/Wochenend-Flag |
| Churn Matrix | Autor × Autor: wer ändert wessen Code |
| Risk per Commit | Score aus Big-Bang + Autor-Neuheit + Hotspot-Touch + Nacht-Flag |
| Bug-Fix-Storm | Zeit-Cluster von `fix:` pro Datei |
| Delta-Analyse | `gitlens diff <report-a> <report-b>`: Trends zwischen zwei Reports |
| Threshold Check | `gitlens check` mit Exit-Code für CI/CD |

### Explizit v2 / NACH PoC

- Function-Level X-Ray (Tree-sitter-Parser).
- Virtual Code Review (PR-/Diff-Input).
- Natural Component Boundaries (Clustering auf Co-Change).
- Community-Detection auf Co-Author-Graph.
- LLM-optimierter Report (`--for llm`).
- Multi-Repo-Rankings (analog `jar-analysis`).

---

## 8. Phasen

### Phase 0 — Projekt-Skelett

**Ziel:** `java -jar gitlens-all.jar --version` läuft; leere `gitlens.yml` wird fehlerfrei geladen; `RepositorySnapshotBuilder` steht für Analyzer-Tests bereit.

Tasks:
- `build.gradle.kts` mit Kotlin 2.x, JDK 21, `shadowJar`-Plugin, Dependencies (JGit, Clikt, kotlinx-serialization-json, Jackson YAML, Kotlinx HTML, JUnit 5, Kotest).
- Modul-Layout anlegen (siehe Architektur).
- `gitlens` CLI mit Subcommand-Stubs: `scan`, `analyze`, `diff`, `check`, `suggest-mailmap`, `offboard`; globale Flags `--version`, `--help`, `-i`, `-o`, `--config <file>`.
- `ConfigLoader` + `GitlensConfig`-Datenklasse mit allen Default-Werten aus §6. Leere/fehlende YAML ergibt gültige Default-Config.
- `test-fixtures/RepositorySnapshotBuilder` als Kotlin-DSL (Commits/Autoren/FileChanges per Builder zusammensetzen), damit Analyzer ab Phase 3 ohne echtes Repo testbar sind.
- Grund-Logging (SLF4J simple).

### Phase 1 — Git-Reader + Modell

**Ziel:** `gitlens scan -i <repo>` druckt Zusammenfassung (n Commits, Autoren, Dateien, Zeitraum).

Tasks:
- Datenmodelle (`Commit`, `FileChange`, `Author`, `AuthorId`, `RepositorySnapshot`).
- `GitHistoryReader` mit JGit: RevWalk über HEAD, Merges per Default exklusiv.
- Pro Commit `DiffFormatter` mit `setDetectRenames(true)` + `DiffConfig` (Rename-Threshold 60%).
- `BlameReader` für aktuell existierende Dateien.
- Pfad-Filter (`--exclude-path`/`--include-path`) als Glob über `PathMatcher`.
- Zeitfenster-Filter `--since` / `--until` beim RevWalk.
- **Robustheit (nicht nachpolitur-fähig, muss hier passieren):**
  - Nicht-UTF-8-Commit-Messages: Fallback-Dekodierung via `Charset.forName("UTF-8").newDecoder().onMalformedInput(REPLACE)`.
  - Binärdateien: via JGit `RawText.isBinary` erkennen, aus Churn/Blame ausnehmen (Flag `isBinary=true` im `FileChange`-Modell belassen für Reports).
  - Shallow-Clone / fehlende History: Warnung + Weiterlauf, nicht Abbruch.
- Caching: Serialisiertes `RepositorySnapshot` in `.gitlens-cache/<repo-hash>/<head-sha>.json`,
  invalidieren per HEAD-SHA; Flag `--no-cache`. Pro-Commit-Caching (Merkle-ähnlich) ist dokumentierter Erweiterungspfad, nicht PoC-Scope.
- Progress-Ausgabe (JGit `ProgressMonitor`).
- **Performance-Budgets (Ziel, nicht hart):** auf 10k-Commit-Repo mit ~2k Dateien: Scan ≤ 60 s, Blame über alle existierenden Dateien ≤ 90 s, Peak-Heap ≤ 1 GB. Messung in Phase 6, Budget-Verfehlung in Phase 1 schon dokumentieren (nicht sofort optimieren).

### Phase 2 — Anonymizer + `.mailmap`

**Ziel:** `gitlens scan --anonymize` produziert stabile Pseudonyme (gleicher Salt → gleiches Pseudonym).

Tasks:
- `MailmapReader` (`.mailmap` aus Repo + optional `--mailmap <file>`).
- `AuthorRegistry` erzeugt kanonische `AuthorId` aus (name, email) via Mailmap.
- `Anonymizer` mit Modi `plain | pseudonymize | role-only`.
- Pseudonym = `author-<HMAC_SHA256(salt, authorId)[0..8]>`.
- Salt via `--anon-salt`, Datei `.gitlens-salt`, oder generiert und persistiert.
- `gitlens suggest-mailmap`: findet Autoren mit gleichem Namen und verschiedenen
  Mails (oder umgekehrt), druckt Vorschlags-Zeilen auf stdout.
- Doku-Kapitel: Unterschied Pseudonymisierung vs. echte Anonymisierung (DSGVO).

### Phase 3a — Walking Skeleton (End-to-End-lauffähig)

**Ziel:** `gitlens analyze -i <repo> -o out/` erzeugt bereits einen minimalen HTML + JSON + CSV — mit nur zwei Analyzern. Ab hier ist jede weitere Phase inkrementelle Breiten-Erweiterung, kein Big-Bang mehr.

Tasks:
- `BasicMetricsAnalyzer`:
  - Commits, Churn absolut + relativ (Churn/LoC, Churn/Alter).
  - First-/Last-Commit, Datei-Lifecycle-Events (added/renamed/deleted/resurrected).
  - Autor-Lifecycle (first-seen, last-seen, aktive Spanne).
  - MTBC pro Datei.
  - Code-Age-Cohorts pro Datei (Jahrestöpfe der aktuellen Zeilen aus Blame).
- `OwnershipAnalyzer`:
  - Blame-Ownership-% pro (Datei, Autor).
  - DoA-Formel: `3.293 + 1.098·FA + 0.164·DL − 0.321·log(1+AC)`.
  - Major- vs. Minor-Contributor (5%-Cutoff) + Counts pro Datei.
  - Fragmentation = Shannon-Entropie der Blame-Linien-Verteilung.
- `JsonExporter` v1 → `app-data.json` mit `metadata`, `summary`, `files[]`, `authors[]`. Vertrag stabil halten (spätere Phasen fügen Felder additiv hinzu).
- `CsvExporter` v1 → `files.csv` + `authors.csv` (Spalten laut §4-Exporter-Liste, soweit Daten vorhanden).
- `HtmlReportBuilder` v1 → `report.html`: Overview-Dashboard (Zählstände), Files-Tabelle (sortierbar), Authors-Tabelle. Self-contained. Nur das, was Phase 3a an Daten hat.

**Exit-Kriterium:** auf einem Realrepo (empfohlen: `gitlens` auf sich selbst) läuft `analyze` durch, Report öffnet im Browser, keine leeren Tabellen.

### Phase 3b — Analyzer-Breite (Commit-Insights + Kopplung)

**Ziel:** vier weitere MUST-Analyzer, Report wächst additiv mit.

Tasks:
- `CommitMessageAnalyzer`:
  - Conventional-Commits-Parser (Typ, Scope, Breaking-`!`, `BREAKING CHANGE:`-Footer).
  - Issue-Key-Extraktion über Regex-Liste aus Config.
  - Issue-Key-Dichte pro Autor/Modul/Monat.
  - Hygiene-Flags: zu kurz, `wip`/`fix`/`.`-only, leer.
  - Big-Bang-Finder: Commits mit > `big-bang-files` oder > `big-bang-lines`.
  - `Co-Authored-By:`-Trailer parsen → Pair-Programming-Statistik.
- `TruckFactorAnalyzer`:
  - Autor-"Owner" einer Datei wenn `DoA > 3.293 AND DoA > 0.75·max(DoA)`.
  - TF = min Zahl der Autoren, bei deren Entfernung > 50% Dateien verwaist sind.
  - Pro Datei + Modul + Projekt.
  - Orphans (Hauptautor inaktiv > N Monate).
  - Knowledge Islands (nur 1 Lifetime-Autor).
  - Expertise Gap (kein aktiver Haupt-Autor).
  - Successor-Vorschlag (Zweit-Owner pro Risiko-Datei).
- `ChangeCouplingAnalyzer`:
  - Default-Filter anwenden (Merges aus, Big-Bang-Commits aus, Min-Support).
  - Dateipaare: Support, Confidence (A→B, B→A), Lift.
  - Pro Datei: Sum of Coupling (SOC).
  - Top-N-Ranking + Threshold-Filterung.
  - **Output-Cap:** Export (JSON und CSV) nur Paare mit `support ≥ co-change-min-support` AND `confidence ≥ 0.5`, max. 5000 Paare — verhindert Multi-MB-CSVs auf großen Repos.
- `FeatureFootprintAnalyzer`:
  - Pro Issue-Key / Feature-Tag: Commits, Autoren, Dateien, Module, erste/letzte Berührung.
  - Nutzt Output des `CommitMessageAnalyzer`.
- Exporter erweitern: `change-coupling.csv`, `features.csv`, Report-Sektionen für Truck Factor, Change Coupling, Feature-Übersicht, Commit-Message-Insights.

### Phase 3c — Composite-Metriken

**Ziel:** die beiden abgeleiteten Analysen, die auf 3a/3b aufbauen.

Tasks:
- `CodeHealthScorer`:
  - Composite 0–10 pro Datei + Modul.
  - **Methode:** gewichteter Z-Score über Repo-Verteilung — nicht fixe Abzüge. Komponenten: `rel-churn`, `minor-contributor-count`, `1/truck-factor-der-datei`, `fragmentation`, `orphan-flag`. Jede Komponente → Z-Score innerhalb des Repos → gewichtete Summe → auf 0–10 skaliert.
  - Default-Gewichte: `rel-churn=0.3`, `minor-count=0.3`, `inv-TF=0.2`, `fragmentation=0.1`, `orphan=0.1`. Gewichte via Config `code-health.weights` überschreibbar.
  - Klassifikation nach Thresholds in Config: `≥6 OK`, `3–6 Supervise`, `<3 Refactor`.
  - **Kalibrierungs-Pflicht in Phase 6:** gegen 3 Realrepos checken, Gewichte ggf. anpassen, bevor als "stabil" annotiert.
- `OffboardingSimulator`:
  - Nicht als `--simulate-offboarding`-Flag auf `analyze`, sondern als eigenes Subcommand `gitlens offboard --input <app-data.json> --remove <authorId>[,<authorId>…]`.
  - Konsumiert vorhandenen Report (kein Reader-Rerun), berechnet neuen TF, listet jetzt-orphane Dateien, zeigt Nachfolger-Vorschläge.
  - Output: `offboarding-<ids>.json` + optional `offboarding-<ids>.html`-Snippet.

**Exit-Kriterium Phase 3 insgesamt:** alle MUST-Analysen in Report + JSON + CSV, Composite-Metrik dokumentiert als "unkalibriert bis Phase 6".

### Phase 4 — Report-Polish

**Ziel:** HTML-Report ist nicht nur korrekt, sondern **nutzbar**.

Tasks:
- Overview-Dashboard mit Headline-KPIs: Projekt-TF, Minor-Contributor-Count, Health-Verteilung, Top-5-Risiko-Dateien.
- Files-Tabelle: Farbcodierung nach Code-Health-Classification, Column-Filter, Pagination für große Repos.
- Change-Coupling-Matrix: interaktiv, Farbintensität = Support, Top-N aus 3b-Cap.
- Authors-Tabelle: Timeline, Hauptmodule, aktiv/inaktiv.
- Feature-Übersicht: pro Feature expandierbar.
- Commit-Message-Insights: Typ-Donut, Hygiene, Big-Bangs, Breaking-Changes.
- Offboarding-Section nur erzeugt wenn `offboard`-Subcommand lief.
- Self-contained: alle Assets inline, keine CDN-Calls.
- Update aller CSV-Spalten auf Code-Maat-Vokabular aus §5.

### Phase 5 — Analyzer SOLL

**Ziel:** Report und JSON um erweiterte Analysen ergänzt.

Tasks:
- `HotspotAnalyzer`:
  - Default: `churn × log(1+LoC)`, recency-gewichtet (exponentieller Decay).
  - Flag `--complexity-input <file>`: JSON `{path: complexity}` ersetzt LoC.
- `RepeatOffenderAnalyzer`:
  - Rangliste Dateien mit höchstem `fix:`-Anteil (min Commits-Threshold).
- `CoAuthorshipGraphAnalyzer`:
  - Knoten = Autoren, Kanten = gemeinsam berührte Dateien (Gewicht = Anzahl).
  - Export `coauthor-graph.json` (Cytoscape-Format).
- `SocialGravityAnalyzer`:
  - Pro Autor-Paar: `shared-files` vs. `co-commits`-Ratio.
  - Hohe Ratio = ungedeckter Koordinationsbedarf.
- `CommitRhythmAnalyzer`:
  - Histogramm 24 × 7 pro Autor und Projekt-Aggregat.
  - Flag auffälliger Nacht-/Wochenend-Anteile pro Autor.
- `ChurnMatrixAnalyzer`:
  - Autor × Autor: wie viele Zeilen hat A von B überschrieben (aus Blame-Deltas).
- `RiskPerCommitAnalyzer`:
  - Pro Commit: Score aus Big-Bang + Autor-Neuheit in Modul + Hotspot-Touch +
    Nacht-Flag + fehlendem Issue-Key.
- `BugFixStormAnalyzer`:
  - Pro Datei: 3+ `fix:`-Commits in Zeitfenster X = Storm, Rangliste.
- `DeltaAnalyzer` + `gitlens diff <report-a.json> <report-b.json>`:
  - Deltas für TF, Minor-Contributors, Hotspots, Code Health.
  - Neue vs. verschwundene Risiko-Dateien.
- `ThresholdChecker` + `gitlens check`:
  - Config-Thresholds auswerten, Report + Exit-Code (0 ok, 1 Verletzung, 2 Fehler).
- HTML-Report um neue Sektionen erweitern.

### Phase 6 — Smoke-Test + Polish

**Ziel:** Robust auf 3 Realrepos.

Tasks:
- Smoke-Test-Skript gegen `gitlens` (sich selbst), `jarlens`, ein mittelgroßes OSS-Repo (z.B. 10k+ Commits).
- **Code-Health-Kalibrierung:** Gewichte an den 3 Realrepos prüfen, Verteilung inspizieren (soll grob ⅓ / ⅓ / ⅓ auf OK/Supervise/Refactor landen, nicht alles grün oder alles rot), ggf. Default-Gewichte in §Phase 3c anpassen und `code-health.weights`-Default im Config-Schema.
- Verbleibende Fehlerpfade: nur-Merges-Repo, Submodules (dokumentieren: Submodule-Inhalte werden nicht traversiert).
- Performance-Messung gegen Budget aus Phase 1 (Scan ≤ 60s, Blame ≤ 90s, Heap ≤ 1 GB auf 10k-Commits); nachbessern wenn verfehlt.
- README (Usage, Flags, Beispiele, DE↔EN-Terminologie-Mapping), `gitlens.yml.example`.
- `--help`-Text pro Subcommand ordentlich.
- Versionsnummer 0.1.0, Release-Build.

### Phase 7a — Erweiterte Datei-Metriken

**Ziel:** `files.csv` und `app-data.json files[]` enthalten alle relevanten Datei-Metriken in einer Zeile — keine getrennten CSV-Dateien mehr nötig um ein vollständiges Bild zu bekommen.

**Kontext:** Bisher liegen Hotspot-Score, Repeat-Offender-Flag und Bug-Fix-Storm-Daten in separaten Strukturen. Commit-basierte Risikoscores existieren nur per Commit, nicht aggregiert auf Dateiebene. Committer-Listen fehlen völlig im File-Export.

Tasks:

**Neue Felder in `AppFile` / `files.csv`:**

| Feld | Quelle | Beschreibung |
|---|---|---|
| `distinctAuthors` | BasicMetrics/Commits | Anzahl unterschiedlicher Autoren die je diese Datei angefasst haben |
| `recentAuthors` | BasicMetrics | Autoren aktiv in letzten 12 Monaten (Config: `recent-months`) |
| `authorList` | BasicMetrics | Top-N Autoren-IDs sortiert nach Commit-Anteil (max. 10, Config) |
| `coCommitterCount` | CommitMessage | Distinct Co-Authors (via Co-Authored-By-Trailer) auf Commits dieser Datei |
| `hotspotScore` | HotspotAnalyzer | Bisher nur in `hotspots.csv`; jetzt auch in `files[]` und `files.csv` |
| `hotspotRank` | HotspotAnalyzer | Rang unter allen Dateien (1 = heißestes Hotspot) |
| `fixRatio` | RepeatOffenderAnalyzer | Anteil fix:-Commits (0.0–1.0); 0.0 wenn unter min-commits-Schwelle |
| `bugFixStormCount` | BugFixStormAnalyzer | Anzahl identifizierter Bugfix-Stürme |
| `avgCommitRisk` | RiskPerCommitAnalyzer | Durchschnittlicher Commit-Risiko-Score über alle Commits auf diese Datei |
| `maxCommitRisk` | RiskPerCommitAnalyzer | Höchster Einzel-Commit-Risiko-Score |
| `fileTruckFactor` | TruckFactorAnalyzer | Bereits intern vorhanden, aber nicht exportiert |

**CSV-Header Erweiterung** (`files.csv`):
```
entity,n-revisions,abs-churn,rel-churn,first-commit,last-commit,mtbc-days,
distinct-authors,recent-authors,author-list,co-committer-count,
main-dev,main-dev-doa,entity-ownership,fragmentation,
n-minor-contributors,n-major-contributors,
is-orphan,is-knowledge-island,file-truck-factor,soc,
hotspot-score,hotspot-rank,fix-ratio,bug-fix-storms,
avg-commit-risk,max-commit-risk,
health-score,health-class
```

**Keine neuen Analyzer** — nur Daten-Joins im Exporter. `AnalysisBundle5` bekommt Zugriff auf `RiskPerCommitResult` für den Datei-Aggregat.

Unit-Tests: `FileMetricsExportTest` — prüft dass alle neuen Felder korrekt befüllt werden (3 Szenarien: normal, `--no-blame`, leeres Repo).

---

### Phase 7b — Package-Rollup

**Ziel:** `packages.csv` und `app-data.json packages[]` — Aggregation aller Datei-Metriken auf Package-Ebene. Package = Verzeichnispfad der Datei (konfigurierbar: Roh-Pfad oder `src/main/kotlin/`-Strip für Java/Kotlin-Projekte).

**Kontext:** Packages sind die natürliche Brücke zu Architektur-Tools (jarlens `packages.csv`) und statischer Analyse. Package-Level erlaubt Fragen wie „welches Package hat den niedrigsten Truck Factor?" oder „wo wird am meisten geändert ohne klaren Eigentümer?".

Tasks:

**Neuer `PackageRollupAnalyzer`:**
- Leitet Package aus Dateipfad ab: Default = Parent-Verzeichnis; mit `--source-root src/main/kotlin` wird das Prefix abgeschnitten → ergibt FQN-ähnliches `com/example/service`
- Aggregiert pro Package alle Dateien:

| Feld | Aggregation |
|---|---|
| `package` | Verzeichnispfad |
| `depth` | Verzeichnistiefe |
| `fileCount` | Anzahl Dateien |
| `totalCommits` | Summe |
| `absChurn` | Summe |
| `relChurn` | Mittelwert |
| `distinctAuthors` | Union aller Datei-Autoren |
| `recentAuthors` | Union, aktiv letzte 12 Monate |
| `mainAuthor` | Häufigster Autor nach Commit-Anteil |
| `mainAuthorCommitShare` | Anteil des Haupt-Autors |
| `fragmentation` | Mittelwert über Dateien |
| `orphanCount` / `orphanRatio` | Summe / Rate |
| `knowledgeIslandCount` | Summe |
| `packageTruckFactor` | Min. Autoren um >50% der Dateien im Package zu decken |
| `hotspotScore` | Max über Dateien |
| `hotspotFileCount` | Dateien mit Score > Median |
| `avgFixRatio` | Mittelwert |
| `maxBugFixStorms` | Max über Dateien |
| `avgCommitRisk` | Mittelwert |
| `healthOkCount` / `healthSuperviseCount` / `healthRefactorCount` | Zählung |
| `dominantHealthClass` | Mehrheit |

**Package-Change-Coupling** (`PackageChangeCouplingAnalyzer`):
- Leitet aus existierendem `ChangeCouplingResult` ab: Dateipaar → Package-Paar
- Aggregiert Support/Confidence auf Package-Ebene
- Output: `package-coupling.csv` (Spalten: `package-a,package-b,support,confidence,file-pair-count`)
- Cap: max. 500 Paare (Package-Ebene viel kleiner als Datei-Ebene)

**Neue Output-Dateien:**
```
out/
├── packages.csv           ← neu
├── package-coupling.csv   ← neu
```

**`app-data.json` Erweiterung:**
```json
"packages": [
  {
    "package": "src/analyzer",
    "depth": 1,
    "fileCount": 15,
    "totalCommits": 340,
    "absChurn": 8200,
    "relChurn": 0.42,
    "distinctAuthors": 3,
    "recentAuthors": 2,
    "mainAuthor": "alice@example.com",
    "mainAuthorCommitShare": 0.71,
    "fragmentation": 0.28,
    "orphanCount": 1,
    "orphanRatio": 0.07,
    "knowledgeIslandCount": 3,
    "packageTruckFactor": 2,
    "hotspotScore": 142.3,
    "avgFixRatio": 0.18,
    "avgCommitRisk": 2.4,
    "healthOkCount": 10,
    "healthSuperviseCount": 3,
    "healthRefactorCount": 2,
    "dominantHealthClass": "OK"
  }
]
```

**HTML-Report:** neue Sektion „Packages" mit sortierbarer Tabelle (analog Files-Tabelle) + Package-Change-Coupling-Matrix.

Unit-Tests: `PackageRollupAnalyzerTest` (happy-path, flat repo ohne Packages, tief verschachteltes Layout), `PackageChangeCouplingAnalyzerTest`.

---

## 9. Abhängigkeits-Reihenfolge

```
0 → 1 → 2 → 3a → 3b → 3c → 4 → 6
                        ↓
                        5 → 4-Erweiterung → 7a → 7b
```

**Innerhalb Phase 3 fest:**
- 3a: `BasicMetrics → Ownership` (parallelisierbar nach den gemeinsamen Modell-Erweiterungen) → Thin-Slice-Exporter.
- 3b: `CommitMessage → FeatureFootprint` (FeatureFootprint hängt an CommitMessage), parallel dazu `TruckFactor → ChangeCoupling` (ChangeCoupling nutzt keinen TF, aber Reihenfolge im Report).
- 3c: `CodeHealth` (nutzt Output 3a + 3b) → `Offboarding` (eigenes Subcommand, konsumiert JSON).

Nach jeder Teilphase 3a/3b/3c **muss** `gitlens analyze` auf dem eigenen Repo durchlaufen und einen öffnbaren Report produzieren.

## 10. Report-Struktur (Übersicht)

```
out/
├── report.html                 # Mensch
├── app-data.json               # Maschine
├── files.csv                   # Phase 3a+; Phase 7a: erweitert
├── authors.csv
├── packages.csv                # Phase 7b: neu
├── change-coupling.csv         # ≤ 5000 Zeilen (Cap aus Phase 3b)
├── package-coupling.csv        # Phase 7b: neu, ≤ 500 Paare
├── features.csv
├── hotspots.csv                # Phase 5; Phase 7a: Felder auch in files.csv
├── coauthor-graph.json         # SOLL
├── offboarding-<ids>.json      # nur nach `gitlens offboard`
└── anon-mapping.json           # nur wenn --anonymize und nicht --no-mapping
```

## 11. Qualitätssicherung

- **Testdaten-Strategie:** `RepositorySnapshotBuilder`-DSL (Phase 0) für Unit-Tests. Jeder Analyzer bekommt mindestens 3 Fixture-Szenarien: Happy-Path, Edge (leer / 1 Autor), Pathologie (Mass-Rename, Binary, Orphan).
- Unit-Tests pro Analyzer parallel zur Implementierung (nicht nachgelagert). Phase 3a/3b/3c sind erst "fertig" wenn Analyzer + Tests + Report-Integration da sind.
- **Golden-Files** für End-to-End auf 1 kleinem synthetischen Repo (Phase 3a aufsetzen, pro Phase erweitern) + 1 echtem Mini-Repo. In Phase 6 um 2 größere Realrepos ergänzen.
- Reproduzierbarkeit: gleicher Input + gleicher Salt → bitgleicher JSON-Output (Floating-Point in Fragmentation/DoA deterministisch runden).
- `JsonExporter` hat ein **additives Schema-Vertrag**: Felder dürfen von Phase zu Phase hinzukommen, nie umbenannt/entfernt werden. Schema-Version in `metadata.schemaVersion`.

## 12. Risiken + Gegenmaßnahmen

| Risiko | Gegenmaßnahme |
|---|---|
| JGit-Performance bei großen Repos | Caching, Progress, `--since`-Default empfehlen, Performance-Budget in §Phase 1 |
| Rename-Tracking vergessen | explizit `DiffFormatter.setDetectRenames(true)` + Test |
| `.mailmap` vergessen | Default-Pfad lesen, `suggest-mailmap`-Tool als Hilfe |
| Change-Coupling-Noise | Default-Filter streng (Merges, Big-Bang-Commits), Output-Cap im Export |
| Change-Coupling-CSV explodiert | Export-Cap in Phase 3b (support/confidence/top-5000) |
| Churn ohne Normalisierung | immer absolute + relative Churn reporten |
| DSGVO-Fehlanspruch | Doku: Pseudonymisierung ≠ Anonymisierung |
| Code-Health-Score wirkt wissenschaftlich obwohl unkalibriert | Als "beta" markieren bis Phase-6-Kalibrierung, Gewichte in Config exponieren |
| Package-Ableitung aus Pfad fragil bei Custom-Layouts | `--source-root`-Flag; Default = Roh-Verzeichnispfad funktioniert immer |
| Package-Coupling-Matrix explodiert | Cap 500 Paare + gleicher Filter wie Datei-Coupling |
| Nicht-UTF-8 / Binaries crashen Reader | REPLACE-Decoder + `RawText.isBinary`-Filter in Phase 1 |

---

## 13. Nach-PoC-Agenda (nicht in Tasks)

- Function-Level X-Ray (Tree-sitter / Semantic).
- Komplexitäts-Berechnung integriert statt Pluggable.
- LLM-Report `--for llm`.
- Multi-Repo-Analyse + Rankings analog `jar-analysis`.
- Integration mit `jarlens` → echte Hotspots (Change × Komplexität).
- PR-/Review-Integration (GitHub, GitLab).
