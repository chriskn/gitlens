# Stand

**Stand:** 2026-12-02. Version 0.3.0 (Tag `v0.3.0` lokal; Push nach Zuruf des PO prüfen: `git log origin/main..HEAD`). Der alte Session-Stand des PoC liegt in `STATE-ARCHIVE.md`.

## Aktuell
- Phase 16 (Architektur-Regeln) ist **umgesetzt** (Pläne 16-01 bis 16-05, `16-SUMMARY.md`), **released als 0.3.0**: typisierte Pipeline, `Facts` (R1), Registry `Metric` mit Descriptions und Legende (R2), eine Formatregel, ArchUnit und Quellscans. Die Ausgabe ist gleich der von 0.2.0, nur die Legende ist neu. 
- gitlens 0.2.0 ist fertig nach `PLAN-PRD.md` (Phasen 8 bis 15, D1 bis D36). `gitlens -i <repo> -o <out>` schreibt `gitlens_summary.json`, Klassen-, Package- und Change-Coupling-Tabellen und Insights als CSV, JSON, Excel und HTML. Join mit jarlens 0.14.0 auf Checkstyle: 100 % der Klassen mit Quelle. jarlens ist aktuell 0.16.1 (`C:\workspace\jarlens`); der Join mit 0.16.x ist nicht neu geprüft.
- Planungsform wie jarlens: `.planning/` mit `codebase/` (lebende Regeln, Architektur, Struktur, Tests), `phases/<n>-<name>/` (CONTEXT, PLAN, SUMMARY), ROADMAP, STATE. Die Regeldatei `codebase/CONVENTIONS.md` wandert mit jeder Regeländerung.

## Nächster Schritt
Phase 16 ist abgeschlossen. Wartet auf den PO: Push von `main` und `v0.3.0`, Release 0.3.1 für die korrigierten Legendentexte, die drei Vertragsfragen (`*_window`-Spalten, Name `history_risk_score`, Committer- oder Autor-Zeit). Dann die nächste Iteration: ein prototypischer Vergleich als Evaluation, ob ein gemeinsamer Rückwärtslauf für Blame (nach `git-files-blame`, D32) gegenüber `git blame` je Datei sinnvoll ist (Laufzeit auf Checkstyle und Beam, Abweichung der Zuordnung, Aufwand). Danach Phase 17 (detekt, JaCoCo, Hook). Baseline-Jars: `C:\workspace\gitlens-baseline\` (`gitlens-0.2.0.jar`, `gitlens-0399bd8.jar`, `rc-0.3.0.jar`, `cand-legend.jar`).

## Offen für den PO
Gesammelt in `.planning/phases/16-architecture-rules/16-SUMMARY.md` („Offen für den PO (Stand 2026-12-02)“): Push, Release 0.3.1, die drei Vertragsfragen, der Blame-Prototyp, die Lücke „Zeilen-Property ohne Spalte“ und die Review-Datei im Root.

## Entscheidungen
- [16] PO 2026-12-01: `check` bleibt bei ganzen Prozent (`MetricText.percent`), keine Ausgabeänderung; Vergleich je Commit nur auf `gitlens` mit `--blame`; Blame wird als vier Steps an den Schichtgrenzen geführt (nicht ein Step, nicht in `cli`); kein Release 0.2.1 jetzt.
- [16] PO 2026-12-01: typisierte Pipeline wie jarlens (D37); eine Registry (D38) und Legende immer (D40) als Vorgabe übernommen; jede Metrik hat eine Description; README-Spaltenliste von Hand, geprüft per Test (D39); detekt, JaCoCo und Hook als Phase 17 (D41); keine Mutationstests (D42); jarlens-Layout unter `.planning/`, `PLAN-PRD.md`, `PLAN.md` und PRD bleiben im Root.
- [16] PO 2026-12-01: `PLAN-ARCH.md` gelöscht; Release 0.3.0 gebaut und lokal getaggt, Push nur auf Zuruf. PO 2026-12-02: Legendentexte nach dem Review korrigieren, soweit sie den Output-Vertrag nicht berühren; Literatur der Legende ins Verzeichnis; Phase 16 abgeschlossen.
- Entscheidungen D1 bis D36: `PLAN-PRD.md` §9.

## Lehren aus dem jarlens-Review (`research/JARLENS-REVIEW.md`)
- Regeln als Prosa werden an den Stellen gebrochen, die kein Werkzeug sieht; darum Tests statt Prosa.
- Der Nachweis „Ausgabe unverändert“ ist ein Skript, das zwei Jars vergleicht (jarlens `compare_outputs.py`), nicht ein Golden-Test allein.
- Eine lebende Regeldatei statt mehrerer veralteter; der Hook muss Tests laufen lassen, nicht nur den Linter.
- Ein Test, der nur grün gesehen wurde, ist nicht geprüft: die Rot-Probe fand in Phase 16 zwei Fehler in den Tests selbst.
- Texte der Legende folgen den gelesenen Quellen (`research/LITERATURE.md` 1.8), nicht dem Gedächtnis.
