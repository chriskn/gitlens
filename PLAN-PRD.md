# gitlens — Umsetzungsplan v2: PoC-Learnings im PRD-Rahmen

Stand: 2026-11-26
Basis: `Anforderungsdokument Gitlens.md` (PRD v1.1, 26.11.2026), `PLAN.md` (PoC v0.1), `.planning/STATE-ARCHIVE.md` (früher `STATE.md`), `research/LITERATURE.md`, `research/METRICS-VERIFICATION.md`, Architektur von `../jarlens`.

**Rolle (Entscheidung 2026-11-26):** Jarlens ist das führende System. Der Kern (PRD-Dateien) liefert Zusatzinformationen zu **Klassen und Packages**, die Jarlens um die zeitliche und soziale Sicht ergänzen. Daneben liefern die Insights Analysen zur Arbeitsweise (Commits, Autoren, Issues), die keinen Dateibezug brauchen und nicht in Jarlens gejoint werden. Es gibt keine Methoden-Ebene (kein X-Ray, kein Kotlin-/Java-Parser). Jede Jarlens-Klasse und jedes Jarlens-Package soll nach Möglichkeit eine Gitlens-Zeile bekommen (Left Join von Jarlens aus).

**Regel:** Das PRD ist der Vertrag nach außen (CLI, Dateinamen, Spalten, Join-Keys, Formate, Exit-Codes). Der PoC liefert Motor, Robustheit und Erfahrung. Wo beide kollidieren, gewinnt das PRD. `PLAN.md` bleibt als Historie, dieser Plan ersetzt ihn dort, wo sie sich widersprechen.

---

## 1. Zielbild

```
gitlens -i <repo> -o <out> [-c gitlens.yml] [-s <dauer|datum>] [--until <dauer|datum>] [-b HEAD] [-f csv,json,excel,html]
        [--insights <liste|none>] [--blame] [--anonymize <modus>] …   # vollständig in §2.8
```

- Ein Aufruf erzeugt die PRD-Dateien. Kein Subcommand nötig.
- Die PoC-Subcommands bleiben als Werkzeuge (`scan`, `check`, `diff`, `offboard`, `suggest-mailmap`). Sie lesen die JSON-Ausgabe statt `app-data.json`.
- Die Zusatz-Analysen des PoC (Churn-Größe, Offboarding, Co-Authorship …) bleiben als **Insights**. Sie sind (bis auf die Blame-Insights) standardmäßig an und haben eigene Dateien mit denselben Join-Keys (§6).

**Dateien (PRD §3, §4.2):**

```
out/
├── gitlens_summary.json                    # PRD 4.2
├── gitlens_classes.csv / .json             # PRD 3.1
├── gitlens_packages.csv / .json            # PRD 3.3
├── gitlens_change_coupling_classes.csv / .json    # PRD 3.4
├── gitlens_change_coupling_packages.csv / .json   # PRD 3.4
├── gitlens_report.xlsx                     # -f excel, alle Tabellen als Sheets
├── gitlens_report.html                     # -f html
└── gitlens_insight_<name>.csv / .json          # nur mit Insights (§6)
```

---

## 2. Learnings aus dem PoC und ihre Wirkung

### 2.1 Bleibt unverändert (bewährt)

| Learning | Quelle | Wirkung im neuen Plan |
|---|---|---|
| Rename-Tracking ist Pflicht (`setDetectRenames`, Schwelle 60 %) | PLAN §12 | PRD verlangt Historie über Umbenennungen. Reader-Logik wird übernommen. |
| Robustheit muss im Reader passieren: Nicht-UTF-8-Messages (REPLACE-Decoder), Binärdateien (`RawText.isBinary`), Shallow-Clone mit Warnung statt Abbruch | PLAN Phase 1 | Bleibt. Binärdateien zählen für Commits, nicht für Zeilen. |
| `.mailmap` + `suggest-mailmap` | Phase 2 | PRD §5 fordert `.mailmap`. Bleibt. |
| `RepositorySnapshotBuilder`-DSL für Analyzer-Tests ohne echtes Repo | Phase 0 | Bleibt. Jeder Analyzer hat mindestens 3 Szenarien: Happy, Edge, Pathologie. |
| Snapshot-Cache, `--no-cache` | Phase 1 | Bleibt, mit vollständigem Schlüssel (§2.3, Punkt 7, D26). |
| Jeder Analyzer ist stateless und konsumiert nur den Snapshot | PLAN §4 | Passt zur Pipeline von jarlens. |
| Additiver JSON-Vertrag mit `schemaVersion` | PLAN §11 | Gilt für alle `gitlens_*.json` und die Summary. |
| Determinismus: gleicher Input, gleiche Bytes, Floats gerundet | PLAN §11 | PRD §5 fordert dasselbe. Rundung auf 3 Nachkommastellen wie `MetricText` in jarlens. |
| Big-Bang-Commits und Merges aus der Kopplung filtern, Output-Caps | Phase 3b | Entspricht PRD `maxFilesPerCommit` und `ignoreMergeCommits`. `maxFilesPerCommit` wirkt nur auf Change Coupling (D24). Siehe 2.2 zu den Caps. |
| `since`/`until`-Bugfix im Reader, `--no-blame` für Geschwindigkeit | Phase 1/6 | Siehe 2.3. |

### 2.2 Wird geändert, weil das PRD es anders will

