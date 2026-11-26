# Anforderungsdokument (PRD): Gitlens

**Version:** 1.1  
**Datum:** 22\. November 2026 (Version 1.0), 26\. November 2026 (Version 1.1)  
**Technologie-Stack:** Kotlin (JVM), eigenständiges CLI-Werkzeug  
**Kontext:** Evolutionäre Source-Code-Archäologie (komplementäre Erweiterung zu **Jarlens**)

---

## 1\. Übersicht & Zielsetzung

### 1.1 Ausgangslage & Motivation

Das bestehende Werkzeug **Jarlens** analysiert kompilierte Java-Archive (`.jar`\-Files) und ermittelt strukturelle Architektur- sowie Code-Qualitäts-Metriken (CK-Metriken, OO-Metriken, Dependency Structure Matrix, Abhängigkeitsgraphen) auf Package-, Klassen- und Methodenebene.

Da **Jarlens** auf Bytecode arbeitet, besitzt es einen systembedingten blinden Fleck hinsichtlich der **zeitlichen Evolution** und **sozialen Dynamik** des Quellcodes. Schlecht strukturierter Code, der über Jahre nicht angefasst wird („schlafende Riesen“), muss im Rahmen einer Legacy-Modernisierung anders bewertet werden als komplexe Komponenten, die wöchentlich geändert werden und nur einer einzigen Person bekannt sind.

### 1.2 Rolle von Gitlens

**Gitlens** ist ein eigenständiges, in **Kotlin** entwickeltes Kommandozeilen-Werkzeug, das ein lokales Git-Repository analysiert und historische, evolutionäre sowie soziale Metriken extrahiert.

Die Zusammenführung mit den Ergebnissen von **Jarlens** erfolgt **extern** (z. B. über DuckDB, Python, Neo4j oder ein BI-Tool). **Gitlens** stellt hierfür standardisierte Exporte mit deterministischen Join-Keys auf beiden Granularitätsebenen (**Package, Klasse**) bereit. Eine Methoden-Ebene gibt es nicht (Entscheidung 2026-11-26).

### 1.3 Änderungen gegenüber Version 1.0 (Stand 26\. November 2026)

* **Begriffe:** Truck Factor und Change Coupling. Dateien `gitlens_change_coupling_*`, Config-Block `changeCoupling`.  
* **Zeitraum:** `--since` und `--until` ohne Default (volle Historie), Dauerformat `90t`, `20w`, `6m`, `2j` oder Datum, `*_total` relativ zum gelesenen Zeitraum, `window_start_date` leer ohne `since`.  
* **Muster:** Bugfix-, Ignore- und Ticket-Key-Muster stehen in der Konfiguration, ungültige Ausdrücke beenden den Lauf. CLI: `--bugfix-pattern`, `--issue-key-pattern`.  
* **Methoden-Ebene entfällt** (3.2, `methods:`, Methoden-Join, X-Ray-Laufzeit). Neu: Rückfall-Join über den Dateinamen (4.1).  
* **Spalten:** neu `class_majority_authors`; umbenannt `net_lines_changed` → `lines_churned`, `age_days` → `days_since_first_commit`, `package_bus_factor` → `package_majority_authors`; neu definiert `active_authors_ratio` (mit `analysis.activeAuthorPeriod`) und `lines_churned`; `coupling_degree` mit Durchschnitt statt Minimum.  
* **Summary:** zusätzlich `bugfix_commits_matched`, `commits_with_issue_key_ratio`, `commits_filtered_out_by_reason` und `coupling_commits_excluded`; vollständige Liste in `PLAN-PRD.md` §2.9.  
* **`maxFilesPerCommit`** wirkt nur auf Change Coupling. **Zeitbasis** ist das Committer-Datum in UTC. **Weitere CLI-Optionen** (Insights, Anonymisierung, Cache, Muster) stehen in `PLAN-PRD.md` §2.8.  
* **Begründungen und Quellen:** `PLAN-PRD.md` (Entscheidungen D12 bis D32) und `research/METRICS-VERIFICATION.md`.

