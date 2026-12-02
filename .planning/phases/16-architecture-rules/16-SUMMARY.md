# Phase 16 Zusammenfassung: Architektur-Regeln

**Abgeschlossen:** 2026-12-02.

**Status:** umgesetzt und als **0.3.0** released (Commit `chore: release 0.3.0`, annotierter Tag `v0.3.0`, lokal; Push steht aus). Die Patch-Releases 0.2.1 und 0.2.2 entfielen auf Wunsch des PO.

## Was jetzt gilt
- **Typisierte Pipeline (D37):** `AnalysisRunner.run` baut Stufen aus Steps; jeder Step nennt Eingänge und Ergebnis, der Konstruktor prüft die Reihenfolge. Die Ausgabe ist byte-gleich zu 0.2.0 (Vergleich zweier Jars).
- **R1 compute once:** `FileFacts`, `PackageFacts`, `CommitFacts` entstehen einmal im `FactsStep`; nur `FactsBuilder` nutzt Touches und entfernt doppelte Commits (zwei Tests).
- **R2 Descriptions am Model (D38, D40):** `Metric` ist die Registry mit Description ohne Standardwert; Tabellen, Summary-Tests und die neue Legende `gitlens_metrics_legend` (immer, vier Formate) lesen sie; die README-Spaltentabelle wird gegen sie geprüft (D39). Zahlen formatiert nur `MetricText`; `check` bleibt bei ganzen Prozent.
- **Erzwingen:** ArchUnit (Schichten inklusive `Pipeline`, keine Zyklen, Steps, Library-Grenzen) und drei Quellscans; `CONVENTIONS.md` sagt je Regel, was sie hält.

## Einzige neue Ausgabe
Die Legende (zwei Dateien, ein Excel-Sheet, ein HTML-Abschnitt). Schema-Version bleibt 1; jede andere Datei ist gleich.

## Zusammenfassungen der Pläne
`16-01-SUMMARY.md` (Pipeline), `16-02-SUMMARY.md` (Facts), `16-03-SUMMARY.md` (Registry, Legende), `16-04-SUMMARY.md` (Formatierung), `16-05-SUMMARY.md` (Erzwingen, Doku).

## Nach dem Release 0.3.0: Review der Legende (2026-12-02)
Der PO ließ die Legende gegen die Quellen prüfen (`gitlens_metriken_legende_review.md`, ungetrackt im Root). Ich habe das Review gegen Code, `METRICS-VERIFICATION.md` und die Primärquellen geprüft und die Quellen gelesen (`research/LITERATURE.md` 1.8, `research/METRICS-VERIFICATION.md`, dritte Prüfrunde).
- **Bestätigt und behoben** (`7ee3fa2`, nur Legendentexte, unveröffentlicht, `CHANGELOG.md` unter `[Unreleased]`): interne Nummern `(D24)`, `(D8)` und ein Verweis auf eine nicht beschriebene Tabelle; eigene Texte und `coupling_type` für die Package-Coupling-Tabelle (dort immer `CROSS_PACKAGE`); die unbenutzte Einheit `text`; Skalenrichtung der zwei Risiko-Scores; `rel_churn` ist nicht das Maß von Nagappan und Ball; Herkunft der DoA-Gewichte (Fritz et al. 2010); `FA` als erster Autor im gelesenen Zeitraum; `coupling_degree` als Verhältnis, wo Code Maat Prozent ausgibt; Storms ohne Überlappung; `stable` unter zwei Commits; `loc` mit allen Zeilen; Committer-Zeit; was `coordination_gap_ratio` nicht misst. `MetricRegistryTest` verbietet `(D<n>)` in einer Description.
- **Nicht übernommen:** Vorschläge, die den Output-Vertrag ändern würden (siehe unten), ungeprüfte Literaturangaben und die Formulierung „FA = Dateiersteller“ (falsch bei gesetztem `since`).
- **Entdeckt beim Umsetzen:** Das Review lobte den Text zu `analysis_timestamp`, der aber nur für CSV und JSON stimmte; HTML und Workbook tragen ihre Erstellzeit. Korrigiert.

