# Stand

**Stand:** 2026-12-01. Version 0.2.0 (Tag und Push nach Zuruf des PO prüfen: `git log origin/main..HEAD`). Der alte Session-Stand des PoC liegt in `STATE-ARCHIVE.md`.

## Aktuell
- Phase 16 (Architektur-Regeln): **Pläne 16-01 bis 16-04 sind umgesetzt** (`16-01-SUMMARY.md` bis `16-04-SUMMARY.md`; Ausgabe gleich dem 0.2.0-Jar außer der neuen Legende, kein Release), 16-05 ist geplant. Kontext und fünf Pläne: `.planning/phases/16-architecture-rules/`. Phase 17 (Werkzeuge) folgt danach.
- gitlens 0.2.0 ist fertig nach `PLAN-PRD.md` (Phasen 8 bis 15, D1 bis D36). `gitlens -i <repo> -o <out>` schreibt `gitlens_summary.json`, Klassen-, Package- und Change-Coupling-Tabellen und Insights als CSV, JSON, Excel und HTML. Join mit jarlens 0.14.0 auf Checkstyle: 100 % der Klassen mit Quelle. jarlens ist aktuell 0.16.1 (`C:\workspace\jarlens`); der Join mit 0.16.x ist nicht neu geprüft.
- Planungsform wie jarlens: `.planning/` mit `codebase/` (lebende Regeln, Architektur, Struktur, Tests), `phases/<n>-<name>/` (CONTEXT, PLAN, SUMMARY), ROADMAP, STATE. Die Regeldatei `codebase/CONVENTIONS.md` wandert mit jeder Regeländerung.

## Nächster Schritt
Plan 16-05 (Erzwingen). Der PO liest Stichproben der Descriptions (`16-03-SUMMARY.md`, „Offen für den PO“). Der Vergleich je Commit läuft nur noch auf `gitlens` mit `--blame` (PO 2026-12-01), `checkstyle` und `beam` erst vor einem Release; Baseline-Jar `C:\workspace\gitlens-baseline\gitlens-0.2.0.jar`.

## Offen für den PO
- Die Phase-16-Pläne sind fertig; die offenen Fragen (Liste in `.planning/phases/16-architecture-rules/16-CONTEXT.md`) werden bei der Umsetzung geprüft und bei Planänderung gemeldet.
- Ob `PLAN-ARCH.md` im Root (Entwurf, abgelöst durch Phase 16) gelöscht oder als Historie behalten wird.
- Alle neuen Dateien unter `.planning/`, `CLAUDE.md` und die Änderungen an `README.md`, `research/JARLENS-REVIEW.md` und `PLAN-ARCH.md` sind nicht committet.

## Entscheidungen
- [16] PO 2026-12-01: `check` bleibt bei ganzen Prozent (`MetricText.percent`), keine Ausgabeänderung; Vergleich je Commit nur auf `gitlens` mit `--blame`; Blame wird als vier Steps an den Schichtgrenzen geführt (nicht ein Step, nicht in `cli`); kein Release 0.2.1 jetzt.
- [16] PO 2026-12-01: typisierte Pipeline wie jarlens (D37); eine Registry (D38) und Legende immer (D40) als Vorgabe übernommen; jede Metrik hat eine Description; README-Spaltenliste von Hand, geprüft per Test (D39); detekt, JaCoCo und Hook als Phase 17 (D41); keine Mutationstests (D42); jarlens-Layout unter `.planning/`, `PLAN-PRD.md`, `PLAN.md` und PRD bleiben im Root.
- Entscheidungen D1 bis D36: `PLAN-PRD.md` §9.

## Lehren aus dem jarlens-Review (`research/JARLENS-REVIEW.md`)
- Regeln als Prosa werden an den Stellen gebrochen, die kein Werkzeug sieht; darum Tests statt Prosa.
- Der Nachweis „Ausgabe unverändert“ ist ein Skript, das zwei Jars vergleicht (jarlens `compare_outputs.py`), nicht ein Golden-Test allein.
- Eine lebende Regeldatei statt mehrerer veralteter; der Hook muss Tests laufen lassen, nicht nur den Linter.