---

## 2\. Systemkontext & CLI-Schnittstelle

### 2.1 Kommandozeilen-Aufruf

```sh
gitlens -i <PFAD_ZUM_GIT_REPO> -o <PFAD_ZUM_OUTPUT_VERZEICHNIS> [OPTIONEN]
```

### 2.2 CLI-Parameter

| Flag (Kurz) | Flag (Lang) | Pflicht | Beschreibung | Standardwert |
| :---- | :---- | :---- | :---- | :---- |
| **`-i`** | **`--input`** | **Ja** | Pfad zum lokalen Git-Repository (muss ein gültiges `.git`\-Verzeichnis enthalten). | – |
| **`-o`** | **`--output`** | **Ja** | Zielverzeichnis für die generierten CSV- und JSON-Dateien (wird angelegt, falls nicht vorhanden). | – |
| `-c` | `--config` | Nein | Pfad zu einer YAML-Konfigurationsdatei (`gitlens.yml`). | `<input>/gitlens.yml` (falls vorhanden) |
| `-s` | `--since` | Nein | Beginn des gelesenen Zeitraums: Dauer vor dem analysierten Commit (`90t`, `20w`, `6m`, `2j`) oder Datum (`2025-01-01`). Der Reader bricht an dieser Grenze ab. | – (volle Historie) |
| – | `--until` | Nein | Ende des gelesenen Zeitraums: Dauer vor dem analysierten Commit oder Datum. | – (HEAD bzw. gewählter Branch) |
| `-b` | `--branch` | Nein | Zu analysierender Branch, Tag oder Commit-Hash. | `HEAD` |
| `-f` | `--formats` | Nein | Kommaseparierte Liste der gewünschten Ausgabeformate (`csv`, `json`, `excel`, `html`). | `csv,json` |
| – | `--insights`, `--blame`, `--anonymize`, `--anon-salt`, `--write-mapping`, `--no-cache`, `--bugfix-pattern`, `--issue-key-pattern` | Nein | Insights, Anonymisierung, Cache und Muster; vollständig mit Defaults in `PLAN-PRD.md` §2.8. | siehe dort |

2.3 Konfigurationsdatei (gitlens.yml)

Alle fachlichen Filter und Schwellenwerte sind über eine optionale YAML-Datei konfigurierbar (CLI-Flags überschreiben Werte aus der Konfigurationsdatei):

```yaml
analysis:
  branch: "HEAD"
  # since: "12m"            # optional; ohne Angabe wird die volle Historie gelesen
  # until: "2026-01-01"     # optional
  activeAuthorPeriod: "2m"    # Dauer für active_authors_ratio (Format siehe unten)
  includePaths: ["src/main"]
  excludePaths: ["**/generated/**", "**/target/**", "**/build/**"]

filters:
  ignoreMergeCommits: true
  maxFilesPerCommit: 30       # nur Change Coupling: größere Commits zählen nicht als gemeinsame Änderung
  ignoreCommitMessages:
    - "^\\[maven-release-plugin\\]"
    - "^Merge pull request"
  bugfixPatterns:
    - "(?i)\\bfix(es|ed)?\\b"
    - "(?i)\\bbug\\b"
    - "(?i)\\bhotfix\\b"
    - "JIRA-\\d+"

changeCoupling:
  minSharedCommits: 3
  minCouplingDegree: 0.3
```