| Thema | PoC | PRD | Entscheidung |
|---|---|---|---|
| Begriffe | Truck Factor, Change Coupling | Bus Factor, Temporal Coupling | **Entscheidung 2026-11-26: es bleibt bei Truck Factor und Change Coupling** (Dateien, Spalten, Config, Doku). Das PRD wird entsprechend umbenannt (`gitlens_change_coupling_*`, Config-Block `changeCoupling`). Die Commit-Konzentration heißt `class_majority_authors` und `package_majority_authors`, nicht Truck Factor (siehe Zeile Truck Factor). Bus Factor und Temporal Coupling stehen nirgends, auch nicht als Alias. |
| Spaltennamen | Code-Maat-Vokabular (`abs-churn`, `main-dev`) | `snake_case` | PRD gewinnt. Die Code-Maat-Namen gelten nicht mehr. |
| Dateinamen | `files.csv`, `packages.csv`, `change-coupling.csv`, `app-data.json` | `gitlens_*.csv`, `gitlens_summary.json` | PRD gewinnt. `app-data.json` entfällt. |
| Granularität | Datei = Zeile, Package = Verzeichnis | Klasse (`class_fqn`) und Package aus `package`-Deklaration | Neuer Source-Index (§4, Phase 11). Die Verzeichnis-Heuristik und `--source-root` entfallen. |
| Package-Aggregation | Summe und Mittelwert über Dateien | *distinct* Commits, *distinct* Bugfix-Commits, *distinct* Autoren | **Fachlicher Fehler im PoC:** `totalCommits` als Summe zählt einen Commit über mehrere Dateien mehrfach. Package-Werte werden aus Commit-Mengen berechnet, nicht aus Datei-Zahlen. |
| Truck Factor | Avelino-DoA, Anteil verwaister Dateien | Minimale Zahl Autoren, die zusammen über 50 % der Package-Commits haben | **Entscheidung 2026-11-26:** Die PRD-Kennzahl (im PRD „Bus Factor“) ist kein Truck Factor nach Avelino (dort: Anteil verwaister Dateien über DoA). Sie heißt `package_majority_authors` und, neu, `class_majority_authors`: kleinste Zahl Autoren mit über 50 % der Commits. Der Name „Truck Factor“ bleibt der Berechnung nach Avelino vorbehalten. Avelino-DoA ist der Forschungsstandard, braucht aber Datei-Autorschaft und gehört in die Insight `ownership_doa`. |
| Ownership | Blame-Zeilen und DoA | Commit-Anteil (`ownership_ratio`, `main_author`) | **Blame entfällt im Standardpfad.** Das spart Zeit (Blame war der teuerste Schritt, Phase 8). Blame bleibt nur für Insights. |
| Fragmentierung | Shannon-Entropie | `fractal_value = 1 − Σpᵢ²` | PRD-Formel, und zwar die etablierte (D'Ambros/Lanza „Fractal Figures“, in Code Maat und CodeScene als Fragmentation im Einsatz). Die Shannon-Variante entfällt ganz, sie war eine PoC-Eigenwahl. |
| Kopplungsmaß | Support, Confidence (asymmetrisch), Lift | PRD: `coupling_degree = shared/min`, `jaccard_index` | **Änderung am PRD nötig:** Code Maat und Tornhill nutzen `shared / average(revisions_A, revisions_B)`. `min` habe ich in der Recherche nirgends gefunden und es überbewertet kleine Dateien. **Entschieden (D8):** `coupling_degree` nach Code Maat (Durchschnitt), `jaccard_index` bleibt. Confidence und Lift entfallen. |
| Kopplungs-Cap | Max. 5000 bzw. 500 Paare | `minSharedCommits` und `minCouplingDegree` aus der Config | Schwellen statt fester Obergrenze. Ein harter Cap kommt nur als Config-Option `changeCoupling.maxPairs` (Default aus), damit das Ergebnis nicht stillschweigend abgeschnitten wird. |
| Bugfix-Erkennung und Commit-Muster | Conventional-Commit-Typ `fix:` im Code, Issue-Key-Muster und Typenliste als Default im Code, bei Fehler in der Datei stiller Rückfall auf Defaults | Regex-Listen `bugfixPatterns`, `ignoreCommitMessages` in `gitlens.yml` | **Entscheidung 2026-11-26: alle Muster sind extern konfigurierbar** (`filters.bugfixPatterns`, `filters.ignoreCommitMessages`, `insights.issueKeyPatterns`, `insights.conventionalCommits.types`, `insights.featureTags`). `bugfixPatterns` ist die einzige Quelle für „Bugfix“ (Klassen- und Package-Tabelle, Repeat Offender, Bug-Fix-Storm). Regeln siehe §2.5. |
| Konfig-Schema | flach, kebab-case (`co-change-min-support`) | verschachtelt (`analysis`, `filters`, `changeCoupling`; der PRD-Block `methods` entfällt) | PRD-Schema. PoC-Schwellen wandern in einen Block `insights:` (Zuordnung in §2.8). Einen Block `thresholds:` gibt es nicht mehr. |
| Zeitfenster | `--since` / `--until` schneiden die Historie ab (ISO-Datum) | `--since` ist ein Fenster, Default `12m`, `*_total` über die ganze Historie | **Entscheidung 2026-11-26: die PoC-Semantik bleibt.** `since` schneidet beim Lesen ab, `*_total` ist relativ zum gelesenen Bereich, ohne `since` gibt es die volle Historie und keinen Default. Siehe 2.3. |
| Exit-Codes | `check`: 1 = Verletzung, 2 = Fehler | 0 = ok, 1 = fachlich/Konfig, 2 = ungültige CLI-Argumente | PRD-Codes überall. `check`: Schwellwert-Verletzung = 1, Fehler beim Lesen = 1, falsche Argumente = 2. Clikt meldet Usage-Fehler standardmäßig mit 1 und muss auf 2 umgestellt werden. |
| Standardformate | csv, json, html | `csv,json` | PRD-Default. Excel kommt neu dazu. |

### 2.3 Zeitfenster und Reader (Entscheidung 2026-11-26)

1. **`since` bleibt wie im PoC.** Der Reader läuft von HEAD rückwärts und bricht am Fensterrand ab (`GitHistoryReader.readCommits`). `until` bleibt ebenfalls (Filter, kein Abbruch). Die Angabe kommt wie im PoC aus CLI (`--since`, `--until`) oder Config (`analysis.since`, `analysis.until`), das CLI überschreibt die Config. Neu gegenüber dem PoC: der `DurationParser` versteht zusätzlich Dauern (`<n><t|w|m|j>`, zum Beispiel `90t`, `20w`, `6m`, `2j`) neben dem ISO-Datum (`2025-01-01`). Eine Dauer wird vom analysierten Commit aus zurückgerechnet, nicht von der Uhr (reproduzierbar). Dasselbe Format gilt für alle Dauer-Einstellungen (§2.6).
2. **Kein Default.** Ohne `since` wird die volle Historie gelesen. Das PRD-Default `12m` entfällt. `window_start_date` in der Summary ist dann leer (`null`), `window_end_date` ist das Datum des analysierten Commits, mit `until` gegebenenfalls früher (Punkt 8). Es gibt kein Zusatzfeld wie `window_start_set` (Entscheidung 2026-11-26).
3. **`*_total` ist relativ zum gelesenen Bereich.** `commit_count_total`, `distinct_authors_total`, `days_since_first_commit`, `main_author`, `ownership_ratio` und `days_since_last_change` zählen nur Commits im Bereich. Mit `since` sind sie daher „seit `since`“, ohne `since` „seit Erstellung“. Die Summary nennt den Bereich (`window_start_date`, `window_end_date`), damit niemand die Zahlen als Lebenszeit-Werte liest.
4. **`*_window` und `*_total` sind bei diesem Modell gleich**, weil das Fenster der gelesene Bereich ist. Die Spalten bleiben wegen des PRD-Vertrags und der stabilen Join-Struktur erhalten. Entscheidung 2026-11-26: Es gibt keine Unterfenster, also keinen zweiten Zeitraum innerhalb des gelesenen Bereichs. Der PoC-Wert `thresholds.recentMonths` wird bei der Migration geprüft und entfällt, wenn nur dieses Fenster davon abhing.
5. **Rename-Kette endet am Fensterrand.** Wurde eine Datei vor `since` umbenannt, gehört ihre frühere Historie dem alten Pfad und wird nicht zugeordnet. Das ist die bekannte Folge der PoC-Semantik und steht in der README.
6. **Filter zählen mit.** Merges und `ignoreCommitMessages` werden nicht stumm verworfen: Die Summary nennt `total_commits_scanned`, `commits_filtered_out` und `commits_filtered_out_by_reason` (`merges`, `ignored_messages`), bezogen auf den gelesenen Bereich (PRD 4.2). **Massen-Commits über `maxFilesPerCommit` bleiben in allen Klassen- und Package-Werten** und fehlen nur in der Kopplung; ihre Zahl steht als `coupling_commits_excluded` in der Summary (D24).
7. **Cache (D26).** Der Snapshot-Cache speichert das Ergebnis von `Read → Message-Merkmale → Mailmap → Anonymize` (§2.4), also den Stand vor den Filtern. Der Schlüssel enthält alles, was diesen Stand beeinflusst: Repository-Pfad, aufgelöste Commit-SHA (`-b`), aufgelöste `since`- und `until`-Daten, `includePaths` und `excludePaths`, Blame an oder aus, einen Hash der Muster (`bugfixPatterns`, `ignoreCommitMessages`, `issueKeyPatterns`, `conventionalCommits.types`, `featureTags`), den Mailmap-Hash, den Anonymisierungsmodus, die `salt_id` sowie Schema- und Tool-Version. Ein Snapshot wird nur bei exakt gleichem Schlüssel wiederverwendet. Ein `since`-Lauf wird nicht aus einem Voll-Snapshot abgeleitet, weil die Rename-Kette am Fensterrand endet (Punkt 5) und das Ergebnis sonst vom Cache-Zustand abhinge. Ablage im Benutzerverzeichnis, nicht im Output (§12.2, Punkt 10).

8. **Zeitbasis (D25).** Alle Zeitwerte nutzen das **Committer-Datum** (`commitTime`), wie der PoC: `since`, `until`, `window_*`, `days_since_*`, `active_authors_ratio`, die Perioden aus §2.6, Storms und die Recency-Gewichtung. Der RevWalk wird ausdrücklich nach Committer-Datum absteigend sortiert, damit der Abbruch bei `since` stimmt. Kalenderdaten und Tage rechnen in UTC: `days_since_*` ist die Differenz der UTC-Kalenderdaten. Ein Datum in `since` gilt ab 00:00 UTC, in `until` bis einschließlich 23:59:59 UTC (der PoC schließt den `until`-Tag aus, das entfällt). `window_end_date` ist das UTC-Datum des analysierten Commits, mit `until` das `until`-Datum, falls es früher liegt. Nur Late-Night-Commits und Wochenende nutzen die lokale Zeit des Committers (§2.7, Punkt 4). Bekannte Grenzen: Rebase und Cherry-Pick setzen ein neues Committer-Datum, alte Arbeit erscheint dann jung; Uhrabweichungen (ein Commit ist älter als sein Eltern-Commit) können beim Abbruch einzelne Commits kosten.

### 2.4 Übernommen aus jarlens

| jarlens | gitlens |
|---|---|
| Pipeline aus typisierten Stages und Steps, ein Runner prüft die Reihenfolge | Leichte Variante, eine einzige Reihenfolge für Plan und Code (D28): `Read → Message-Merkmale → Mailmap → Anonymize → Filter → Index → Analyze → AnalysisResult → Writers`. Die ad-hoc-Bündel `AnalysisBundle3b` und `AnalysisBundle5` werden durch ein `AnalysisResult` ersetzt (sealed: `Success`, `Failure`). |
| Row-Definitionen (`ClassRows`, `PackageRows` …) definieren jede Spalte einmal für CSV, Excel und JSON | Gleiches Muster. **Das ist die Voraussetzung für Excel**, ohne dass die Spalten dreimal gepflegt werden. |
| `ReportWriter` pro Format, Auswahl per Format-Liste | Gleiches Muster. Gleiche Inhalte in jedem Format, HTML als Extra. |
| ArchUnit-Regeln für die Schichten | Übernommen, Regeln wie in §3. Export liest nur das Modell und rechnet nichts. |
| Fehler in der Pipeline werden zu einer klaren Meldung plus Exit-Code, bevor ein Report geschrieben wird | Übernommen. |
| Konfigurationslader mit kaml | Wechsel von Jackson YAML auf kaml. Eine YAML-Bibliothek weniger, gleiche Linie wie jarlens. |
| `MetricText`: eine Rundungsregel für alle Formate | Übernommen. |

### 2.5 Externe Muster (Entscheidung 2026-11-26)

1. **Kein Muster im Code.** Der Code enthält keine Schlüsselwörter für Bugfixes, Issue-Keys oder Commit-Typen. Die Defaults stehen in `default-gitlens.yml` (Ressource im Jar, wie `default-thresholds.yaml` bei jarlens) und sind zugleich die Vorlage für `gitlens.yml.example`.
2. **Quellen und Vorrang:** Default-Datei, dann `gitlens.yml` (`-c` oder `<input>/gitlens.yml`). Eine Liste in `gitlens.yml` ersetzt die Default-Liste vollständig. Die CLI-Flags `--bugfix-pattern <regex>` und `--issue-key-pattern <regex>` (jeweils mehrfach erlaubt) ersetzen `bugfixPatterns` beziehungsweise `issueKeyPatterns` für einen Lauf. Weitere Muster-Flags gibt es nicht (Entscheidung 2026-11-26).
3. **Semantik:** Reguläre Ausdrücke (Java-Syntax), `find` auf der vollständigen Message (Betreff und Body), Groß-/Kleinschreibung über `(?i)` im Muster. Ein Commit ist ein Bugfix, wenn mindestens ein Muster trifft. `ignoreCommitMessages` wirkt vor `bugfixPatterns`: verworfene Commits zählen weder als Bugfix noch als Commit.
4. **Defaults neutral:** Die mitgelieferten Bugfix-Muster sind sprach- und projektneutral (`(?i)\bfix(es|ed)?\b`, `(?i)\bbug\b`, `(?i)\bhotfix\b`). Projektspezifische Schlüssel wie `JIRA-\d+` (Beispiel im PRD) gehören in die `gitlens.yml` des Projekts und nicht in die Defaults. Das Verfahren (Schlüsselwörter und Bug-IDs in der Message) ist die Heuristik nach Śliwerski, Zimmermann, Zeller (2005), siehe `research/METRICS-VERIFICATION.md`; es zählt keine verifizierten Fehler.
5. **Fehler sind sichtbar.** Ungültiger regulärer Ausdruck, unbekannter Schlüssel (immer, nicht nur bei Tippfehler-Verdacht) oder falscher Typ: Exit-Code 1 mit Schlüssel, Listenposition und Muster. Der PoC fällt bei einem Parse-Fehler still auf die Defaults zurück (`ConfigLoader.load`); das entfällt.
6. **Transparenz:** Die Summary nennt die Anzahl der Bugfix-Muster und `bugfix_commits_matched`; die Muster selbst stehen im Konfig-Hash und in der ausgegebenen, aufgelösten Konfiguration (`gitlens_summary.json`, Feld `config`).
7. **Test:** Je Muster-Liste ein Test mit Treffer, Nicht-Treffer, leerer Liste und ungültigem Ausdruck; ein Test, dass die Default-Datei und `gitlens.yml.example` übereinstimmen.

8. **Ticket-Keys und Features (Entscheidung 2026-11-26).** Ticket-Nummern werden per Muster aus den Commit-Messages gezogen, damit Features sichtbar werden.
   - **Muster:** `insights.issueKeyPatterns` (Liste regulärer Ausdrücke, extern wie in Punkt 1 bis 5). Default neutral: `[A-Z][A-Z0-9]+-\d+` (Jira-Stil), `#\d+` (GitHub/GitLab-Nummer), `GH-\d+`. Projekte tragen ihr eigenes Schema in der `gitlens.yml` ein.
   - **Schlüssel:** Enthält ein Muster eine Capture-Gruppe, ist Gruppe 1 der Key (zum Beispiel `\[(PROJ-\d+)\]` liefert `PROJ-123` ohne Klammern), sonst der ganze Treffer. Keys werden vereinheitlicht (Großbuchstaben), damit `proj-123` und `PROJ-123` ein Feature sind. Verschiedene Schreibweisen derselben Nummer (`#12`, `GH-12`) werden **nicht** zusammengelegt.
   - **Mehrere Keys je Commit:** Der Commit zählt für jeden Key. **Kein Key:** Der Commit gehört zu keinem Feature; der Anteil dieser Commits steht in der Summary (`commits_with_issue_key_ratio`).
   - **Falschtreffer:** Das Default-Muster `[A-Z][A-Z0-9]+-\d+` trifft auch `UTF-8` oder `SHA-256`. Eine Ausschlussliste gibt es nicht (Entscheidung 2026-11-26). Projekte schärfen das Muster mit ihrem Präfix, zum Beispiel `(?:PROJ|SHOP)-\d+`.
   - **Quelle:** Nur Commit-Messages. Merge-Commits werden gefiltert (`ignoreMergeCommits`), Keys in ihren Messages (`Merge pull request #12 from org/feature/PROJ-123`) werden nicht gelesen. Eine Zuordnung zu den Commits des gemergten Zweigs ist nicht vorgesehen (Entscheidung 2026-11-26).
   - **Filter:** `ignoreCommitMessages` wirkt vor der Extraktion. `maxFilesPerCommit` gilt nur für Change Coupling, nicht für Features (ein Ticket kann viele Dateien berühren). Der Zeitraum `since`/`until` begrenzt auch die Features: Ein Ticket, dessen Commits teilweise vor `since` liegen, erscheint mit weniger Commits.
   - **Aussagekraft:** Ein Feature ist hier ein Ticket, kein fachliches Feature. Ein Ticket kann mehrere Features enthalten, ein Feature mehrere Tickets. `featureTags` (Schlagwörter statt Keys, Gruppe `kind = feature-tag`) bleibt als zweite, gröbere Zuordnung.
   - **Test:** Treffer, Nicht-Treffer, Capture-Gruppe, Groß-/Kleinschreibung, mehrere Keys in einer Message, leere Liste (kein Feature).

### 2.6 Dauerangaben (Entscheidung 2026-11-26)

1. **Ein Format für alle Dauern:** `<n><Einheit>` mit `t` (Tage), `w` (Wochen zu 7 Tagen), `m` (Kalendermonate), `j` (Jahre). Beispiele `90t`, `20w`, `6m`, `2j`. Keine Kombinationen, keine Leerzeichen. Der Buchstabe `j` für Jahre ist meine Wahl zu `t` für Tage, englische Einheiten (`d`, `y`) gibt es nicht.
2. **Schlüssel enden auf `Period`, nicht auf `Months` oder `Days`:** `analysis.activeAuthorPeriod` (Default `2m`), `insights.stableMeanPeriod` (Default `90t`, PoC: `mtbcStableDays`), `insights.mainAuthorInactivePeriod` (Default `12m`, PoC: `orphanInactiveMonths`). `since` und `until` verwenden dasselbe Format. Der PoC-Wert `thresholds.recentMonths` entfällt (§2.3, Punkt 4).
3. **Rückrechnung:** bei `since` und `until` vom Datum der Branch-Spitze, bei `activeAuthorPeriod`, `stableMeanPeriod` und `mainAuthorInactivePeriod` vom `window_end_date`. Kalendermonate: fehlt der Tag im Zielmonat, gilt der letzte Tag (31. März minus `1m` ergibt den 28. beziehungsweise 29. Februar).
4. **Fehler:** Ungültige Dauer in der Config: Exit-Code 1 mit Schlüssel und Wert. Ungültige Dauer auf der Kommandozeile: Exit-Code 2.
5. **Test:** `DurationParserTest` mit allen vier Einheiten, Monatsende, Schaltjahr, `0t`, negativer Zahl, Kombination (`1m 2w`), Leerzeichen, Großbuchstaben und unbekannter Einheit.

### 2.7 Namen und Definitionen der Insights (Entscheidung 2026-11-26, nach `research/METRICS-VERIFICATION.md`)

1. **DoA und Truck Factor nach Avelino et al. (2016).** `DoA = 3,293 + 1,098·FA + 0,164·DL − 0,321·ln(1 + AC)` mit `FA` = 1, wenn der Autor die Datei angelegt hat, `DL` = **Zahl der Änderungen** des Autors an der Datei, `AC` = **Zahl der Änderungen aller anderen** Autoren. Autor einer Datei: normalisierter DoA (höchster Wert der Datei = 1) größer als 0,75 und DoA mindestens 3,293. Truck Factor: greedy, solange die Abdeckung (Anteil der Dateien mit mindestens einem verbleibenden Autor) mindestens 0,5 beträgt, wird der Autor mit den meisten Dateien entfernt und der Zähler erhöht. Die PoC-Abweichungen (`DL` als hinzugefügte Zeilen, `AC` als eigene Änderungen, `>` statt `≥` bei 3,293) entfallen. Test mit Handrechnung: Anleger mit einer eigenen Änderung und keiner fremden hat `DoA = 3,293 + 1,098 + 0,164 − 0 = 4,555`.
2. **Namen in `ownership_doa`:** `main_author_inactive` (Hauptautor mit höchstem DoA ohne Commit innerhalb von `insights.mainAuthorInactivePeriod`, Default `12m`; früher `orphan`), `single_author_file` (genau ein Autor im gelesenen Zeitraum; früher `knowledge_island`), `minor_contributors_blame` (Zahl der Autoren mit weniger als `insights.ownership.majorCutoff`, Default 5 %, der Blame-Zeilen; Bird et al. zählen Commits, deshalb der Zusatz). Eine commit-basierte Zählung heißt `minor_contributors` und wird nur berechnet, wenn sie jemand braucht.
3. **Graphen:** Kante `shared_files` (gemeinsam bearbeitete Dateien, entspricht Code Maat `communication`) und `co_commits` (Commits mit `Co-Authored-By`). `coordination_gap_ratio = shared_files / max(1, co_commits)`, ausgegeben ab `shared_files ≥ 3` und Ratio ≥ 2 (früher `social_gravity`). Das ist eine **Näherung** an die Socio-Technical Congruence (Cataldo et al.): Koordinationsbedarf gegen gemeinsame Arbeit, kein Messwert für Kommunikation. `cross_owner_changes` (früher `churn_matrix`): Zeilen `author`, `owner`, `commit_count` für Commits eines Autors auf Dateien, deren Hauptautor ein anderer ist. Hauptautor ist der commit-basierte `main_author` der Klassentabelle, nicht der DoA-Hauptautor, damit die Insight ohne Blame läuft (D27). Die Stärke nach Code Maat (`shared / average`) wird nicht berechnet.
4. **Late-Night-Commits (Eyolfson et al. 2011):** `late_night_commits` zählt Commits, deren **lokale Zeit des Committers** (Commit-Zeit mit dem Zeitzonen-Offset aus Git, nicht UTC) in `insights.lateNightHours` liegt. Format `<von>-<bis>` in vollen Stunden, `bis` ausgeschlossen, Mitternachtsübergang erlaubt: Default `0-4` (00:00 bis 03:59), `22-6` wäre 22:00 bis 05:59. Ungültig (außerhalb 0 bis 24, kein Bindestrich): Exit-Code 1. Das Flag in `commit_risk` heißt `late_night`. Wochenende: Samstag und Sonntag in lokaler Zeit.
5. **Entfallen:** SOC (Sum of Coupling). Der PoC-Wert (Summe von Confidence-Werten) ist nicht Code Maats SOC. Bei Bedarf käme `sum_of_coupling` mit der Code-Maat-Definition (Summe über Commits von „Dateien im Commit − 1“).
6. **Eigene Parameter ohne Quelle sind konfigurierbar:** `insights.churnSize.halfLife` (Dauer, Default `180t`, Halbwertszeit der Recency-Gewichtung), die Storm- und Offender-Parameter (§6), `insights.commitRisk.weights`, `insights.historyRisk.weights`. Sie stehen in `default-gitlens.yml`, nicht im Code.
7. **Tests:** Late-Night an der Zeitzonengrenze (Offset +09:00 und −08:00, Fenster mit Mitternachtsübergang), DoA-Handrechnung (Punkt 1), `single_author_file`, `main_author_inactive` an der Periodengrenze, `coordination_gap_ratio` mit `co_commits = 0`.
8. **Zeilenzahl ohne Blame (D27).** Die Zeilenzahl einer Datei (`loc`) ist die Zahl der Zeilen ihres Blobs am analysierten Commit. Blame wird dafür nicht gebraucht, damit läuft `churn_size` im Standardpfad (der PoC nahm die Zeilen aus Blame und bekam ohne Blame immer den Score 0). Formel: `churn_size_score = commit_count_total × ln(1 + loc) × 2^(−d / halfLife)` mit `d` = Tage seit der letzten Änderung bis `window_end_date` und `halfLife` = `insights.churnSize.halfLife` (Default `180t`). „Churn“ meint hier wie bei Tornhill die Änderungshäufigkeit (Zahl der Commits), nicht `lines_churned`. Binärdateien bekommen keinen Score. Tests: Datei mit `d = halfLife` hat den halben Score, Datei mit 0 Zeilen hat Score 0, Lauf ohne Blame liefert Scores ungleich 0.

### 2.8 CLI und Konfiguration (vollständig, D29)

**Vorrang:** `default-gitlens.yml` (im Jar) < `gitlens.yml` (`-c` oder `<input>/gitlens.yml`) < CLI. Eine Liste ersetzt die Liste der niedrigeren Stufe vollständig. Unbekannte Schlüssel und falsche Typen sind immer Fehler (Exit-Code 1). Die Konfigurationstabelle ist der Inhalt von `default-gitlens.yml` und `gitlens.yml.example`; ein Test prüft, dass beide übereinstimmen (§2.5, Punkt 7).

**CLI (Root-Command, Analyse ohne Subcommand):**

| Option | Wirkung | Default |
|---|---|---|
| `-i`, `--input` | Repository | Pflicht |
| `-o`, `--output` | Zielverzeichnis | Pflicht |
| `-c`, `--config` | Konfigurationsdatei | `<input>/gitlens.yml`, falls vorhanden |
| `-s`, `--since` | Beginn des gelesenen Zeitraums, Dauer oder Datum (§2.6) | – (volle Historie) |
| `--until` | Ende des gelesenen Zeitraums, Dauer oder Datum | – (analysierter Commit) |
| `-b`, `--branch` | Branch, Tag oder Commit | `HEAD` |
| `-f`, `--formats` | `csv`, `json`, `excel`, `html` | `csv,json` |
| `--insights <liste\|none>` | ersetzt die Standardmenge der Insights (§6); `none` schaltet alle ab | Standardmenge |
| `--blame` | fügt `ownership_doa` und `history_risk_score` zur aktuellen Menge hinzu | aus |
| `--anonymize <pseudonymize\|role-only\|off>` | §12 | `pseudonymize` |
| `--anon-salt <datei>` | Salt-Datei | `~/.gitlens/salt` |
| `--write-mapping` | schreibt `gitlens_anon_mapping.csv` | aus |
| `--no-cache` | Snapshot-Cache umgehen | aus |
| `--bugfix-pattern <regex>` (mehrfach) | ersetzt `filters.bugfixPatterns` | – |
| `--issue-key-pattern <regex>` (mehrfach) | ersetzt `insights.issueKeyPatterns` | – |
| `--version`, `--help` | | |

Subcommands: `scan`, `check`, `diff`, `offboard`, `suggest-mailmap` (D4, D11).

**Konfiguration (`default-gitlens.yml`):**

| Schlüssel | Default | PoC-Name |
|---|---|---|
| `analysis.branch` | `HEAD` | – |
| `analysis.since`, `analysis.until` | leer | nur CLI |
| `analysis.includePaths` | `[]` (alle) | `includePaths` |
| `analysis.excludePaths` | `["**/src/*[Tt]est*/**", "**/generated/**", "**/build/**", "**/target/**", "**/node_modules/**"]` | `excludePaths` |
| `analysis.activeAuthorPeriod` | `2m` | – |
| `analysis.readProcesses` | `min(Kerne, 8)`: Zahl paralleler `git log`-Prozesse (D3) | – |
| `filters.ignoreMergeCommits` | `true` | im Reader fest |
| `filters.maxFilesPerCommit` | `30`, nur Change Coupling (D24) | `coChangeMaxFilesPerCommit` (20) |
| `filters.ignoreCommitMessages` | `["^\\[maven-release-plugin\\]", "^Merge pull request"]` (aus dem PRD-Beispiel) | – |
| `filters.bugfixPatterns` | `["(?i)\\bfix(es\|ed)?\\b", "(?i)\\bbug\\b", "(?i)\\bhotfix\\b"]` | im Code |
| `changeCoupling.minSharedCommits` | `3` | `coChangeMinSupport` (5) |
| `changeCoupling.minCouplingDegree` | `0.3` | – |
| `changeCoupling.maxPairs` | aus | fest 5000 |
| `insights.enabled` | Standardmenge (§6), Liste ersetzt sie | – |
| `insights.issueKeyPatterns` | `["[A-Z][A-Z0-9]+-\\d+", "#\\d+", "GH-\\d+"]` | `issueKeyPatterns` |
| `insights.conventionalCommits.types` | `feat, fix, docs, style, refactor, test, chore, build, ci, perf, revert` | `conventionalCommits.types` |
| `insights.featureTags` | `{}` | `featureTags` |
| `insights.bigBang.maxFiles`, `insights.bigBang.maxLines` | `20`, `1000` (Big-Bang-Flag in `commit_messages` und `commit_risk`, unabhängig von `maxFilesPerCommit`) | `bigBangFiles`, `bigBangLines` |
| `insights.commitMessages.shortMessageLength` | `10` | `shortMessage` |
| `insights.ownership.majorCutoff` | `0.05` | `ownershipMajorCutoff` |
| `insights.truckFactor.coverage` | `0.5` | `truckFactorCoverage` |
| `insights.mainAuthorInactivePeriod` | `12m` | `orphanInactiveMonths` |
| `insights.stableMeanPeriod` | `90t` | `mtbcStableDays` |
| `insights.churnSize.halfLife` | `180t` | fest im Code |
| `insights.lateNightHours` | `0-4` | fest 22 bis 6 Uhr UTC |
| `insights.repeatOffenders.minCommits` | `3` | fest im Code |
| `insights.bugfixStorm.minFixes`, `insights.bugfixStorm.window` | `3`, `30t` | fest im Code |
| `insights.commitRisk.weights` | `bigBang: 3, lateNight: 2, churnSizeTouch: 2, noIssueKey: 1.5, newToModule: 1.5` | fest im Code |
| `insights.historyRisk.weights` | `relChurn: 0.3, minorCount: 0.3, invTruckFactor: 0.2, fractalValue: 0.1, mainAuthorInactive: 0.1` | `codeHealth.weights` |
| `insights.historyRisk.refactorBelow`, `insights.historyRisk.superviseBelow` | `3.0`, `6.0` | `healthRefactor`, `healthSupervise` |
| `anonymize.mode` | `pseudonymize` | `anonymize.mode` (dort `off`) |
| `anonymize.saltFile` | `~/.gitlens/salt` | `.gitlens-salt` |

Entfallen: `thresholds.*` (als Block), `thresholds.recentMonths`, `methods.*`, `--source-root`.

**Tests nicht im Default (D29):** Test-Quellen (`src/test`, `src/integrationTest`, `src/testFixtures`, `src/jvmTest` …) sind ausgeschlossen. jarlens sieht nur Produktivcode, und Test-Commits würden sonst die Package-Werte mitzählen, weil Tests meist im selben Package liegen. Wer Tests will, setzt `analysis.excludePaths` neu.

### 2.9 Summary (`gitlens_summary.json`, vollständig, D29)

| Feld | Inhalt |
|---|---|
| `schema_version` | Version des Ausgabevertrags (der PoC-Name `schemaVersion` entfällt, snake_case wie die Spalten) |
| `tool_version` | gitlens-Version |
| `git_commit_sha` | aufgelöster Commit (`-b`) |
| `branch` | Angabe aus `-b` |
| `analysis_timestamp` | Zeitpunkt des Laufs (injizierbare Uhr) |
| `window_start_date` | UTC-Datum, `null` ohne `since` |
| `window_end_date` | UTC-Datum des analysierten Commits, mit `until` gegebenenfalls früher (§2.3, Punkt 8) |
| `total_commits_scanned` | gelesene Commits im Zeitraum |
| `commits_filtered_out`, `commits_filtered_out_by_reason` | Summe und Aufteilung `merges`, `ignored_messages` |
| `coupling_commits_excluded` | Commits über `maxFilesPerCommit`, nur aus der Kopplung ausgeschlossen |
| `bugfix_pattern_count`, `bugfix_commits_matched` | §2.5, Punkt 6 |
| `commits_with_issue_key_ratio` | §2.5, Punkt 8 |
| `insights_run` | Liste der gelaufenen Insights |
| `anonymization_mode`, `salt_id` | §12.2, Punkt 9 |
| `config_hash`, `config` | aufgelöste Konfiguration (ohne Salt) und ihr Hash |

---

## 3. Schichten und Paketstruktur

```
Root (Main, GitlensCommand) → cli, config, model
cli       → config, reader, filter, index, analyzer, export, anonymizer, model
reader    → config, anonymizer, model
filter    → config, model
index     → model
analyzer  → config, index, model
export    → model
anonymizer → config, model
config, model → (keine anderen Schichten)
```

Der ArchUnit-Test (Phase 9) prüft genau diese Richtungen, andere Abhängigkeiten sind verboten. Die PoC-Exporter sind bis Phase 14 ausgenommen (`export.table` ist die neue Schicht `export`).

```
cli/        GitlensCommand (Root, -i -o -c -s -b -f), CheckCommand, DiffCommand, OffboardCommand, ScanCommand, SuggestMailmapCommand
config/     GitlensConfig (PRD-Schema + insights-Block), ConfigLoader (kaml), DurationParser (90t / 20w / 6m / 2j, Datum 2025-01-01)
reader/     GitLogReader (`git log`-Subprozess, parallel, D3), MessageFeatures, BlobReader (JGit: `loc`), BlameReader (JGit, nur Insights), SnapshotCache
filter/     CommitFilter (Merges, ignoreCommitMessages, include/exclude) mit Zählern; maxFilesPerCommit prüft der ChangeCouplingAnalyzer (D24)
index/      SourceIndex: package + Top-Level-Klasse je Datei
anonymizer/ Pseudonymisierung direkt nach Mailmap (§12.2)
analyzer/   ClassMetricsAnalyzer, PackageMetricsAnalyzer, ChangeCouplingAnalyzer
analyzer/ext/  bisherige Zusatz-Analyzer
export/     table/ (ClassRows, PackageRows, CouplingRows, SummaryReport), CsvWriter, JsonWriter, ExcelWriter, HtmlReportBuilder
model/      Commit, FileChange, RepositorySnapshot, AnalysisResult, Row-Typen
```

---

## 4. Neuer Kern: Source-Index und Join-Keys

Das ist die größte Lücke zwischen PoC und PRD.

- **`class_fqn`** = `package` aus der Quelldatei + Dateiname (Top-Level-Klasse, PRD 4.1). Inner Classes werden nicht ausgegeben.
- **Package** kommt aus der `package`-Deklaration, nicht aus dem Verzeichnis. Dateien ohne Deklaration liegen in `(default)`.
- Nicht-JVM-Dateien (SQL, YAML, XML …) bekommen keine `class_fqn`. Sie erscheinen nur in `gitlens_change_coupling_classes.csv`, mit `repo_path` als ID und dem Typ `CROSS_TECH`.
- **Historie:** Metriken laufen über die Rename-Kette der Datei. Der FQN ist der des aktuellen Stands (analysierter Commit).
- **Parser:** Ein leichter Header-Scanner für Package und Klassenname genügt (Java und Kotlin). Es gibt keinen AST-Parser, weil keine Methoden-Ebene gebraucht wird. Kommentare und Strings werden beim Scannen übersprungen.

**Join-Test gegen jarlens** (Abnahmekriterium in Phase 11): Ein Skript joint `gitlens_classes.csv` mit der jarlens-Klassentabelle desselben Projekts und meldet die Trefferquote. Ziel: mehr als 95 % der JVM-Klassen mit Quelle. Nicht gefundene Schlüssel werden gelistet.

---

## 5. Phasen

Neue Zählung ab 8. Die Phasen 0–7b des PoC sind abgeschlossen. Jede Phase endet mit: `./gradlew test` grün, `gitlens` läuft auf dem eigenen Repo und auf `C:\workspace\examples\checkstyle`.

### Phase 8 — Baseline und Reader-Entscheidung (Messung und Entscheidung D3 abgeschlossen am 2026-11-26)

**Ziel:** Messen, bevor umgebaut wird. Die Laufzeit ist ein grober Richtwert, kein Abnahmekriterium (D31).

- [x] Laufzeit und Heap des PoC-Readers auf Checkstyle gemessen, mit und ohne Blame.
- [x] Prototyp `git log --numstat -M --no-merges` als Subprozess (einzeln und parallel) gegen den JGit-Reader verglichen, dazu ein paralleler JGit-Reader.
- [x] Benchmark-Repo bestimmt: apache/beam.
- [x] **Entscheidung D3:** Hybrid, siehe unten.
- [x] **Offene Arbeit geklärt** (Regel des Eigentümers: nur committen, was auf das Vorhaben einzahlt). Es werden committet: die **Dokumentation** und die **Umstellung auf JUnit 5** (`build.gradle.kts`, 12 Testdateien; JUnit 5 bleibt erhalten). Nicht committet werden die PoC-Änderungen von Phase 7a/7b (erweiterte Exporte für `app-data.json`, `PackageRollupAnalyzer`, `PackageChangeCouplingAnalyzer`, Reader-Anpassungen): Phasen 9 bis 14 ersetzen sie (Row-Definitionen statt Exporter, Package-Werte aus Commit-Mengen, kein `app-data.json`). Sie bleiben bis dahin im Arbeitsverzeichnis; die Robustheit des Readers (defekte Baumeinträge, fehlerhafte Commits überspringen) wird in Phase 10 neu umgesetzt und getestet. Sauberer Build: `gradlew clean test shadowJar`, 64 Tests grün.

#### Messaufbau

- **Rechner:** Intel Core Ultra 7 165U (Notebook, 15 W, 2 Performance-, 8 Effizienz- und 2 Low-Power-Kerne, 14 Threads), Windows 11, Java 21 (Temurin 21.0.3), git 2.45.1.windows.1.
- **Repos:** Checkstyle @ `7092d5fe55` (18.037 Commits, 18.018 ohne Merges) und apache/beam @ `f168ee3f6de` (49.197 Commits, 36.826 ohne Merges, geklont ohne Checkout, `.git` 1,2 GB). Beam hat 12.371 Merge-Commits, Checkstyle 19.
- **Ablauf:** Je Variante 2 bis 3 frische JVMs nacheinander, nie parallel zu anderen Läufen, Dateien im Cache des Betriebssystems (warm). Zeit = Wanduhr einschließlich JVM-Start. Heap = höchster Wert vor einer Speicherbereinigung im GC-Log (eine Näherung).
- **Programme und Rohdaten:** `research/phase8/` (Messprogramm `Bench.java`, `run.py`, die Läufe `matrix_*.sh`, `results.csv`).

#### Ergebnis

| Variante | Checkstyle (18.018 Commits) | Beam (36.826 Commits) | Heap (höchstens) |
|---|---|---|---|
| **PoC-Reader** (JGit, ohne Blame) | 44,7 s | 94,7 s | 0,8 GB / 1,3 GB |
| PoC-Reader **mit Blame** | 554 s (542 und 566, 2 Läufe) | nicht gemessen | 1,0 GB |
| `git log --numstat`, ein Prozess | 18,4 s | 49,2 s | 55 MB / 91 MB |
| dasselbe, Ausgabe nur verworfen (ohne Parsen) | 18,1 s | 48,2 s | – |
| dasselbe ohne Rename-Erkennung | 17,4 s | 41,5 s | 56 MB / 91 MB |
| **`git log` parallel, 4 Prozesse** | 7,9 s | 24,6 s | 54 MB / 88 MB |
| **`git log` parallel, 8 Prozesse** | 5,4 s | **22,7 s** | 64 MB / 86 MB |
| `git log` parallel, 14 Prozesse | 4,8 s | 23,2 s | 60 MB / 119 MB |
| JGit parallel, 4 / 8 / 14 Threads | 19,6 / 15,3 / 14,0 s | – / 32,2 / 29,9 s | bis 2,0 GB / 2,2 GB |
| Zeilenzahlen aller Dateien am HEAD aus den Blobs (JGit) | 1,0 s (9.864 Dateien) | 2,1 s (15.937 Dateien) | 0,1 GB / 0,6 GB |

**Befunde**
1. **Der PoC-Reader ist um ein Vielfaches zu langsam.** Hochgerechnet auf 50.000 Commits ohne Merges wären es etwa 130 s (Beam skaliert linear mit der Zahl der Commits ohne Merges).
2. **Die Zeit steckt im Diff in Git, nicht im Parsen.** `git log` mit Parsen ist so schnell wie `git log` mit verworfener Ausgabe. Die Rename-Erkennung kostet 5 bis 15 %, bleibt aber Pflicht (Rename-Kette).
3. **Parallelisieren hilft, bis auf ein Plateau.** Checkstyle skaliert bis 14 Prozesse (18,4 auf 4,8 s). Auf Beam bleibt es ab 4 Prozessen bei etwa 22 bis 25 s. Hochgerechnet ergeben sich für 50.000 Commits ohne Merges etwa 31 s. Das Plateau wurde auf Wunsch **nicht weiter untersucht**. Festgestellt ist nur: Riesen-Commits sind nicht die Ursache (Chunks zu 200 Commits ändern nichts), und ein Prozess arbeitet unter Parallellast pro Commit etwa zehnmal langsamer als allein. Ob die Notebook-CPU oder ein gemeinsamer Engpass bremst, ist offen; eine Messung auf anderer Hardware gibt es nicht.
4. **JGit parallel ist keine Alternative:** langsamer als der Subprozess und bis 2,2 GB Heap.
5. **Blame ist der teuerste Schritt:** etwa 9 Minuten auf Checkstyle, rund zwölfmal die Zeit ohne Blame. Auf Beam nicht gemessen. Die Zeilenzahl (`loc`) aus dem Blob kostet dagegen 1 bis 2 s und braucht kein Blame (bestätigt D27).
6. **Gleichwertige Ergebnisse.** Die Commit-Zahlen sind identisch. Zeilensummen weichen um 0,1 bis 0,6 % ab (Checkstyle `+2.749.941 −1.258.124` mit Git, `+2.741.839 −1.259.752` mit JGit), Renames um 17 bis 49, und die Binärerkennung unterscheidet sich (Checkstyle 175 mit Git gegen 218 mit JGit).
7. **Funde für den Produktcode:** Ein Gitlink (Submodul) im HEAD-Baum (Beam hat drei) lässt den Blob-Zugriff scheitern und muss übersprungen werden. Der PoC filtert Merges direkt im Walk, `isMerge` ist daher immer falsch; die Summary braucht die Zahl der Merges getrennt. Das PoC-Kommando `scan` läuft immer mit Blame.

#### Entscheidung D3 (2026-11-26): Hybrid

1. **Historie, Dateiänderungen und Zeilen** kommen aus einem **parallelen `git log`-Subprozess**. **JGit** bleibt nur für **Blobs** (`loc`, Gitlinks überspringen) und **Blame** (nur Insights). Der JGit-Historienleser des PoC entfällt als Produktcode; er bleibt bis Phase 10 als Referenz für den Äquivalenztest.
2. **`git` ist Pflicht.** Es gibt keinen Rückfall-Reader (zwei Reader würden die Testmatrix verdoppeln und leicht verschiedene Zahlen liefern). Fehlt `git` oder ist es zu alt, endet der Lauf mit Exit-Code 1 und klarer Meldung. Gemessen wurde mit 2.45.1, die **Mindestversion ist 2.31** (`--diff-merges`, `--end-of-options`; in Phase 10 festgelegt, D34).
3. **Aufruf:** `git rev-list` liefert die Commit-Liste (ohne Merges), sie wird in zusammenhängende Chunks geteilt; je Chunk ein Prozess `git log --stdin --no-walk=unsorted --numstat -M60% --histogram` mit festem Format (Trennzeichen als Steuerzeichen, `%B` für die ganze Message). Die Ergebnisse werden in der Reihenfolge der Commit-Liste zusammengeführt (deterministisch). Die Zahl der Prozesse ist `analysis.readProcesses` (Default `min(Kerne, 8)`, §2.8). `since` und `until` gibt der Reader an Git weiter (Committer-Datum, D25); Phase 10 testet die Regeln aus §2.3, Punkt 8.
4. **Die Benutzerkonfiguration darf das Ergebnis nicht ändern:** Rename-Schwelle, Diff-Algorithmus, Farbe, Textconv und `core.quotepath` werden ausdrücklich gesetzt. Test mit einer abweichenden `~/.gitconfig` (zum Beispiel `diff.algorithm=patience`, `diff.noprefix`, `diff.renames=false`).
5. **Zu parsen sind:** `numstat`-Zeilen (`-` für Binärdateien, Renames als `a => b` und `dir/{a => b}/f`), Messages als UTF-8 mit Ersetzung ungültiger Bytes, Shallow-Clone über `git rev-parse --is-shallow-repository` (Warnung statt Abbruch). Die Zahl der Merges kommt aus `git rev-list --merges --count`.
6. **Äquivalenz-Abnahme (Phase 10):** Der neue Reader liefert genau die Werte des Prototyps. Checkstyle @ `7092d5fe55`: 18.018 Commits, 127.075 Änderungen, `+2.749.941 −1.258.124` Zeilen, 6.213 Renames, 175 Binärdateien, 19 Merges. Beam @ `f168ee3f6de`: 36.826 Commits, 236.288 Änderungen, `+7.743.570 −4.256.291`, 17.540 Renames, 1.066 Binärdateien, 12.371 Merges. Der Speicherbedarf liegt unter 150 MB.
7. **Blame (nur Insights `ownership_doa` und `history_risk_score`, D5).** Der PoC blamt **alle Textdateien am HEAD** (Checkstyle 9.864 Dateien, davon nur 3.318 Produktivquellcode in `.java`/`.kt`; Beam 15.940, davon 4.720), jede vollständig über die **gesamte Historie**, mit Rename-Verfolgung, in 4 JGit-Threads. Maßnahmen, die in Phase 14b vor der Umsetzung der Insights gemessen werden (nach erwartetem Nutzen geordnet): (a) **Umfang** (geändert 2026-11-27, D36): alle **Textdateien** am analysierten Commit, die `analysis.includePaths` und `analysis.excludePaths` bestehen, nicht nur Klassen. Gitlens ist ein eigenständiges Werkzeug für Dateien und ihre Änderungen; Konfiguration, SQL, Skripte und Dokumentation haben Besitzer wie Quellcode. Binärdateien entfallen (`git grep -I`). Die Messung unten zeigt, was das kostet; wer es schmaler braucht, steuert es über `includePaths` und `excludePaths` (eine eigene Option dafür gibt es nicht); (b) **Verfahren, ohne neue Abhängigkeit (D32):** zuerst `git blame --line-porcelain` im Subprozess, parallel wie der Reader (`git` ist ohnehin Pflicht, kein eigener Algorithmus). Bleibt das nach (a), (c) und (d) zu langsam, wird der Ansatz von `git-files-blame` (SonarSource) nachgebaut: die Historie einmal rückwärts durchlaufen und die noch nicht zugeordneten Bereiche aller Dateien gemeinsam mitführen, Rename-Erkennung nur für die geblamten Dateien, Blob-Inhalte wiederverwenden. Die Bibliothek selbst wird **nicht** eingebunden: LGPL-3.0, gepatchtes JGit, kleiner Nutzerkreis (9 Sterne), vom Hersteller für den eigenen Bedarf gepflegt. Ihre Zahlen (Linux `net/ethtool` etwa 100 s auf 5 s) sind Herstellerangaben. Ein Nachbau ist aufwendig, weil Renames und Merges korrekt behandelt werden müssen; vor einem Nachbau wird der Aufwand geschätzt. Jedes Verfahren kann einzelne Zeilen anders zuordnen als JGit `BlameCommand`, die Abweichung wird wie in Phase 8 gemessen; (c) bei gesetztem `since` Blame auf den gelesenen Zeitraum begrenzen (`git blame --since`), das passt zu §2.3, Punkt 3; (d) **Cache je Datei** mit dem Schlüssel (Pfad, letzter Commit, der die Datei berührt): Das Ergebnis ändert sich nur, wenn ein Commit die Datei berührt, Folgeläufe blamen nur geänderte Dateien. Nicht von gitlens umgesetzt: Ein Commit-Graph mit `--changed-paths` beschleunigt `git blame` laut Git-Entwicklern deutlich (Linux-Kernel 0,83 s auf 0,24 s je Pfad), schreibt aber in das Repository; die README nennt `git commit-graph write --reachable --changed-paths` als Tipp. Bis zur Umsetzung nennen Hilfe und README die Dauer (etwa 9 Minuten bei 18.000 Commits).

   **Rückstellliste Blame-Beschleunigung nach `git-files-blame` (SonarSource, LGPL-3.0, Stand der Seite 2026-11-27).** Nur umsetzen, wenn (b) nach (a), (c), (d) zu langsam bleibt; jeweils messen, nicht annehmen:
   1. **Ein gemeinsamer Rückwärtslauf** über die Historie für alle Dateien statt ein Lauf je Datei: noch nicht zugeordnete Zeilenbereiche aller Dateien werden zusammen mitgeführt, Commit-Parsing, Baumladen und Diff laufen einmal je Commit. Das ist der Kern und der größte Aufwand.
   2. **Rename-Erkennung nur für die geblamten Dateien:** Ähnlichkeitsberechnung nur für Kandidaten, die geblamte Dateien sein können.
   3. **Blob-Inhalte zwischenspeichern:** Jeder Blob wird sonst als Eltern- und als Quell-Datei zweimal gelesen und in Zeilen zerlegt (dort 22 bis 44 % schneller).
   4. **Pfad eingrenzen:** Liegen alle Dateien unter einem gemeinsamen Verzeichnis, werden Walk und Diff darauf begrenzt (Linux-Kernel: 51.000 auf 7.000 Commits).
   5. **Merges:** Teure Diffs über das ganze Repository werden für Eltern übersprungen, bei denen die Datei unverändert ist (dort etwa 100 s auf 5 s).
   6. **Mehrere Threads** nur für die Arbeit je Datei, die Commit-Traversierung bleibt einfädig.
   Die Bibliothek unterscheidet sich von `git blame`: HistogramDiff statt Myers, keine Erkennung verschobener Zeilen, kein `.mailmap`, keine Partial Clones. Die Abweichung zu `git blame` müsste wie unten gemessen werden. Nicht übernommen wird der Patch von fünf JGit-Klassen (ein gelöschter Pfad als Rename-Quelle mehrerer neuer Dateien).
8. **Richtwert statt Ziel (D31):** Auf diesem Rechner braucht Beam (49.197 Commits, 36.826 ohne Merges) 22,7 s. Die frühere Vorgabe „unter 20 s für 50.000 Commits“ war nur eine grobe Richtlinie und gilt nicht mehr als Anforderung.

### Phase 9 — Vertrag und Skelett (abgeschlossen am 2026-11-26)

**Ziel:** `gitlens -i <repo> -o out/ -f csv,json` erzeugt `gitlens_summary.json` und leere, korrekt benannte Tabellen mit PRD-Headern. Erreicht, 158 Tests grün (64 aus dem PoC, 94 neu), zusätzlich geprüft mit dem gebauten JAR auf Checkstyle.

- [x] **Root-Command** mit allen Optionen aus §2.8, `--version` (aus dem Manifest, `dev` ohne JAR) und `--help`. Der Aufruf ohne Subcommand führt die Analyse aus (`invokeWithoutSubcommand`); fehlt `-i` oder `-o`, ist das ein Nutzungsfehler. Die Subcommands bleiben.
- [x] **Exit-Codes 0, 1 und 2** (§2.2). Clikt 4.4 meldet Parse-Fehler mit 1 und `parse` ist final; deshalb bildet `runCli` (`Main.kt`) sie ab: Nutzungsfehler 2, Konfigurations- und Git-Fehler 1. Tests für jede Klasse.
- [x] **`Settings`** (PRD-Schema, bewusst ohne Defaults im Code), mitgelieferte `default-gitlens.yml` und **`SettingsLoader`** (kaml): Vorrang Default, `gitlens.yml`, Kommandozeile; eine Liste ersetzt die Liste; unbekannte Schlüssel, falsche Typen, ungültige Ausdrücke, Dauern und Fenster sind Fehler mit Schlüssel (bei YAML-Fehlern mit Zeile) und mehrere Fehler werden zusammen gemeldet; eine leere oder nur auskommentierte Datei bedeutet „Defaults“. Kommandozeilenwerte werden schon beim Lesen der Option geprüft (Exit-Code 2).
- [x] **`DurationParser`** (`t`, `w`, `m`, `j`, Datum) und `LateNightWindow`.
- [x] **Row-Definitionen** `Tables` (jede Spalte einmal: Name, Typ, Wert), `CsvWriter` und `JsonTableWriter`: Reihenfolge und Namen wie im PRD (Test gegen die PRD-Listen), Sortierung nach Join-Key, UTF-8 ohne BOM, `
`, Punkt, drei Nachkommastellen, fehlender Wert leer beziehungsweise `null`, JSON mit `schema_version`, Tabellenname und Spaltenliste.
- [x] **`gitlens_summary.json`** mit allen Feldern aus §2.9, injizierbare Uhr, Konfigurations-Hash (SHA-256 der effektiven Konfiguration) und der aufgelösten Konfiguration. Zähler sind 0 und `salt_id` ist `null`, bis Phase 10 liest und pseudonymisiert.
- [x] **`AnalysisResult`** (sealed, in `model`) und `AnalysisRunner` als Skelett: löst Branch und Spitze über `GitCli` auf (`git rev-parse`, Committer-Datum), rechnet `window_start_date` und `window_end_date` nach §2.3, Punkt 8, und schreibt die Dateien. `-f excel` und `-f html` enden bis Phase 14a mit Exit-Code 1 und einer Meldung.
- [x] **ArchUnit-Test** der Schichten aus §3 (`ArchitectureTest`). Die PoC-Exporter (`export` ohne `export.table`) liegen bis Phase 14 außerhalb der Regel, weil sie von den Analyzern abhängen, was die neue Schichtung verbietet; alles andere wird geprüft, jeder neue Verstoß lässt den Test scheitern. Ein erster Versuch mit eingefrorenen Verstößen (ArchUnit-Freezing) wurde verworfen: Der Bestand hing vom Zustand des PoC-Codes ab und schlug in einem sauberen Checkout fehl.

**Abweichungen und Funde**
1. **Kotlin 2.3.0 statt 2.0.21** (D33): kaml 0.83.0, kotlinx-serialization 1.8.1 und ArchUnit 1.5.1 wie in jarlens. PoC-Code und PoC-Tests bauen unverändert weiter. Clikt bleibt bei 4.4 (jarlens nutzt 5.1.0, eine Migration ist für dieses Vorhaben nicht nötig).
2. **Zwei Konfigurationsklassen nebeneinander:** `Settings` und `SettingsLoader` sind das Produkt. Die PoC-Klassen `GitlensConfig` und `ConfigLoader` (Jackson) bleiben, bis die Analyzer in Phase 14 migriert sind (D23).
3. **Glob-Semantik für Phase 10:** Javas `PathMatcher` lässt `**/` nicht null Verzeichnisse zu. Das Default-Muster `**/src/*[Tt]est*/**` träfe dann `src/test/...` im Wurzelverzeichnis nicht. Phase 10 braucht einen eigenen Glob-nach-Regex-Übersetzer (gitignore-Stil) mit Tests.
4. **`TestRepo`** (echtes Git-Repository mit festen Identitäten und Daten, unabhängig von der Konfiguration des Benutzers) ist die Grundlage für die Tests von Reader und Kommandozeile.

**Nicht in Phase 9, bewusst verschoben:** das Lesen der Historie und die Zähler der Summary, `salt_id` und die Pseudonymisierung, die Wirkung von `--no-cache` und `--write-mapping` (die Optionen werden angenommen), Excel und HTML (14a).

### Phase 10 — Reader und Filter (abgeschlossen am 2026-11-26)

**Ziel:** Die Historie ist vollständig, die Filter zählen, der Branch ist wählbar, das Modell enthält im Standardmodus keine Klarnamen. Erreicht. 282 Tests (2 davon nur auf Anforderung), 0 Fehler. Gesamtlauf mit dem gebauten JAR (Benutzerverzeichnis umgeleitet): Checkstyle 7,9 s kalt und 1,7 s mit Cache, Beam 28 s kalt und 3,7 s mit Cache.

- [x] **`GitLogReader`** nach D3: `git rev-list` liefert die Commit-Liste, sie wird in zusammenhängende Chunks geteilt, je Chunk ein Prozess `git log --stdin --no-walk=unsorted` mit `--numstat --summary -M60% --histogram`. Das Ergebnis ist unabhängig von der Zahl der Prozesse (Test). `GitCli` prüft die Version (**Mindestversion git 2.31**, Test mit fehlendem `git`), setzt alle Optionen ausdrücklich (Test mit abweichender `~/.gitconfig`) und meldet Fehler mit der Meldung von git.
- [x] **Äquivalenz-Abnahme** (Phase 8, D3, Punkt 6): Der Reader liefert auf Checkstyle @ `7092d5fe55` und Beam @ `f168ee3f6de` genau die Zahlen des Prototyps (Commits, Änderungen, Zeilen, Renames, Binärdateien, Merges). Der Test `EquivalenceTest` läuft mit `gradlew test -Dgitlens.equivalence=true` (Checkstyle 5,2 s, Beam 22,2 s).
- [x] **Zeitfenster nach D25:** `since` ab 00:00 UTC, `until` einschließlich 23:59:59 UTC, an Git als Epochensekunden übergeben. Merges werden getrennt gezählt (`rev-list --merges --count`), mit `ignoreMergeCommits: false` werden sie mit den Änderungen gegen den ersten Elternteil gelesen (`--diff-merges=first-parent`).
- [x] **`PathFilter`** (Glob-Übersetzer, gitignore-Stil): `**/` trifft null oder mehr Verzeichnisse, ein Muster trifft auch alles unterhalb eines getroffenen Verzeichnisses, ein Muster ohne Wildcard ist ein Pfadpräfix. Die Default-Ausschlüsse treffen auch `src/test/...` im Wurzelverzeichnis (Fund aus Phase 9).
- [x] **`MessageFeatureExtractor`:** Bugfix, ignoriert, Ticket-Keys (Capture-Gruppe, Großschreibung, keine Doppelten), Conventional-Commit-Typ, Co-Autoren, Betreff- und Body-Länge, alles aus der Konfiguration, kein Muster im Code. Ein ignorierter Commit ist nie ein Bugfix.
- [x] **Mailmap über Git:** Autoren mit `%aN` und `%aE`, Co-Autoren der Trailer mit `git check-mailmap`. Es gibt keinen eigenen Mailmap-Parser mehr. Der Hash der `.mailmap` geht in den Cache-Schlüssel ein.
- [x] **Pseudonymisierung nach §12.2** (`Pseudonymizer`): `author-` plus 8 Hex-Zeichen aus HMAC-SHA256, bei Kollision verlängert; `role-only` nummeriert nach erstem Auftreten in der Zeit; `off` ändert nichts. Co-Autoren und Autoren bekommen dasselbe Pseudonym, der Rohtext der Message und alle E-Mail-Adressen verlassen das Modell. Der **Salt** liegt in `~/.gitlens/salt` (oder in der Datei aus `--anon-salt`), wird beim ersten Lauf erzeugt und **nie im Repository oder im Output** abgelegt (eine solche Angabe ist ein Fehler). `salt_id` steht in der Summary, `--write-mapping` schreibt `gitlens_anon_mapping.csv`.
- [x] **`CommitFilter`:** ignorierte Commits fallen weg und werden gezählt, `includePaths` und `excludePaths` wirken auf die Dateien eines Commits, der Commit selbst bleibt.
- [x] **Snapshot-Cache nach D26** (`SnapshotCache`, `CacheKey`): gzip-Binärdatei in `~/.gitlens/cache`, Schlüssel aus allem, was den Stand beeinflusst (Test: jede Komponente ändert ihn). Gespeichert wird der Stand nach der Pseudonymisierung und vor den Filtern. Ein Lauf mit `--write-mapping` liest frisch und legt keine Namen im Cache ab. Beschädigte oder abgeschnittene Dateien werden verworfen und neu berechnet, ein nicht beschreibbares Verzeichnis ist nur eine Warnung.
- [x] **Summary:** `total_commits_scanned`, `commits_filtered_out` mit Aufteilung, `bugfix_commits_matched`, `commits_with_issue_key_ratio` und `salt_id` sind befüllt. `coupling_commits_excluded` bleibt 0 bis Phase 12. Eine Shallow-Clone-Warnung erscheint auf der Konsole, der Lauf geht weiter.
- [x] **Leak-Test** (§12.4): Auf einem Repository mit auffälligen Namen, E-Mail-Adressen und Betreffen findet die Suche nichts in Output, Konsole, Salt und Cache (Modi `pseudonymize` und `role-only`). **Gegenprobe:** Mit `--anonymize off` findet dieselbe Suche die Namen im Cache; sonst bewiese der Test nichts. Phase 14 und 15 wiederholen ihn für Excel und HTML.

**Funde**
1. **Das PoC hatte drei Fehler bei der Anonymisierung**, die der Produktcode nicht übernimmt: Der Salt wurde in das analysierte Repository geschrieben, Co-Autoren wurden durch „anonymous“ ersetzt (nicht konsistent zum Autor), und der Committer bekam das Pseudonym des Autors.
2. **Uhrabweichung bei `since`** (Test dokumentiert es): Ist der Spitzen-Commit wegen einer falschen Uhr älter als `since`, bricht Git dort ab und verliert den neueren Eltern-Commit. Das ist die Grenze aus §2.3, Punkt 8 und kein Fehler des Readers.
3. Ein Submodul im Baum ist für den Reader eine gewöhnliche Änderung (Test). Gitlinks müssen erst beim Lesen von Blobs (Phase 11, `loc`) übersprungen werden.
4. Bei einem Fehler im Leak-Test lag es zuerst am Suchbegriff: „Merge pull request“ steht als Muster in der Summary (Konfiguration). Der Test sucht jetzt den Text der Commits.

**Verschoben:** Die Rename-**Kette** über mehrere Umbenennungen (aus den `oldPath`-Angaben) gehört zur Klassentabelle in Phase 11. Der Reader liefert dafür `path` und `oldPath` je Änderung.

### Phase 11 — Klassen- und Package-Tabelle (abgeschlossen am 2026-11-27)

**Ziel:** `gitlens_classes.csv` und `gitlens_packages.csv` vollständig nach PRD. Erreicht. 337 Tests grün (2 davon nur auf Anforderung), Join-Test gegen jarlens bestanden.

- [x] **`SourceIndex` und `HeaderScanner`** (§4): Package aus der Deklaration (Kommentare, `@file:`-Annotationen und BOM werden übersprungen, Kotlin-Kommentare verschachteln, Java-Kommentare nicht), `class_fqn` aus Package und Dateiname, `(default)` ohne Deklaration, Zeilenzahl der Datei.
- [x] **`BlobReader`** (JGit, D3): liest die Quelldateien aus den Git-Objekten des analysierten Commits, ohne Checkout. Submodule und Symlinks werden übersprungen, ungültiges UTF-8 wird mit Ersatzzeichen gelesen.
- [x] **`FileHistory`:** Die Rename-Kette. Die Commits werden von alt nach neu abgespielt, eine Umbenennung nimmt die Identität der Datei mit, eine Löschung beendet sie, ein neu angelegter Pfad ist eine neue Datei. Die Kette endet am Beginn des Zeitraums (§2.3, Punkt 5). Voraussetzung ist die Reihenfolge Eltern vor Kindern: Der Reader nutzt dafür `git rev-list --date-order` (kostet nichts, 1,14 s auf Beam).
- [x] **`ClassMetricsAnalyzer`**, alle 19 Spalten nach den Formeln aus §2.7 und Phase 11: Zeilen und Churn, Bugfix-Anteil, Tage ab `window_end_date` (UTC), Hauptautor (Gleichstand nach Name), `ownership_ratio`, `class_majority_authors`, `active_authors_ratio` (D6, Commits im ganzen Repository), `fractal_value`. Eine Datei ohne Commit im Zeitraum behält ihre Zeile mit Nullen und leeren Werten.
- [x] **`PackageMetricsAnalyzer`** aus Commit-Mengen (ein Commit über fünf Klassen ist ein Commit des Packages), `package_majority_authors` über Commits. `co_changed_packages_count` ist 0 bis Phase 12.
- [x] **`until`:** Die Dateien stammen vom **letzten Commit des Zeitraums** (`git rev-list -1 --until`), nicht von der Branch-Spitze, sonst fehlten später gelöschte Dateien und es kämen später angelegte hinzu.
- [x] **Golden-Test** auf einem Shop-Repository mit Umbenennung samt Package-Wechsel, Kotlin-Datei, Default-Package und ausgeschlossener Testdatei; die erwarteten Werte wurden vorher von Hand berechnet. Dazu Tests für Zeitraum (`since`, `until`), `includePaths`, leere `excludePaths`, Pseudonyme und ein Repository ohne Quelldateien.
- [x] **Join-Test gegen jarlens** (`research/phase11/join_check.py`, Standardbibliothek, mit eigenen Tests): Anteil der jarlens-Klassen des Projekts mit einer Gitlens-Zeile, zuerst über `class_fqn` (nach Abschneiden von `$`), dann über Package und `Source File`. Der Zielwert ist 95 %.

**Ergebnis des Join-Tests** (jarlens 0.14.0 auf `checkstyle-14.4.0-all.jar`, 510 Klassen des Projekts nach Zusammenfassen innerer Klassen)

| Quellstand | über `class_fqn` | nicht gefunden | Trefferquote ohne generierte Klassen |
|---|---|---|---|
| `examples/checkstyle` @ `7092d5fe55` (14.3.0 + 199 Commits) | 498 | 4 neue Klassen in 14.4.0, 8 generiert | 99,2 % |
| Quelle am Tag `checkstyle-14.4.0` (exakt zum JAR) | 502 | 8 generiert | **100 %** |

Die 8 generierten Klassen sind die ANTLR-Klassen in `grammar.java` und `grammar.javadoc`, die nicht im Repository liegen. Die 4 Fehltreffer im ersten Stand sind genau die Klassen, die zwischen den beiden Ständen hinzukamen (zum Beispiel `FinalPatternVariableCheck`): **Die Trefferquote misst auch, ob Quelle und JAR denselben Stand haben.** Zum Vorzeigen verknüpft `join_check.py --top` Änderungshäufigkeit und WMC; bei Checkstyle stehen `RequireThisCheck`, `JavadocMethodCheck`, `Checker` und `CheckUtil` vorn.

**Join-Test auf einem Kotlin-Projekt** (2026-11-27: jarlens 0.14.0 auf `gitlens-0.2.0-all.jar`, gitlens auf dem Commit `3c70512`, `--own-prefix com.github.chriskn.gitlens.`)

| | Klassen |
|---|---|
| Top-Level-Klassen des Projekts im JAR (innere Klassen zusammengefasst) | 159 |
| gefunden über `class_fqn` (Datei heißt wie die Klasse) | 41 |
| nur über Package und `Source File` gefunden, Kotlin-Dateiklassen (`CodeInsightsKt` …) | 14 |
| nur über Package und `Source File` gefunden, weitere Klassen in einer Datei mit anderem Namen (`ChurnSizeInsight` in `CodeInsights.kt` …) | 104 |
| nicht gefunden | 0 |
| **Trefferquote** | **100 %** (Ziel 95 %) |

**Mit `--merge-nested` (jarlens 0.14.0, 2026-11-27):** Die Trefferquote ist gleich (159 Klassen, 41 über `class_fqn`, 118 über `Source File`, 0 fehlen), `Source File` ist bei allen Zeilen gefüllt. Die Zeilenzahl sinkt von 204 auf 159 (45 innere Klassen zusammengefasst), und bei 40 von 159 Klassen ändert sich der Wert, etwa `WMC` von `AnalysisResult` 0 auf 47 und von `GitCli` 43 auf 67. Das betrifft die Hotspot-Abfrage (Änderungen mal `WMC`): Ohne Merge fehlt `AnalysisResult` in der Liste, weil die Logik in verschachtelten Klassen liegt; mit Merge steht es dort. **Empfehlung: jarlens mit `--merge-nested` laufen lassen**, weil gitlens eine Datei samt allem Verschachtelten als eine Einheit zählt. Das README sagt es.

**Einschränkung:** Eine Zeile von `gitlens_classes` gehört zu einer **Datei**. Enthält eine Kotlin-Datei mehrere Klassen (hier 36 Dateien), bekommen alle diese jarlens-Klassen dieselben gitlens-Werte, und `class_fqn` ist Package plus Dateiname (`analyzer.CodeInsights`), kein Klassenname des Bytecodes. Der Join ist dann korrekt, aber die Zahlen gelten für die Datei, nicht für die einzelne Klasse. Das README sagt es.

**Funde**
1. **jarlens 0.14.0 liefert `Source File`** (bei allen 6.611 Klassen gefüllt). Die **`Git Commit SHA`-Zeile fehlt noch** in `summary.csv`. Ohne sie bleibt die Stand-Prüfung (Gleichheit von Quelle und JAR) eine Sache der Disziplin.
2. **Der Rückfall über `Source File` kam bei Checkstyle nie zum Zug**, weil jede Klasse schon über `class_fqn` passte. Er ist am 2026-11-27 auf einem echten Kotlin-Projekt gemessen (siehe unten: gitlens 0.2.0, jarlens 0.14.0): 100 %.
3. **Laufzeit** der vollständigen Läufe mit Tabellen, `--no-cache` gegen mit Cache: Checkstyle 11,7 s und 3,1 s, Beam 43 s und 6,7 s (vor den Tabellen 7,9 s und 28 s kalt; ein Teil dieses Unterschieds ist das Lesen der Quelldateien und das Abspielen der Rename-Kette, die Messung ist nicht wiederholt und daher grob).
4. Bei Beam haben 35 der 4.719 Klassen keinen Commit im Zeitraum (zum Beispiel, weil ihr einziger Commit durch ein Ignore-Muster fiel). Sie behalten ihre Zeile.

### Phase 12 — Change Coupling (abgeschlossen am 2026-11-27)

**Ziel:** Beide Kopplungs-CSVs nach PRD 3.4. Erreicht. 350 Tests grün (2 davon nur auf Anforderung).

- [x] **`CouplingAnalyzer`:** Paare über Commit-Mengen. Basis sind nur Commits mit höchstens `maxFilesPerCommit` Dateien (D24); `shared_commits`, `source_commits` und `target_commits` zählen in derselben Menge. Elemente sind Klassen (`class_fqn`) und Dateien ohne JVM-Klasse (`repo_path`), jeweils nur am analysierten Commit und entlang der Rename-Kette. Gelöschte Dateien erscheinen nicht.
- [x] **Formeln:** `coupling_degree = shared / average(source, target)` (Code Maat, D8), `jaccard_index = shared / (source + target − shared)`. Filter `minSharedCommits` und `minCouplingDegree`, optional `maxPairs` (stärkste Paare nach Grad, dann gemeinsamen Commits; Ausgabe wieder in ID-Reihenfolge).
- [x] **Paare:** `source_id < target_id`, jedes Paar einmal, sortiert nach `source_id`, dann `target_id`. Die Paare werden über sortierte Schlüssel gezählt (kein Objekt je Paar).
- [x] **`coupling_type`:** `INTRA_PACKAGE` (zwei Klassen eines Packages), `CROSS_PACKAGE`, `CROSS_TECH` (mindestens eine Seite ohne JVM-Klasse, also auch zwei Dateien ohne Klasse).
- [x] **Package-Paare auf Commit-Ebene** (distinct), nicht aus Datei-Paaren abgeleitet. `co_changed_packages_count` zählt die Package-Paare, die dieselben Schwellen erfüllen.
- [x] **Summary:** `coupling_commits_excluded` = Commits mit mehr als `maxFilesPerCommit` Dateien.
- [x] **Tests:** 10 Analyzer-Tests mit von Hand gezählten Paaren (Grad, Jaccard, Typen, Rename-Kette, gelöschte Datei, Schwellen, `maxPairs`, Sortierung) und 3 CLI-Tests auf dem Shop-Repository (Cart ↔ Price: 2 gemeinsame von 3 und 2 Commits, Grad 0,800, Jaccard 0,667).

**Messung** (kalt, `--no-cache`, Standardschwellen 3 und 0,3)

| Projekt | Laufzeit | Klassen-/Dateipaare | davon `CROSS_TECH` | Package-Paare | ausgeschlossene Commits |
|---|---|---|---|---|---|
| Checkstyle | 10,8 s | 3.875 | 2.439 | 43 | 304 |
| Beam | 40,8 s | 5.770 | 3.197 | 160 | 620 |

**Befund:** Die meisten `CROSS_TECH`-Paare verbinden zwei Dateien ohne JVM-Klasse (Checkstyle 1.944 von 2.439, `xml`/`properties`/`template`; Beam 3.069 von 3.197, `go`/`py`/`yml`). Gitlens ist ein eigenständiges Werkzeug für Dateien und ihre Änderungen (nicht nur Zuliefernder für jarlens), deshalb bleiben diese Paare in der Tabelle. Die Tabelle lässt sich über `includePaths`/`excludePaths` und die Schwellen eingrenzen. Offen für Phase 15: ob `CROSS_TECH` bei gleicher Technologie (`go`↔`go`) verfeinert wird.

### Phase 13 — entfällt

Die Methoden-Ebene (PRD 3.2, X-Ray) ist nicht Teil des Vorhabens, weil Jarlens führt und Gitlens nur Klassen- und Package-Daten liefert. Die Nummerierung bleibt, damit Verweise stabil sind.

### Phase 14 — Formate und Insights

Vier Teilschritte, jeder mit eigener Abnahme: Tests aus §2.5 und §2.7 grün, Golden-Files, Leak-Test aus §12.4 auf den neuen Dateien. Aufruf der Insights wie in §2.8 (`--insights`, `--blame`, `insights.enabled`).

- [x] **14a Excel und HTML (erledigt 2026-11-27):** `ExcelWriter` (Apache POI 5.2.5, wie jarlens) und `HtmlReportWriter` (kotlinx.html, eine Datei, hell, ohne externe Ressourcen, Filter und Sortierung im Browser) über dieselben Spaltendefinitionen. Excel: Sheet `summary` plus ein Sheet je Tabelle, Zahlen als Zahlen (Dezimalwerte auf drei Stellen gerundet wie die CSV), leere Werte als leere Zelle. Der Vergleichstest `FormatEquivalenceTest` prüft mit heiklen Werten (Komma, Anführungszeichen, `<`, `&`, leere Zellen), dass CSV, JSON, Excel und HTML dieselben Zellen enthalten; der Leak-Test deckt Excel (entpackt) und HTML ab. Messung: Checkstyle 5,9 s (mit Cache), HTML 3,5 MB, Excel 0,45 MB; Beam 10,5 s, HTML 4,5 MB, Excel 0,66 MB. Die Insight-Sektionen kommen mit 14b bis 14c.
- **14b Code Insights** (Blame-Leser und Messung am 2026-11-27 begonnen, siehe unten): `churn_size`, `repeat_offenders`, `bugfix_storms`, `ownership_doa` (DoA neu nach Avelino, D22), `history_risk_score`. Abnahme: DoA-Handrechnung, Truck Factor auf einem synthetischen Repo mit bekanntem Ergebnis, `churn_size` ohne Blame mit Scores ungleich 0. Vorab wird Blame nach den Maßnahmen aus Phase 8, D3, Punkt 7 neu gemessen (Checkstyle und Beam).
  - [x] **Teil 1 (2026-11-27):** `churn_size`, `repeat_offenders`, `bugfix_storms` als Dateien `gitlens_insight_<name>` in allen Formaten (`ChurnSizeInsight`, `RepeatOffendersInsight`, `BugfixStormsInsight`, Tabellen in `Tables`, `insights_run` in der Summary, Standardmenge laut `insights.enabled`, `--insights none` schaltet sie ab). Neuer Spaltentyp `BOOLEAN` (`stable`). 11 Analyzer-Tests mit Handrechnung (Halbwertszeit gibt halben Score, Mittelwert der Abstände, Rang mit Gleichstand, Sturm-Fenster, zwei Stürme) und 4 CLI-Tests. Checkstyle: 3.318 Zeilen `churn_size` (2.157 stabil), 1.032 Repeat Offenders, 195 Klassen mit Bugfix-Sturm, Lauf 8,5 s mit Cache.
  - [x] **Blame-Leser und Messung (2026-11-27):** `GitBlame` (nativer paralleler `git blame --incremental`, `--since`, Boundary nur mit Zeitraum ausgenommen), `GitCli.textFiles` (`git grep -I`), Messtest `BlameBenchTest` (opt-in). Messung siehe „Phase 14b, Messung Blame“.
  - [x] **Teil 2 (2026-11-27):** `ownership_doa` (`OwnershipInsight`: DoA nach Avelino mit `FA`, `DL` und `AC` als Zahl der Änderungen, Autor bei normalisiertem DoA über 0,75 und mindestens 3,293, Truck Factor greedy, `main_author_inactive`, `single_author_file`, `minor_contributors_blame`), Datei `gitlens_insight_truck_factor` (Projekt und je Package), `history_risk_score` (`HistoryRiskInsight`, beta: Z-Scores von Relative Churn, `minor_contributors_blame`, 1/Autoren, `fractal_value`, `main_author_inactive`, skaliert auf 0 bis 10), Blame im Runner mit **Cache je Datei** (`BlameCache`, Schlüssel Pfad und letzter Commit, der die Datei berührt, über alle Commits gezählt, plus Zeitraum). Elemente sind Klassen und alle übrigen Textdateien (`class_fqn` oder `repo_path`, wie bei der Kopplung). 25 neue Tests mit Handrechnung (Anleger mit einer Änderung 4,555; Ann 4,4965 gegen Bob 3,1043; Grenze 5 % und 12 Monate; Truck Factor 1 und 2; Cache-Treffer und geänderter Schlüssel) und 3 CLI-Tests.
  - **Messung auf Checkstyle (`--blame`):** kalt 122 s, mit Blame-Cache **5,1 s**. 4.753 Dateien, Truck Factor des Projekts **12** bei 223 Autoren, 4.209 Dateien mit einem Autor nach Avelino, bei 2.501 Dateien ist der Hauptautor seit zwölf Monaten ohne Commit. `history_risk_score`: 3.307 von 3.318 Klassen OK, 10 SUPERVISE, 1 REFACTOR (`AutomaticBean`): wie im Plan vermerkt zeigt Checkstyle fast alles grün, die Kalibrierung bleibt offen.
- [x] **14c Work Insights (erledigt 2026-11-27):** `commit_messages`, `commit_risk`, `features` (mit Join-Tabelle `feature_classes`), `authors` und `author_graphs`. `author_graphs` besteht aus drei Dateien: `gitlens_insight_author_graph` (Kanten mit `shared_files`, `co_commits`, `coordination_gap_ratio`), `gitlens_insight_cross_owner_changes` und `gitlens_insight_late_night_commits` (mit `weekend_commits`). `churn_size` hat jetzt `avg_risk_score` und `max_risk_score` (leer ohne `commit_risk`). `new_to_module`: der Autor hat vorher keinen Commit im Verzeichnis einer berührten Datei. Late-Night und Wochenende nach lokaler Zeit des Committers. `insights_run` folgt der Reihenfolge von `KNOWN_INSIGHTS`. 16 Analyzer-Tests mit Handrechnung (Zeitzonengrenzen +09:00 und −08:00, Fenster `22-6`, Samstag nach lokaler Zeit, `coordination_gap_ratio` mit `co_commits = 0`, Sturm der Schwellen) und ein CLI-Test auf die elf Dateien. Checkstyle (Standardpfad, ohne Blame): 17.609 Commits, 10.698 davon mit Ticket-Key, 662 Big-Bang, 4.821 Features mit 24.004 Zeilen Klassenbezug, 767 Autoren, Lauf 3,5 s mit Cache.
  - **Befund:** `author_graph` hat bei Checkstyle 11.793 Kanten. `co_commits` ist dort fast immer 0 (nur wenige Commits mit `Co-Authored-By`), damit ist die Ratio gleich `shared_files` und die Schwelle „Ratio ≥ 2“ filtert kaum; die Kantenzahl wächst mit den Autoren im Quadrat. Nur Checkstyle-Conventional-Commits: 3 `ci` von 17.609, das Projekt nutzt die Konvention nicht. Offen: Eigene Konfig-Schlüssel für `shared_files` und Ratio (heute Konstanten 3 und 2) oder eine Obergrenze je Autor.
- [x] **14d Subcommands (erledigt 2026-11-27):** `check`, `diff` und `offboard` lesen das Verzeichnis eines früheren Laufs (`gitlens_summary.json` und `gitlens_<tabelle>.json`, `ReportReader`) und brauchen kein Repository. Ein Bericht ohne JSON-Dateien (nur `-f csv`) wird mit einem Hinweis auf `-f json` abgelehnt, ebenso eine andere `schema_version`.
  - **`check -i <Berichtsverzeichnis>`:** Regeln `truck-factor-min` (Default 2), `inactive-main-author-ratio` (WARN über 15 %, FAIL über 30 %), `single-author-file-ratio` (WARN über 20 %) und `history-risk-refactor-ratio` (WARN über 20 %, FAIL über 40 %). Die Grenzen sind Optionen (`--min-truck-factor`, `--fail-inactive-ratio` und weitere), weil der Config-Block `thresholds.*` entfallen ist (§2.8); die Defaults sind die des PoC, eigene Festlegungen ohne Quelle. Eine Regel, deren Insight im Bericht fehlt (Lauf ohne `--blame`), wird als `SKIP` genannt und nicht stillschweigend bestanden. Exit-Code 0: kein FAIL, 1: Grenze verletzt, 2: Bericht nicht lesbar. Warnungen allein ergeben 0, mit `--strict` 1. Das weicht bewusst vom allgemeinen Vertrag ab (dort ist 1 ein technischer Fehler), weil `check` als Gate in einer Pipeline dienen soll.
  - **`diff <a> <b>`:** Klassen, Truck Factor und REFACTOR-Zahl, neue und gelöste Risikoklassen (REFACTOR neu oder Hauptautor neu inaktiv, und umgekehrt) und die zehn größten Anstiege von `lines_churned`. Listen werden auf 20 Zeilen gekürzt. Berichte mit verschiedenem Zeitraumbeginn oder ohne Blame-Daten bekommen eine Notiz.
  - **`offboard -i <Berichtsverzeichnis> --remove <Person>`:** Dateien mit einem Autor nach Avelino in der Entfernungsmenge, Dateien ohne verbleibenden Autor und der neue Truck Factor, berechnet mit demselben Verfahren wie die Insight (`TruckFactorCalculator`, gemeinsamer Code) und der Abdeckung aus der Summary. Die Person ist ein Name oder Pseudonym aus dem Bericht oder eine E-Mail-Adresse mit `--anon-salt`; daraus wird das Pseudonym berechnet, die `salt_id` des Berichts muss passen. Ein Klarname allein reicht bei Pseudonymen nicht, weil das Pseudonym aus der E-Mail-Adresse entsteht (der Befehl sagt das). `-o` schreibt `gitlens_offboarding.csv`. Ohne `--blame`-Daten: Fehler mit Exit-Code 1.
  - **Tests:** 17 Tests mit Berichten aus den echten Tabellenwriters und festen Ausgaben (Golden): Reader, `check` mit FAIL, WARN, `--strict`, SKIP und Fehler, `diff` mit neuen und gelösten Klassen, Kürzung und Notizen, `offboard` mit Handrechnung (Truck Factor 2 auf 1), Tabelle, unbekannter Autor, E-Mail mit Salt. Checkstyle (Bericht mit `--blame`, JSON): `check` meldet 53 % Dateien mit inaktivem Hauptautor (FAIL über 30 %); `offboard` des Autors mit den meisten Dateien: 459 von 4.753 Dateien betroffen, 454 ohne Autor, Truck Factor 12 auf 11; `diff` gegen 14.3.0: 3.230 auf 3.306 Klassen.
  - **Befund:** Bei `diff` über wenige Wochen zeigt „neue Risikoklassen“ viele Klassen, deren Hauptautor nur durch den Zeitablauf inaktiv wurde (318 bei drei Wochen Abstand). Das ist beabsichtigt (die Zahl ändert sich mit dem Zeitpunkt), aber laut. Offen: eine Option, die nur Klassen berücksichtigt, die sich im Zeitraum auch geändert haben.
  - **Aufräumen für Phase 15:** `ThresholdChecker`, `DeltaAnalyzer` und `AppData` (PoC) werden von den Subcommands nicht mehr benutzt.

### Phase 14b, Messung Blame (2026-11-27, Core Ultra 7 165U, 8 Prozesse)

Nativer `git blame --incremental` je Datei (`GitBlame`, D32), 8 Prozesse parallel, Umfang nach D36 (alle Textdateien, die `excludePaths` bestehen; Binärdateien über `git grep -I` ausgenommen). Zum Vergleich der PoC mit JGit auf allen Textdateien.

| Projekt | Dateien | Blame gesamt | mit `since` (1 Jahr) | Zeilen (gesamt / mit `since`) | Abweichung zu JGit (Stichprobe) |
|---|---|---|---|---|---|
| Checkstyle, nur Quelldateien (3.318) | 3.318 | 94,5 s | 57,8 s | 262.733 / 83.087 | 35 von 4.883 Zeilen (0,72 %), 74 von 83 Dateien identisch |
| Checkstyle, alle Textdateien | 4.753 | **106,2 s** | 66,8 s | 992.559 / 665.786 | 280 von 10.738 Zeilen (2,61 %), 94 von 119 identisch |
| Beam, alle Textdateien | 12.800 (davon 4.719 Quellcode) | **711,5 s** | 261,4 s | 2.413.093 / 280.499 | 952 von 53.696 Zeilen (1,77 %), 265 von 320 identisch |
| PoC (JGit, 4 Threads, alle Textdateien) | 9.864 (Checkstyle) | 554 s | nicht gemessen | | |

**Einordnung**
1. **Der Umfang „alle Textdateien“ kostet bei Checkstyle wenig** (106 s gegen 94 s für nur Quellcode), weil Nicht-Quelldateien klein sind. Die Entscheidung D36 bleibt.
2. **Beam braucht knapp 12 Minuten**, mit `since` auf ein Jahr gut 4 Minuten. `since` hilft dort stark (12 % der Zeilen bleiben), bei Checkstyle wenig (67 % bleiben), weil dort viele Zeilen jung sind.
3. **Pro Datei ist nativer Blame nicht schneller als JGit** (Beam: 0,056 s je Datei im Mittel bei 8 Prozessen, also etwa 0,45 s CPU je Datei; JGit-Stichprobe 0,44 s je Datei, einfädig). Der Gewinn kommt aus dem Parallelismus und dem kleineren Umfang. Ein einziger gemeinsamer Rückwärtslauf nach `git-files-blame` (Rückstellliste Punkt 1) wäre der einzige Weg, der die Arbeit je Commit teilt. Er wird erst gebaut, wenn Beam-große Läufe mit Cache noch zu langsam sind.
4. **Abweichung zu JGit:** Die Zuordnung weicht bei 0,7 bis 2,6 % der Zeilen ab (Git ordnet verschobene und umformatierte Zeilen anders zu). Das ist kein Fehler eines der beiden, die Zeilen gehen an einen anderen Commit. Für `minor_contributors_blame` zählt nur der Autoranteil, die Abweichung ändert ihn kaum.
5. **Die Messung lief teilweise unter Last:** Während des Beam-Laufs wurde einmal kompiliert (rund 20 s). Der Wert ist eine obere Schätzung.
6. **Nächste Maßnahme: Cache je Datei (d)** mit dem Schlüssel (Pfad, letzter Commit, der die Datei berührt). Folgeläufe blamen nur Dateien, die sich geändert haben. Danach wird erneut gemessen.

### Phase 15 — Abnahme und Release (abgeschlossen am 2026-11-27, Version 0.2.0)

- [x] **Performance** (Standardpfad: Standard-Insights an, ohne Blame, ohne Cache, kalt, einzeln gemessen, Core Ultra 7 165U): **Checkstyle 11,0 s, Beam 37,2 s** (mit warmem Cache 3,5 s und 8,5 s). Zum Vergleich: PoC mit JGit 44,7 s und 94,7 s (Phase 8), nur der parallele `git log` 5,4 s und 22,7 s, neuer Reader allein (Phase 10) 7,9 s und 28 s, mit Tabellen ohne Insights (Phase 11) 11,7 s und 43 s. Gegenüber dem PoC ist der Standardpfad 4,1-mal (Checkstyle) und 2,5-mal (Beam) schneller; gegenüber dem Reader allein kommen Datei-Historie, Kopplung und Insights mit etwa einem Drittel hinzu (Checkstyle +39 %, Beam +33 %). Das ist keine Verschlechterung gegenüber Phase 8 im Sinne des Plans, weil Phase 8 keine Analyse maß. Mit `--blame`: Checkstyle 122 s kalt und 5 s mit Blame-Cache, Beam knapp 12 Minuten für den ersten Lauf.
- [x] **Determinismus-Test:** Zwei Läufe mit `csv,json,html,excel` und `--blame` geben byte-gleiche Dateien; im Workbook unterscheidet sich nur `docProps/core.xml` (Erstellzeit), alle anderen Teile sind gleich.
- [x] **Smoke-Test** mit allen Formaten und `--blame`: gitlens (18 Commits, 3,4 s), jarlens (614 Commits, 11,1 s), Checkstyle (siehe oben); `check` läuft auf allen Berichten. Fund: Bei POI erschien auf stderr „Log4j2 could not find a logging implementation“; der Excel-Writer setzt jetzt die einfache Logger-Factory vor dem ersten Zugriff.
- [x] **Leak-Test auf allen Formaten:** Ein Lauf mit CSV, JSON, Excel (entpackt), HTML, allen Insights und `--blame` enthält weder Namen, E-Mail-Teile noch Commit-Betreffe, auch nicht in Konsole, Salt und Cache. Gegenprobe: mit `--anonymize off` stehen die Namen in HTML und Workbook.
- [x] **README** (Befehlszeile, Subcommands, Konfiguration, Ausgabedateien mit Spalten, DuckDB-Join, Datenschutz, Laufzeiten, Namensabgleich), **`gitlens.yml.example`** mit Test, dass sie den Defaults im Jar entspricht, **Version 0.2.0**.
- [x] **PoC-Code entfernt** (52 Dateien): Analyzer (`BasicMetrics`, `BugFixStorm`, `ChangeCoupling`, `ChurnMatrix`, `CoAuthorshipGraph`, `CodeHealthScorer`, `CommitMessage`, `CommitRhythm`, `Delta`, `FeatureFootprint`, `Hotspot`, `Offboarding`, `Ownership`, `PackageChangeCoupling`, `PackageRollup`, `RepeatOffender`, `RiskPerCommit`, `SocialGravity`, `ThresholdChecker`, `TruckFactor`, Schnittstelle `Analyzer`), Exporter (`CsvExporter`, `JsonExporter`, `HtmlReportBuilder`, `AnalysisBundle3b`, `AnalysisBundle5`, `Exporter`), `ConfigLoader`, `GitlensConfig`, `GitHistoryReader`, `RepositoryReader`, `AuthorAnonymizer`, `MailmapReader`, `Anonymizer`, das PoC-Modell `Models.kt` (nur `FileChange` und `ChangeType` bleiben in `model/FileChange.kt`), `AnalyzeCommand` sowie die Jackson-Abhängigkeiten. Gelöschte Tests: die 12 Analyzer-Tests dieser Klassen, `ConfigLoaderTest`, `FileMetricsExportTest`, `RepositorySnapshotBuilder` und sein Test. Ihre Fachlogik ist durch die neuen Tests mit Handrechnung ersetzt (Klassen, Package, Kopplung, Insights, Subcommands). Die Architekturregel gilt jetzt für alle Pakete (`export` ohne Ausnahme).
- [x] **`scan` und `suggest-mailmap`** auf dem neuen Reader (`HistoryScan`); `suggest-mailmap` war ein Platzhalter und schlägt jetzt `.mailmap`-Zeilen vor (gleiche Adresse unter mehreren Namen, gleicher Name unter mehreren Adressen). Beide geben Klarnamen aus (Zweck des Werkzeugs), das README sagt es.

**Offene Punkte nach dem Release** (keiner blockiert 0.2.0): Kalibrierung von `history_risk_score` (Checkstyle fast alles OK), Schwellen von `author_graph` (11.793 Kanten bei Checkstyle), `diff` nur für geänderte Klassen, Verfeinerung von `CROSS_TECH` bei gleicher Technologie, die Zeile `Git Commit SHA` in der jarlens-Summary, ein gemeinsamer Rückwärtslauf für Blame nach `git-files-blame`, falls Läufe auf sehr großen Repositories zu lang bleiben.

---

## 6. Insights (PoC-Analysen im neuen Rahmen)

**Begriff:** *Insights* (früher Arbeitsbegriff „Extensions“). Zwei Gruppen: **Code Insights** (Schlüssel `class_fqn` oder `package_name`) und **Work Insights** (Schlüssel `author`, `commit_sha`, `issue_key`).

**Scope:** Die Insights bleiben vollständig erhalten und werden migriert, auch die ohne Dateibezug (Commit, Autor, Issue). Sie sind für die Analyse von Arbeitsweisen und möglichen Problemen gedacht und haben ihre eigenen Schlüssel. Sie sind nicht Teil des Jarlens-Joins.

**Standard:** an sind `churn_size`, `repeat_offenders`, `bugfix_storms`, `commit_risk`, `commit_messages`, `features`, `authors`, `author_graphs`. Aus sind `ownership_doa` und `history_risk_score`, weil sie Blame brauchen (D5). `--insights a,b` ersetzt die Standardmenge, `--blame` fügt `ownership_doa` und `history_risk_score` zur aktuellen Menge hinzu, `--insights none` schaltet alle ab; in der Config ersetzt `insights.enabled` die Standardmenge (§2.8). Ihre Dateien heißen `gitlens_insight_<name>.csv/.json`, tragen `class_fqn`, `package_name` oder `author` als ersten Schlüssel und folgen denselben Regeln (snake_case, sortiert, UTF-8).

| Insight | Bisheriger Analyzer | Schlüssel | Hinweis |
|---|---|---|---|
| `churn_size` | HotspotAnalyzer (umbenannt) | `class_fqn` | Spalten `loc`, `churn_size_score` (`commit_count_total × ln(1 + loc)`, recency-gewichtet, Formel in §2.7, Punkt 8; Zeilen aus dem Blob, kein Blame), `churn_size_rank` und `mean_days_between_changes` (Mittelwert der Tage zwischen aufeinanderfolgenden Commits der Klasse, leer unter 2 Commits). **Kein Hotspot im Sinne von Tornhill** (Änderungshäufigkeit × Komplexität), weil keine Komplexität enthalten ist. Den Hotspot gibt es erst im Join mit der jarlens-Komplexität, die README liefert die DuckDB-Abfrage. Der Schwellenwert `insights.stableMeanPeriod` (Dauer, Default `90t`, früher `mtbcStableDays`) markiert Klassen als stabil. |
| `ownership_doa` | OwnershipAnalyzer, TruckFactorAnalyzer | `class_fqn`, `package_name` | DoA und Truck Factor **nach Avelino** (§2.7, Punkt 1), dazu `main_author_inactive`, `single_author_file` und `minor_contributors_blame` (§2.7, Punkt 2). Das ist der einzige Teil, der Blame braucht. |
| `repeat_offenders`, `bugfix_storms` | gleichnamig | `class_fqn` | Beide nutzen ausschließlich `filters.bugfixPatterns` (der PoC hatte zwei verschiedene Definitionen). Parameter extern: `insights.repeatOffenders.minCommits` (Default 3), `insights.bugfixStorm.minFixes` (Default 3) und `insights.bugfixStorm.window` (Dauer, Default `30t`). Die Parameter sind eigene Festlegungen ohne Quelle. |
| `commit_risk` | RiskPerCommitAnalyzer | `commit_sha` | Spalte `risk_score` (0 bis 10) und Flags `big_bang` (nach `insights.bigBang.*`, nicht nach `maxFilesPerCommit`), `late_night`, `churn_size_touch` (berührt eine der 50 Klassen mit dem höchsten `churn_size_rank`), `no_issue_key`, `new_to_module`. **Heuristik, nicht validiert:** Die Gewichte (Default 3, 2, 2, 1,5, 1,5) stehen in `insights.commitRisk.weights`, nicht im Code. Aggregate je Klasse (`avg_risk_score`, `max_risk_score`) kommen als Spalten in `gitlens_insight_churn_size`. |
| `commit_messages` | CommitMessageAnalyzer | `commit_sha` | Conventional Commits, Hygiene, Big-Bang-Commits, Anteil der Commits mit Ticket-Key. Analyse der Arbeitsweise. |
| `features` | FeatureFootprintAnalyzer | `issue_key` | Ein Feature ist die Menge der Commits mit demselben Ticket-Key (§2.5, Punkt 8). Zwei Dateien: `gitlens_insight_features` (eine Zeile je Ticket: `issue_key`, `commit_count`, `author_count`, `class_count`, `package_count`, `first_commit_date`, `last_commit_date`) und `gitlens_insight_feature_classes` (eine Zeile je Ticket und Klasse: `issue_key`, `class_fqn`, `package_name`, `commit_count`). Die zweite Tabelle ist die Join-Tabelle zu jarlens: Welche Klassen und Packages gehören zu welchem Feature. |
| `authors` | BasicMetrics (Autor-Teil) | `author` | Lebenszyklus: erster und letzter Commit, Zahl der Commits und Klassen. Der Rhythmus steht in `author_graphs`. |
| `author_graphs` | CoAuthorship-, SocialGravity-, ChurnMatrixAnalyzer, CommitRhythm (umbenannt, §2.7) | `author` | Graph-Daten als JSON: Kanten `shared_files` und `co_commits`, `coordination_gap_ratio`, `cross_owner_changes`, `late_night_commits`. |
| `history_risk_score` | CodeHealthScorer (umbenannt) | `class_fqn`, `package_name` | Gewichteter Score aus Git-Historie (Churn, `minor_contributors_blame`, Truck Factor, `fractal_value`, `main_author_inactive`). Heißt nicht „Code Health“, weil CodeScene diesen Namen für ein Qualitätsmaß aus dem Quelltext verwendet. Bleibt **beta**. Die Kalibrierung (Checkstyle zeigt fast alles grün) ist offen und gehört nicht in die PRD-Ausgabe. Config-Block `insights.historyRisk.weights` (früher `codeHealth.weights`). |
| `offboarding` | OffboardingSimulator | – | Weiter als Subcommand `gitlens offboard`. Liest die Autorenlisten aus `gitlens_insight_ownership_doa.json` und setzt daher einen Lauf mit `--blame` voraus. |

**Wide-Table aus Phase 7a:** Die Idee „alles in einer Zeile“ wird durch Joins über die Schlüssel ersetzt. In der README steht eine DuckDB-Abfrage, die `gitlens_classes` mit den Insights und mit jarlens verbindet.

---

## 7. Tech-Stack

| Bereich | Heute | Neu |
|---|---|---|
| Git | JGit 7.1 | Historie über parallelen `git log`-Subprozess (D3), JGit nur für Blobs und Blame. `git` ist Laufzeitabhängigkeit. |
| CLI | Clikt 4.4 | Clikt (Exit-Code 2 für Usage-Fehler) |
| YAML | Jackson | kaml |
| JSON | kotlinx-serialization | unverändert |
| CSV | selbst geschrieben | `kotlin-csv` wie jarlens, oder beim Eigenbau bleiben (kleine Entscheidung in Phase 9) |
| Excel | – | Apache POI wie jarlens |
| HTML | kotlinx.html | unverändert |
| Tests | JUnit 5 + Kotest-Matcher | **Nur JUnit 5** (`Assertions`), kein Kotest, kein `kotlin-test`. Dazu ArchUnit und Golden-Files. Die 64 vorhandenen Tests sind bereits umgestellt und grün. |
| JVM | Toolchain 21 | unverändert (PRD fordert 17+, 21 erfüllt das) |

---

## 8. Risiken

| Risiko | Gegenmaßnahme |
|---|---|
| Laufzeit bei großen Repos (Phase 8: 22,7 s auf Beam mit 49.197 Commits, Notebook mit 15-W-CPU; Richtwert, D31) | Paralleler `git log` (D3), Snapshot-Cache für Folgeläufe, `-s` empfehlen. |
| `git` fehlt, ist zu alt oder verhält sich je nach Version anders | Mindestversion prüfen (Phase 10), Optionen ausdrücklich setzen, Test mit fremder `~/.gitconfig`, Äquivalenztest auf zwei Repos. |
| Blame dauert Minuten (542 bis 566 s auf Checkstyle) | Nur für die Insights `ownership_doa` und `history_risk_score`, Hinweis in README und Hilfe. |
| Ohne `since` liest der Lauf die volle Historie und ist bei großen Repos langsamer | Snapshot-Cache, kein Blame im Standardpfad, `-s` empfehlen und in der README mit Laufzeit nennen. |
| `*_total` mit `since` wird als Lebenszeit-Wert gelesen | Summary nennt den Bereich (`window_start_date`, `window_end_date`), README erklärt die relative Bedeutung (§2.3). |
| Kotlin-Dateien ohne Klasse (nur Top-Level-Funktionen) heißen im Bytecode `DateinameKt` | Beim Join-Test in Phase 11 prüfen. Falls nötig, Alias-Spalte oder Join-Regel in der README. |
| PRD-Schlüssel `class_fqn` bei mehreren Top-Level-Klassen in einer Datei | Erste Regel: Dateiname. Fälle im Join-Test sichtbar machen. |
| Änderung an Spalten und Dateinamen bricht vorhandene Konsumenten (`check`, `diff`, gespeicherte Reports) | Neue `schemaVersion`. Alte `app-data.json` wird nicht mehr gelesen. Das steht in der README. |
| Der History-Risk-Score wirkt wissenschaftlich, ist aber unkalibriert | Insight, Label „beta“, nicht Teil der PRD-Ausgabe. |
| Rebase und Cherry-Pick ändern das Committer-Datum, Uhrabweichungen stören den Abbruch bei `since` | Bekannte Grenzen (§2.3, Punkt 8). README nennt sie, ein Test dokumentiert das Verhalten. |
| jarlens-Spalte `Source File` fehlt zur Abnahme von Phase 11 | Vorbedingung D30. Ohne sie Abnahme über `class_fqn` mit Ursachenliste. |
| Zeitstempel in der Summary verhindert byte-gleiche Läufe | Injizierbare Uhr, Golden-Tests setzen sie fest. |

---

## 9. Entscheidungen (D1 bis D36; keine offen)

| # | Frage | Empfehlung |
|---|---|---|
| D1 | Insights als eigene Dateien oder zusätzliche Spalten in den PRD-Tabellen? | **Entschieden: eigene Dateien.** Die PRD-Tabellen bleiben exakt nach Spezifikation, die Insights joinen über dieselben Schlüssel. |
| D2 | Kotlin-Parser für den X-Ray | **Entfällt.** Ohne Methoden-Ebene braucht Gitlens keinen AST-Parser. Die Bewertung in §10 bleibt als Nachschlagewerk, falls die Ebene später doch kommt. |
| D3 | Reader: JGit, Subprozess oder Hybrid? | **Entschieden 2026-11-26: Hybrid.** Paralleler `git log`-Subprozess für Historie und Zeilen, JGit nur für Blobs und Blame, `git` Pflicht, kein Rückfall-Reader. Messung, Begründung und Regeln: §5, Phase 8. |
| D4 | Was passiert mit den Subcommands `check`, `diff`, `offboard`? | **Entschieden:** alle behalten und auf die neuen JSON-Dateien umstellen (Phase 14d). |
| D5 | Blame im Standardpfad? | **Entschieden: Nein**, nur in dem Insight `ownership_doa`. |
| D6 | `active_authors_ratio` (PRD 3.1) ist nicht eindeutig. | **Entschieden und geändert 2026-11-26.** Die erste Definition („im Fenster aktiv“) war mit dem Fenster = gelesener Zeitraum immer 1,0. Neu: aktiv = mindestens ein Commit im Repository innerhalb von `analysis.activeAuthorPeriod` (Dauer, Default `2m`, konfigurierbar) vor `window_end_date`. In die README aufnehmen. |
| D7 | Soll `--formats` auch als `--format` (jarlens) gelten? | **Entschieden: Nein**, PRD-Schreibweise. Ein versteckter Alias ist nicht Teil dieses Plans. |
| D8 | `coupling_degree`: `shared/min` (PRD) oder `shared/average` (Code Maat)? | **Entschieden: `shared/average`** (Code Maat). PRD 3.4 wird angepasst. `jaccard_index` bleibt. |
| D9 | Insights ohne Datei-Bezug (Commit, Autor, Issue) und `offboard` | **Entschieden: bleiben und werden migriert.** Sie dienen der Analyse von Arbeitsweisen und Problemen. |
| D10 | Anonymisierung | **Entschieden: konsistent in allen Ausgaben, Standard an, abschaltbar.** Konzept in §12. |
| D11 | Offboarding als eigener Subcommand oder als Insight? | **Entschieden: eigener Subcommand** `gitlens offboard`. Siehe §12.3. |
| D12 | Begriffe | **Entschieden 2026-11-26:** Truck Factor und Change Coupling, kein Bus Factor, kein Temporal Coupling, auch nicht als Alias. §2.2. |
| D13 | Zeitraum | **Entschieden:** `since` und `until` wie im PoC (Reader bricht am Fensterrand ab), `*_total` relativ zum gelesenen Zeitraum, ohne `since` volle Historie, kein Default `12m`, keine Unterfenster, `window_start_date` leer ohne `since`, kein Zusatzfeld. §2.3. |
| D14 | Snapshot-Cache | **Ersetzt durch D26.** |
| D15 | Muster aus Commit-Messages | **Entschieden:** alle extern in `gitlens.yml` (Bugfix, Ignore, Issue-Key, Conventional Commits, Feature-Tags), Defaults in `default-gitlens.yml`, ungültiger Ausdruck beendet den Lauf mit Exit-Code 1. CLI-Flags nur `--bugfix-pattern` und `--issue-key-pattern`. §2.5. |
| D16 | Ticket-Keys und Features | **Entschieden:** Feature = Commits mit gleichem Ticket-Key, Join-Tabelle `gitlens_insight_feature_classes`. Keine Ausschlussliste (`issueKeyIgnore`), keine Zuordnung von Keys aus Merge-Messages. §2.5, Punkt 8. |
| D17 | Methoden-Ebene | **Entschieden: keine.** PRD 3.2, `methods:`-Config und Methoden-Join sind entfernt, PRD 4.1 hat den Rückfall-Join über den Dateinamen. |
| D18 | Kennzahl „Bus Factor“ des PRD | **Entschieden:** `class_majority_authors` und `package_majority_authors` (kleinste Zahl Autoren mit über 50 % der Commits), kein Truck Factor. Der Truck Factor gilt nur nach Avelino (Insight `ownership_doa`). §2.2, `research/METRICS-VERIFICATION.md`. |
| D19 | Namen der Spalten und Insights | **Entschieden:** `lines_churned`, `days_since_first_commit`, `churn_size` (`churn_size_score`), `mean_days_between_changes`, `history_risk_score`. §2.7 für `main_author_inactive`, `single_author_file`, `minor_contributors_blame`, `coordination_gap_ratio`, `cross_owner_changes`, `late_night_commits`; SOC entfällt. |
| D20 | Dauerangaben | **Entschieden:** ein Format `<n><t\|w\|m\|j>` für alle Dauern, Schlüssel enden auf `Period`. §2.6. |
| D21 | Late-Night-Fenster | **Entschieden:** konfigurierbar über `insights.lateNightHours`, Default `0-4` in lokaler Committer-Zeit. §2.7, Punkt 4. |
| D22 | DoA und Truck Factor in der Insight `ownership_doa` | **Entschieden:** exakt nach Avelino et al. (2016); die Abweichungen des PoC (`DL`, `AC`) entfallen. §2.7, Punkt 1. |
| D23 | Umbenennung im PoC-Code | **Entschieden:** erst, wenn der Code ins Produkt übernommen wird (Phasen 9 bis 14). |
| D24 | Wirkung von `maxFilesPerCommit` | **Entschieden:** nur Change Coupling. Klassen- und Package-Werte zählen große Commits mit; die Summary nennt `coupling_commits_excluded`. §2.3, Punkt 6. |
| D25 | Zeitbasis | **Entschieden:** Committer-Datum überall, RevWalk danach sortiert, Kalenderdaten in UTC, `until` einschließlich; lokale Zeit nur für Late-Night und Wochenende. §2.3, Punkt 8. |
| D26 | Snapshot-Cache | **Entschieden:** Wiederverwendung nur bei exakt gleichem Schlüssel (SHA, Zeitraum, Pfade, Blame, Muster, Mailmap, Anonymisierung, Versionen), keine Ableitung eines `since`-Laufs aus einem Voll-Snapshot. §2.3, Punkt 7. |
| D27 | Zeilenzahl und `churn_size` ohne Blame | **Entschieden:** `loc` aus dem Blob am analysierten Commit; `churn_size_score = commit_count_total × ln(1 + loc)` mit Halbwertszeit; `cross_owner_changes` nutzt den commit-basierten `main_author`. §2.7, Punkte 3 und 8. |
| D28 | Pipeline und Anonymisierung | **Entschieden:** `Read → Message-Merkmale → Mailmap → Anonymize → Filter → Index → Analyze → Writers`; Rohtext der Messages verlässt das Modell im anonymisierten Modus; Umsetzung in Phase 10, Leak-Test in Phase 10 und 15. §2.4, §12.2. |
| D29 | CLI-, Config- und Summary-Schema | **Entschieden:** vollständig in §2.8 und §2.9; unbekannte Schlüssel sind Fehler; Test-Quellen sind im Default ausgeschlossen. |
| D30 | jarlens-Spalte `Source File` | **Entschieden:** Vorbedingung für die Abnahme von Phase 11, umgesetzt vom jarlens-Eigentümer. **Erfüllt mit jarlens 0.14.0** (bei allen Klassen gefüllt); die Zeile `Git Commit SHA` in `summary.csv` fehlt noch. §11. |
| D31 | Laufzeitvorgabe „50.000 Commits unter 20 s“ (PRD 5) | **Entschieden 2026-11-26: entfällt als Anforderung.** Sie war nur eine grobe Richtlinie. Gemessen sind 22,7 s auf Beam (Phase 8); Phase 15 vergleicht mit diesen Werten, ohne Zeitlimit. |
| D32 | Abhängigkeit von `git-files-blame` für Blame | **Entschieden 2026-11-26: keine Abhängigkeit.** Ansätze werden übernommen, ein Nachbau nur, wenn nativer paralleler `git blame` nach Umfangsbeschränkung, `since` und Cache zu langsam bleibt und der Aufwand vertretbar ist. §5, Phase 8, D3 Punkt 7. |
| D33 | Kotlin- und Bibliotheksversionen | **Entschieden 2026-11-26:** wie jarlens: Kotlin 2.3.0, kaml 0.83.0, kotlinx-serialization 1.8.1, ArchUnit 1.5.1. Clikt bleibt bei 4.4. Phase 9. |
| D34 | Festlegungen des Readers (Phase 10) | **Entschieden 2026-11-26:** Mindestversion git 2.31; Mailmap über Git (`%aN`, `%aE`, `git check-mailmap`) statt eigenem Parser; `ignoreMergeCommits: false` liest Merges mit den Änderungen gegen den ersten Elternteil; der Salt liegt nie im Repository oder im Output; ein Lauf mit `--write-mapping` legt keine Namen im Cache ab; Pseudonyme werden bei Kollision verlängert. Phase 10. |
| D35 | Test-Assertions | **Entschieden (2026-11-27):** AssertJ (`assertThat`) für Assertions, JUnit 5 bleibt Test-Framework. Alle Tests sind umgestellt (2026-11-27, 355 Tests unverändert grün); neue Tests nutzen ausschließlich AssertJ. |
| D36 | Blame-Umfang | **Entschieden 2026-11-27:** alle Textdateien, die `includePaths`/`excludePaths` bestehen (nicht nur Klassen), damit Dateien ohne JVM-Klasse Blame-Werte bekommen. Gitlens ist ein eigenständiges Werkzeug (§2.7, §5, Phase 8, D3 Punkt 7). |

---

## 10. Kotlin-Parser: Bewertung (verworfen mit D2 und D17, nur Nachschlagewerk)

**Nicht Teil des Vorhabens**, siehe Rolle oben. Die Recherche bleibt für den Fall, dass eine Methoden-Ebene später gebraucht wird.

Anforderung: Kotlin muss unterstützt werden, leichtgewichtig, wartbar, erprobt. Größe ist nachrangig, wenn es keine gute Alternative gibt.

| Option | Reife | Größe | Risiko |
|---|---|---|---|
| `kotlin-compiler-embeddable` (PSI) | Derselbe Parser wie der Kotlin-Compiler. Detekt und ktlint bauen darauf. Folgt neuen Sprachfeatures sofort. | Rund 55 MB (Version 2.1.20: 56,9 MB) | API des `KotlinCoreEnvironment` ist nicht stabil. Version pinnen, Aufruf in einer Klasse kapseln. |
| ANTLR-Grammatik (`app.cash.kotlin-editor:grammar`, `kotlinx.ast`) | Cash App pflegt die Grammatik (aus der offiziellen Kotlin-Grammatik). `kotlinx.ast` hatte den letzten Push im August 2024. | wenige MB | Grammatik hinkt der Sprache hinterher, langsamer, große Parse-Bäume. Ob `kotlin-editor` aktuell gepflegt wird, habe ich nicht geprüft. |
| Tree-sitter (`bonede/tree-sitter-ng`, `jtreesitter`) | Fehlertolerant, schnell. | klein, plus Native-Libs | `jtreesitter` braucht JDK 22. Ob `tree-sitter-ng` eine Kotlin-Grammatik mit Natives für Windows, Linux und macOS mitliefert, habe ich nicht verifiziert. Packaging-Risiko. |

**Frühere Empfehlung, gilt nicht mehr:** `kotlin-compiler-embeddable` (PSI). Sie hing an der Methoden-Ebene, die entfallen ist (D17). Der Header-Scanner aus §4 braucht keinen Parser.

---

## 11. Jarlens-Seite: Schlüssel ergänzen

Jarlens führt und lässt sich anpassen. Befund aus `jarlens/reports/jarlens-0.10.0/`, am 2026-11-26 im Quelltext von jarlens 0.11.0 nachgeprüft (kein `visitSource`, keine Spalte `Source File`):

| Datei | Vorhandene Schlüssel | Bewertung |
|---|---|---|
| `classes.csv` | `Class`, `Package` | Passt zu `class_fqn` und `package_name`. Bei Kotlin-Dateien mit nur Top-Level-Funktionen heißt die Klasse `DateinameKt`, bei mehreren Klassen pro Datei gibt es keinen eindeutigen Dateibezug. |
| `packages.csv` | `Package` | Passt zu `package_name`. |
| `summary.csv` | `Provenance`-Zeilen (JAR, Version, Analysis Date, Merge Nested …) | Keine Git-SHA. Der Konsistenztest aus PRD 4.2 ist so nicht möglich. |

Jarlens liest das `SourceFile`-Attribut der Klassen heute nicht (`visitSource` kommt im Quelltext nicht vor). Vorschlag, beide Änderungen sind additive Spalten bzw. Zeilen:

1. **`classes.csv`: neue Spalte `Source File`** (aus dem `SourceFile`-Attribut, z. B. `Foo.kt`, am Ende der Tabelle). Gitlens kennt zu jeder Datei `package` und `repo_path`. Der Join über `Package + Dateiname` löst `DateinameKt`, mehrere Klassen pro Datei und Inner Classes in einem Schritt. `class_fqn` bleibt der Hauptschlüssel, `Source File` der Rückfall.
2. **`summary.csv`: Provenance-Zeile `Git Commit SHA`** (per Parameter, z. B. `--git-sha`, oder aus dem JAR-Manifest). Gitlens schreibt die SHA in `gitlens_summary.json`, das Join-Skript warnt bei abweichenden Ständen.

Die Methoden-Spalten aus dem ersten Entwurf (`Method Signature`, `Last Line`) entfallen.

**Gitlens-Seite:** Der Klassen-Export enthält `repo_path`, daraus ergibt sich der Dateiname für den Rückfall-Join. PRD 4.1 wird um den Rückfall und die SHA ergänzt, PRD 3.2 und der Methoden-Join entfallen.

**Stand 2026-11-27 (jarlens 0.14.0):** Anforderung 1 (`Source File`) ist erfüllt, Anforderung 2 (`Git Commit SHA` in `summary.csv`) ist **offen**. Zur Abnahme von Phase 11 siehe dort und `research/phase11/`.

**Abnahme (Phase 11, Vorbedingung D30):** Die Trefferquote wird von Jarlens aus gemessen: Anteil der Jarlens-Klassen, die eine Gitlens-Zeile bekommen. Ziel über 95 % für Klassen mit Quelle im Repository (generierte Klassen und Bibliotheken ausgenommen). Nicht gefundene Schlüssel werden aufgelistet.

---

## 12. Datenschutz: Anonymisierung

### 12.1 Anforderung
Die Anonymisierung (genauer: Pseudonymisierung) gilt **konsistent für alle Ausgaben** (CSV, JSON, Excel, HTML, Summary, Insights, Konsolenausgabe, Log). Sie ist **standardmäßig an** und lässt sich abschalten.

```
--anonymize pseudonymize | role-only | off      (Standard: pseudonymize)
anonymize.mode: pseudonymize                    (Config, CLI überschreibt)
```

### 12.2 Konzept: Konsistenz durch Aufbau, nicht durch Disziplin
1. **Eine einzige Stelle.** Die Pseudonymisierung läuft genau einmal, nach Reader, Message-Merkmalen und Mailmap, in der Reihenfolge aus §2.4: `Read → Message-Merkmale → Mailmap → Anonymize → Filter → Index → Analyze → Writers`. Vorher wird aus jeder Message abgeleitet, was die Analyzer brauchen (Bugfix-Treffer, Ignore-Treffer, Issue-Keys, Conventional-Commit-Typ, `Co-Authored-By`-Identitäten, Hygiene-Flags, Länge). Im anonymisierten Modus wird der Rohtext danach aus dem Modell entfernt; nur mit `--anonymize off` bleibt der Betreff erhalten. Analyzer und Writer sehen nur Pseudonyme und Merkmale. Ein Writer kann keine Klarnamen ausgeben, weil das Modell sie nicht enthält.
2. **Reihenfolge:** `.mailmap` zuerst (Identitäten zusammenführen), dann pseudonymisieren. Sonst hätte dieselbe Person zwei Pseudonyme.
3. **Pseudonym:** `author-<HMAC_SHA256(salt, kanonische Identität)[0..8]>`, deterministisch. Gleicher Salt ergibt gleiches Pseudonym über alle Läufe, Dateien und Insights hinweg.
4. **Was wird ersetzt:** Autorname, Autor-E-Mail, Committer, `Co-Authored-By`- und `Signed-off-by`-Trailer (Name und E-Mail), `main_author`, `author_list`, Autorenpaare in Graphen, Offboarding-IDs.
5. **Freitext:** Commit-Texte lassen sich nicht zuverlässig bereinigen (Namen im Text). Deshalb gibt es im anonymisierten Modus **keinen Rohtext der Commit-Messages** in den Ausgaben, nur abgeleitete Werte (Typ, Issue-Keys, Hygiene-Flags, Länge). Mit `--anonymize off` darf der Betreff in den Big-Bang- und Risiko-Listen stehen.
6. **Salt:** `--anon-salt`, Datei oder Config. Ohne Angabe wird einmal ein zufälliger Salt erzeugt und im Benutzerverzeichnis (`~/.gitlens/salt`) abgelegt, **nicht** im Output und nicht im Repo. So bleiben Läufe auf derselben Maschine vergleichbar (`diff`) und deterministisch. Tests setzen einen festen Salt.
7. **`role-only`:** Autoren heißen `author-1`, `author-2` … nach Reihenfolge des ersten Commits. Nicht über Läufe stabil, nur für einzelne Berichte.
8. **Mapping:** `gitlens_anon_mapping.csv` (Pseudonym zu Klarname) wird **nur mit `--write-mapping`** geschrieben und nie in HTML oder Excel eingebettet.
9. **Summary:** `gitlens_summary.json` nennt `anonymization_mode` und eine `salt_id` (die ersten 8 Hex-Zeichen von SHA-256 des Salts). So erkennt `diff`, ob zwei Berichte vergleichbar sind.
10. **Cache:** Der Snapshot-Cache wird **nach** der Pseudonymisierung geschrieben und liegt im Benutzerverzeichnis, nicht im Output. Der Schlüssel ist der aus §2.3, Punkt 7 (er enthält Modus, `salt_id`, Mailmap-Hash und Muster-Hash). Im Standardmodus liegen damit keine Klarnamen auf der Platte.

### 12.3 Offboarding (entschieden, D11)
Das Offboarding-Insight braucht als Eingabe eine Person („wer geht?“). Das spricht für einen eigenen Subcommand `gitlens offboard`: Es ist eine Was-wäre-wenn-Rechnung auf einem vorhandenen Bericht und wird mehrfach mit verschiedenen Personen wiederholt, ohne den Reader neu zu starten. Er nimmt die Person als Pseudonym oder als Klarnamen. Bei einem Klarnamen berechnet er das Pseudonym mit demselben Salt, es gibt keine Mapping-Datei.

### 12.4 Prüfung (Pflicht-Test)
**Leak-Test:** Ein Fixture-Repo mit auffälligen Namen und E-Mails (`Zora Zebra <zora.zebra@example.test>`). Nach dem Lauf werden **alle** Dateien im Output (CSV, JSON, HTML, `.xlsx` entpackt, Summary, Log, Konsolenausgabe) nach Namen, E-Mail-Teilen und Commit-Betreffen durchsucht. Das Ergebnis muss leer sein. Zusätzlich: gleicher Salt zweimal laufen lassen, die Ausgabe muss byte-gleich sein. Mit `--anonymize off` muss der Test den Namen finden (Gegenprobe).