## Offen für den PO (Stand 2026-12-02)
1. **Push** von `main` und `v0.3.0`: nur auf Zuruf.
2. **Release 0.3.1** für die korrigierten Legendentexte (Version, CHANGELOG, Tag), oder sie bleiben bis zum nächsten Release liegen.
3. **Entscheidungen, die den Vertrag betreffen** (aus dem Review, nicht umgesetzt): die Spalten `commit_count_window` und `distinct_authors_window` (immer gleich den `*_total`-Spalten) behalten oder streichen; den Namen `history_risk_score` behalten oder in `history_health_score` ändern (dann kehrt sich die Polarität nicht um, aber der Name sagt „Gesundheit“); Late Night und `commit_date` weiter in Committer-Zeit (D25) oder Autor-Zeit.
4. **Nächste Iteration:** prototypischer Vergleich eines gemeinsamen Rückwärtslaufs für Blame gegen `git blame` je Datei (D32), als Evaluation.
5. **Lücke:** eine Zeilen-Property ohne Spalte fällt nicht auf (`16-05-SUMMARY.md`).
6. `gitlens_metriken_legende_review.md` im Root: committen (etwa unter `research/`) oder löschen.

## Lehren aus der Phase
- Eine Probe, die jede neue Regel absichtlich verletzt, hat zwei Fehler **in den Tests selbst** gefunden: ein Steuerzeichen statt `\b` in einer Regex (der Scan fand nichts) und eine übersehene dritte Nummer `(D24)`. Ein Test, der nur grün gesehen wurde, ist nicht geprüft.
- Beim Schreiben von Quelltext über Skripte gehen Escape-Zeichen verloren; Muster mit Backslash direkt in die Datei schreiben und danach lesen.
- Vergleiche zweier Jars brauchen eine Baseline des letzten Commits, nicht der letzten Version; ein Worktree liefert sie ohne `git stash`.
- Texte aus Papers stützt nur, wer das Paper gelesen hat; Zuschreibungen aus dem Gedächtnis (etwa die DoA-Formel) sind erst nach dem Lesen Text im Report.

## Prüfungen vor dem Release 0.3.0 (2026-12-01)
- **Ausgabe:** Vergleich zweier Jars (Stand mit Legende `0399bd8` gegen den Kandidaten) auf `gitlens`, `checkstyle` und `beam`, je Standardlauf, `--blame` und vier Insight-Teilmengen, alle Formate: jede Datei Byte für Byte gleich. Einziger Unterschied ist `xl/sharedStrings.xml` jedes Workbooks, und dort nur Versionsnummer (0.2.0 gegen 0.3.0) und Zeitstempel (an allen 18 Workbooks geprüft); das Vergleichsskript maskiert beides in dieser Datei nicht. Zusätzlich zeigt `--version` die neue Version.
- **Laufzeit** (checkstyle, `--no-cache`, abwechselnd): ohne Blame 11,6 bis 12,5 s bei beiden Jars (5 Paare); mit Blame 132 bis 134 s gegen 138 bis 141 s für 0.2.0 (2 Paare). **Heap** vor GC: 189 und 237 MB gegen 196 und 224 MB. Kein Rückgang. Ein erster Messlauf ohne Blame war durch einen gleichzeitigen Lauf gestört und wurde wiederholt.
- **Equivalence-Test** (`-Dgitlens.equivalence=true`): grün.
- **Join mit jarlens 0.16.1** (`--merge-nested`) auf `checkstyle-14.4.0-all.jar` und gitlens auf `7092d5fe55`: 99,2 % ohne generierte Klassen (498 von 510; acht generierte ANTLR-Klassen und vier Klassen, die erst in 14.4.0 entstanden), genau wie mit 0.14.0. Nicht neu geprüft: das Kotlin-Projekt (gitlens selbst).

## Phase 17
Werkzeuge: detekt, JaCoCo-Gates und Hook (`.planning/phases/17-tooling/`).