**Muster in der Konfiguration (Entscheidung 2026-11-26):** Alle Muster, die Commit-Messages auswerten, kommen aus `gitlens.yml` und nicht aus dem Code: `filters.bugfixPatterns` (Bugfix-Erkennung), `filters.ignoreCommitMessages` (Commits, die verworfen werden), `insights.issueKeyPatterns` (Ticket-Keys, aus denen die Features gebildet werden), `insights.conventionalCommits.types` und `insights.featureTags` (Insights). Alle sind reguläre Ausdrücke, ausgewertet mit `find` auf der vollständigen Message (Betreff und Body), Groß-/Kleinschreibung steuert das Muster selbst (`(?i)`). Eine Liste in der Datei **ersetzt** den Default dieser Liste, sie wird nicht ergänzt. Ein leeres `bugfixPatterns: []` bedeutet: kein Commit gilt als Bugfix. `analysis.activeAuthorPeriod` (Default `2m`) legt fest, wie weit vor `window_end_date` ein Autor noch als aktiv gilt. Auf der Kommandozeile ersetzen `--bugfix-pattern <regex>` und `--issue-key-pattern <regex>` (jeweils mehrfach erlaubt) die jeweilige Liste für einen Lauf. Die Defaults liegen als mitgelieferte Datei (`default-gitlens.yml`) im Tool und sind die Vorlage für `gitlens.yml.example`. Ein ungültiger regulärer Ausdruck beendet den Lauf mit Exit-Code 1 und nennt Schlüssel, Listenposition und Muster; es gibt keinen stillen Rückfall auf Defaults. Die verwendeten Muster gehen in den Konfig-Hash der Summary ein.

**Dauerangaben:** Eine Dauer besteht aus einer ganzen Zahl größer 0 und genau einer Einheit ohne Leerzeichen: `t` (Tage), `w` (Wochen zu 7 Tagen), `m` (Kalendermonate), `j` (Jahre), zum Beispiel `90t`, `20w`, `6m`, `2j`. Kombinationen wie `1m 2w` gibt es nicht. Das Format gilt für jede Einstellung, die eine Dauer erwartet (`since`, `until`, `analysis.activeAuthorPeriod`, `insights.stableMeanPeriod`, `insights.mainAuthorInactivePeriod`). Eine Dauer wird zurückgerechnet, nicht von der Uhr: bei `since` und `until` vom Datum des analysierten Commits (Spitze des gewählten Branches), bei `analysis.activeAuthorPeriod` von `window_end_date`. Monate und Jahre sind Kalendermonate und -jahre; fehlt der Tag im Zielmonat, gilt der letzte Tag des Monats. `since` und `until` nehmen alternativ ein Datum (`2025-01-01`). Eine ungültige Angabe beendet den Lauf mit Exit-Code 1 (Config) beziehungsweise 2 (Kommandozeile).

**Zeitraum (`since`, `until`):** Der Reader liest nur den angegebenen Zeitraum. Ohne `since` wird die volle Historie gelesen, es gibt keinen Default. Alle `*_total`-Werte sind relativ zum gelesenen Zeitraum: ohne `since` bedeuten sie „seit Erstellung“, mit `since` „seit `since`“. Die `*_window`-Werte beziehen sich auf denselben Zeitraum und sind daher gleich den `*_total`-Werten. Zeitbasis ist das Committer-Datum; Kalenderdaten rechnen in UTC, ein `until`-Datum schließt den ganzen Tag ein. Der aufgelöste Zeitraum steht in `gitlens_summary.json` (`window_start_date` ist leer, wenn kein `since` gesetzt ist).

&nbsp;

---

## 3\. Funktionale Anforderungen: Metriken nach Granularitätsebene

### 3.1 Klassen-Ebene (`gitlens_classes.csv`)

Für jede Quellcodedatei (`.java`, `.kt`) im aktuellen Arbeitsbaum des analysierten Standes werden folgende Metriken berechnet (inkl. Historien-Verfolgung über Dateiumbenennungen hinweg):

