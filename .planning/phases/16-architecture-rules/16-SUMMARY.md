# Phase 16 Zusammenfassung: Architektur-Regeln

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

## Offen für den PO (gesammelt)
1. **Push** von `main` und Tag `v0.3.0`: nur auf deinen Zuruf.
2. **Stichproben der Descriptions** (`16-03-SUMMARY.md`): sie sind von mir aus PRD, KDoc und Code geschrieben.
3. **Lücke:** Eine Zeilen-Property ohne Spalte fällt nicht auf (`16-05-SUMMARY.md`, Abweichung 3).
4. **Blame:** Der gemeinsame Rückwärtslauf nach `git-files-blame` bleibt auf der Rückstellliste (D32); ob er als offener Punkt in `STATE.md` oder als Phase kommt, ist offen.
5. `PLAN-ARCH.md` ist auf Entscheidung des PO gelöscht (2026-12-01); `research/JARLENS-REVIEW.md` bleibt als Historie, weil die Phase-16-Dokumente es zitieren.
6. Eine theoretische Abweichung in 16-02: `commitClasses` des Work-Kontexts listet eine Klasse je Commit einmal (vorher doppelt, wenn ein Commit dieselbe Datei zweimal berührte); kein Lauf zeigt einen Unterschied.

## Prüfungen vor dem Release 0.3.0 (2026-12-01)
- **Ausgabe:** Vergleich zweier Jars (Stand mit Legende `0399bd8` gegen den Kandidaten) auf `gitlens`, `checkstyle` und `beam`, je Standardlauf, `--blame` und vier Insight-Teilmengen, alle Formate: jede Datei Byte für Byte gleich. Einziger Unterschied ist `xl/sharedStrings.xml` jedes Workbooks, und dort nur Versionsnummer (0.2.0 gegen 0.3.0) und Zeitstempel (an allen 18 Workbooks geprüft); das Vergleichsskript maskiert beides in dieser Datei nicht. Zusätzlich zeigt `--version` die neue Version.
- **Laufzeit** (checkstyle, `--no-cache`, abwechselnd): ohne Blame 11,6 bis 12,5 s bei beiden Jars (5 Paare); mit Blame 132 bis 134 s gegen 138 bis 141 s für 0.2.0 (2 Paare). **Heap** vor GC: 189 und 237 MB gegen 196 und 224 MB. Kein Rückgang. Ein erster Messlauf ohne Blame war durch einen gleichzeitigen Lauf gestört und wurde wiederholt.
- **Equivalence-Test** (`-Dgitlens.equivalence=true`): grün.
- **Join mit jarlens 0.16.1** (`--merge-nested`) auf `checkstyle-14.4.0-all.jar` und gitlens auf `7092d5fe55`: 99,2 % ohne generierte Klassen (498 von 510; acht generierte ANTLR-Klassen und vier Klassen, die erst in 14.4.0 entstanden), genau wie mit 0.14.0. Nicht neu geprüft: das Kotlin-Projekt (gitlens selbst).

## Phase 17
Werkzeuge: detekt, JaCoCo-Gates und Hook (`.planning/phases/17-tooling/`).
