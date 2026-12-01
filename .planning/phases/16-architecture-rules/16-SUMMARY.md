# Phase 16 Zusammenfassung: Architektur-Regeln

**Status:** umgesetzt 2026-12-01 (Pläne 16-01 bis 16-05), **nicht released**. Vorgesehen: 0.3.0 für 16-01 bis 16-04 (Patch-Releases 0.2.1 und 0.2.2 entfallen, der PO wollte kein Release zwischendurch). Version, CHANGELOG, Tag und Push stehen aus.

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
1. **Release 0.3.0:** Version, CHANGELOG, `chore: release`, Tag. Vorher `checkstyle` und `beam` vergleichen (Baseline: Jar von `0399bd8` bzw. das 0.2.0-Jar plus Legende), Laufzeit und Heap messen (für 16-02 bis 16-05 nicht gemessen), den Equivalence-Test laufen lassen und den Join mit jarlens 0.16.x prüfen (`research/phase11/join_check.py`, letzte Prüfung gegen 0.14.0).
2. **Stichproben der Descriptions** (`16-03-SUMMARY.md`): sie sind von mir aus PRD, KDoc und Code geschrieben.
3. **Lücke:** Eine Zeilen-Property ohne Spalte fällt nicht auf (`16-05-SUMMARY.md`, Abweichung 3).
4. **Blame:** Der gemeinsame Rückwärtslauf nach `git-files-blame` bleibt auf der Rückstellliste (D32); ob er als offener Punkt in `STATE.md` oder als Phase kommt, ist offen.
5. `PLAN-ARCH.md` ist auf Entscheidung des PO gelöscht (2026-12-01); `research/JARLENS-REVIEW.md` bleibt als Historie, weil die Phase-16-Dokumente es zitieren.
6. Eine theoretische Abweichung in 16-02: `commitClasses` des Work-Kontexts listet eine Klasse je Commit einmal (vorher doppelt, wenn ein Commit dieselbe Datei zweimal berührte); kein Lauf zeigt einen Unterschied.

## Phase 17
Werkzeuge: detekt, JaCoCo-Gates und Hook (`.planning/phases/17-tooling/`).