| Spalte | Typ | Beschreibung |
| :---- | :---- | :---- |
| `class_fqn` | String | **Join-Key:** Vollqualifizierter Klassenname der äußeren Klasse (z. B. `de.firma.billing.InvoiceService`). |
| `package_name` | String | Zugehöriger Package-Name. |
| `repo_path` | String | Relativer Dateipfad im Repository. |
| `commit_count_total` | Integer | Gesamtanzahl aller Commits auf dieser Datei im gelesenen Zeitraum (ohne `since`: seit Erstellung). |
| `commit_count_window` | Integer | Anzahl der Commits innerhalb des konfigurierten Zeitraums (`since`, `until`). Gleich `commit_count_total`. |
| `lines_added` | Integer | Summe hinzugefügter Zeilen im Analysezeitfenster. |
| `lines_deleted` | Integer | Summe gelöschter Zeilen im Analysezeitfenster. |
| `lines_churned` | Integer | Code Churn im Zeitraum: `lines_added + lines_deleted`, so wie `git log --numstat` sie liefert. Eine geänderte Zeile zählt in beiden Summanden. Das ist nicht „Churned LOC“ von Nagappan und Ball (dort hinzugefügt plus geändert, ohne Löschungen). |
| `bugfix_commit_count` | Integer | Anzahl der Commits im Zeitfenster, deren Message auf `bugfixPatterns` matcht. |
| `bugfix_ratio` | Float | Anteil der Bugfix-Commits an `commit_count_window` (`0.0` bis `1.0`). |
| `days_since_first_commit` | Integer | Tage vom ersten Commit der Datei im gelesenen Zeitraum bis `window_end_date`. Ohne `since` ist das das Alter seit Erstellung, mit `since` nicht. |
| `days_since_last_change` | Integer | Tage vom letzten Commit der Datei bis `window_end_date` (entspricht „Code Age“ bei CodeScene; Indikator für eingefrorenen/stabilen Code). |
| `distinct_authors_total` | Integer | Anzahl unterschiedlicher Entwickler (im gelesenen Zeitraum, nach `.mailmap`\-Normalisierung). |
| `distinct_authors_window` | Integer | Anzahl unterschiedlicher Entwickler im Analysezeitfenster. |
| `main_author` | String | Name/Kennung des Entwicklers mit dem höchsten Commit-Anteil, bei Gleichstand alphabetisch nach Kennung. Standardmäßig pseudonymisiert (`PLAN-PRD.md` §12). |
| `ownership_ratio` | Float | Commit-basierter Ownership-Anteil (Bird et al. 2011): Commits des Hauptautors an `commit_count_total` (`0.0` bis `1.0`). Nicht Blame- oder DoA-basiert. |
| `class_majority_authors` | Integer | Kleinste Anzahl von Autoren (nach `.mailmap`), deren Commits zusammen **mehr als 50 %** der Commits der Klasse im gelesenen Zeitraum ausmachen. Berechnung greedy: Autoren nach Commit-Zahl absteigend (bei Gleichstand nach Name), bis die Summe über 50 % liegt. Kein Truck Factor im Sinne von Avelino et al. (2016), siehe `research/METRICS-VERIFICATION.md`. Leer, wenn die Klasse im Zeitraum keine Commits hat. |
| `active_authors_ratio` | Float | Anteil der Autoren der Klasse (im gelesenen Zeitraum), die innerhalb der Dauer `analysis.activeAuthorPeriod` (Default **`2m`**) bis einschließlich `window_end_date` mindestens einen Commit im Repository haben. Als Commits zählen alle gelesenen Commits nach `ignoreMergeCommits` und `ignoreCommitMessages` (`maxFilesPerCommit` gilt hier nicht). `0.0` bis `1.0`, leer, wenn die Klasse im Zeitraum keine Commits hat. |
| `fractal_value` | Float | Fragmentierungsgrad der Änderungen ($1-\sum\limits_{}^{}{p}_{i}^{2}$, wobei ${p}_{i}$ der Commit-Anteil von Autor $i$ ist). |

### 3.2 Methoden-Ebene — entfällt

Entscheidung 2026-11-26: Es gibt keine Methoden-Ebene (kein X-Ray, kein `gitlens_methods.csv`, kein Methoden-Join). Die Nummerierung bleibt, damit Verweise stabil sind.

### 3.3 Package-Ebene (`gitlens_packages.csv`)

Aggregierte Sicht auf Java/Kotlin-Packages zur direkten Verknüpfung mit den Package-Architekturmetriken (z. B. Instability/Abstractness) von **Jarlens**:

| Spalte | Typ | Beschreibung |
| :---- | :---- | :---- |
| `package_name` | String | **Join-Key:** Punkt-separierter Package-Name (`(default)` für das Default-Package). |
| `class_count` | Integer | Anzahl der Quellcodedateien/Klassen in diesem Package. |
| `package_commit_count` | Integer | Anzahl der *distinct* Commits, die mindestens eine Datei in diesem Package verändert haben. |
| `package_churn_lines` | Integer | Summe der geänderten Zeilen über alle Klassen im Package im Zeitfenster. |
| `package_bugfix_commits` | Integer | Anzahl der *distinct* Bugfix-Commits auf diesem Package im Zeitfenster. |
| `package_distinct_authors` | Integer | Anzahl unterschiedlicher Entwickler, die im Package aktiv waren. |
| `package_majority_authors` | Integer | Kleinste Anzahl von Autoren (nach `.mailmap`), deren Commits zusammen **mehr als 50 %** der Commits des Packages im gelesenen Zeitraum ausmachen. Berechnung greedy: Autoren nach Commit-Zahl absteigend (bei Gleichstand nach Name), bis die Summe über 50 % liegt. Kein Truck Factor im Sinne von Avelino et al. (2016), siehe `research/METRICS-VERIFICATION.md`. |
| `co_changed_packages_count` | Integer | Anzahl anderer Packages, die über dem Schwellenwert gemeinsam mit diesem Package geändert wurden. |

### 3.4 Change Coupling (`gitlens_change_coupling_*.csv`)

Ermittlung der Kopplung über Co-Changes in denselben Commits. Commits mit mehr als `maxFilesPerCommit` Dateien werden nur hier ausgefiltert, Klassen- und Package-Werte zählen sie mit. `shared_commits`, `source_commits` und `target_commits` zählen in derselben gefilterten Commit-Menge; es erscheinen nur Dateien, die am analysierten Commit existieren:

1. **`gitlens_change_coupling_classes.csv`** (Klassen- und Datei-Paare)  
2. **`gitlens_change_coupling_packages.csv`** (Package-Paare)

| Spalte | Typ | Beschreibung |
| :---- | :---- | :---- |
| `source_id` | String | `class_fqn` (bzw. `repo_path` bei Nicht-JVM-Dateien) oder `package_name`. |
| `target_id` | String | `class_fqn` (bzw. `repo_path` bei Nicht-JVM-Dateien) oder `package_name`. |
| `shared_commits` | Integer | Anzahl der gemeinsamen Commits beider Elemente. |
| `source_commits` | Integer | Gesamt-Commits von `source_id` im Zeitfenster. |
| `target_commits` | Integer | Gesamt-Commits von `target_id` im Zeitfenster. |
| `coupling_degree` | Float | Kopplungsgrad: $\frac{\text{shared\_commits}}{\text{avg}(\text{source\_commits}, \text{target\_commits})}$. |
| `jaccard_index` | Float | Ähnlichkeitsmaß: $\frac{\text{shared\_commits}}{\text{source\_commits} + \text{target\_commits} - \text{shared\_commits}}$. |
| `coupling_type` | Enum | `INTRA_PACKAGE`, `CROSS_PACKAGE` oder `CROSS_TECH` (z. B. Java ↔ SQL/YAML/XML). |

---

## 4\. Daten-Verknüpfung (Join-Konzept für externe Zusammenführung)

### 4.1 Normierung der Join-Keys

Da **Jarlens** Bytecode und **Gitlens** Quellcode analysiert, gelten folgende verbindliche Regeln zur Sicherstellung einer 1:1-Verknüpfung:

1. **Package-Ebene (`package_name`):** Exakter String-Match (z. B. `de.firma.modul.service`).  
2. **Klassen-Ebene (`class_fqn`):**  
   * `gitlens` extrahiert den vollqualifizierten Namen aus der `package`\-Deklaration und dem Klassen-/Dateinamen.  
   * **Umgang mit Inner Classes (`$`) & Verdichtung:** `gitlens` exportiert Metriken auf Ebene der Top-Level-Klasse (`OuterClass`). Falls `jarlens` unverdichtet läuft und `OuterClass$InnerClass` ausgibt, wird beim externen Join der Suffix ab `$` abgeschnitten (`substringBefore("$")`), um auf `class_fqn` zu matchen.  
3. **Rückfall-Join über den Dateinamen:** `gitlens_classes.csv` enthält `repo_path`. Daraus ergibt sich zusammen mit `package_name` der Dateiname (`Package` + `Foo.kt`) für den Fall, dass `class_fqn` nicht passt (Kotlin-Dateien mit nur Top-Level-Funktionen heißen im Bytecode `DateinameKt`, mehrere Klassen pro Datei). Voraussetzung auf der Jarlens-Seite ist eine Spalte `Source File` in `classes.csv` (Vorschlag, siehe `PLAN-PRD.md` §11).
4. **Methoden-Ebene:** entfällt (siehe 3.2).

### 4.2 Metadaten & Konsistenzprüfung (`gitlens_summary.json`)

Zusätzlich zu den CSV-Dateien erzeugt `gitlens` eine `gitlens_summary.json`, die unter anderem folgende Felder enthält:

* `git_commit_sha`: Der exakte Commit-Hash von `HEAD` (bzw. dem gewählten Branch) zum Analysezeitpunkt.  
* `analysis_timestamp`: ISO-8601-Zeitstempel des Laufs.  
* `window_start_date` & `window_end_date`: Aufgelöster gelesener Zeitraum. `window_start_date` ist leer, wenn kein `since` gesetzt ist (volle Historie).  
* `total_commits_scanned`, `commits_filtered_out` & `commits_filtered_out_by_reason`: Transparenz über verworfene Merge- und ignorierte Commits.  
* `coupling_commits_excluded`: Commits über `maxFilesPerCommit`, nur aus der Kopplung ausgeschlossen.  
* `bugfix_commits_matched` & `commits_with_issue_key_ratio`: Transparenz über die musterbasierten Erkennungen.  
* Vollständige Feldliste (Versionen, Anonymisierung, aufgelöste Konfiguration): `PLAN-PRD.md` §2.9.

---

## 5\. Nicht-funktionale Anforderungen & Technische Vorgaben

&nbsp;

Orientiere dich an Jarlens was die Architektur betrifft, die CLI und Reports/Exports.

&nbsp;

&nbsp;

* **Sprache & Build:** Kotlin (JVM 17+), paketiert als eigenständiges CLI-Executable / Fat-JAR (z. B. über Gradle `application`\-Plugin).  
* **CLI-Framework:** Einsatz von **Picocli** oder **Clikt** für standardkonformes Argument-Parsing (`-i`, `-o`, `--help`, `--version`) und aussagekräftige Exit-Codes (`0` \= Erfolg, `1` \= fachlicher/Konfigurationsfehler, `2` \= ungültige CLI-Argumente).  
* **Performance:** Streaming-basierte Auswertung der Git-Historie (über nativen `git log`\-Subprozess-Stream oder optimierten JGit-Zugriff mit Commit-Graph). Die Laufzeit ist ein grober Richtwert und keine Anforderung: Ein Repository mit rund 50.000 Commits wird in der Größenordnung von 20 bis 30 Sekunden analysiert (Messung: `PLAN-PRD.md`, Phase 8).  
* **Quellcode-Index:** Packages und Top-Level-Klassen werden mit einem leichten Header-Scanner aus `.java`- und `.kt`-Dateien ermittelt (siehe `PLAN-PRD.md` §4). Es gibt kein Methoden-Parsing und keinen AST-Parser.  
* **Autoren-Normalisierung:** Unterstützung einer im Repository vorhandenen `.mailmap`\-Datei, sodass Commits derselben Person unter verschiedenen E-Mail-Adressen oder Schreibweisen korrekt zusammengeführt werden.  
* **Determinismus:** Alle CSV-Ausgaben sind deterministisch sortiert (z. B. alphabetisch nach Join-Key), in `UTF-8` kodiert und verwenden `,` als Trennzeichen sowie `.` als Dezimaltrennzeichen.