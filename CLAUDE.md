# CLAUDE.md

Diese Datei gibt Claude Code Hinweise für die Arbeit in diesem Repository.

## gitlens

Kotlin/Gradle-Werkzeug, das die Git-History analysiert und Tabellen zu Klassen und Packages schreibt (Ergänzung zu jarlens, `../jarlens`). Der Vertrag nach außen ist `Anforderungsdokument Gitlens.md` (PRD), die Entscheidungen D1 bis D36 stehen in `PLAN-PRD.md` §9.

Vor einer Änderung lesen: `.planning/STATE.md` (Stand und nächster Schritt), `.planning/codebase/CONVENTIONS.md` (die Regeln und was sie hält), `ARCHITECTURE.md`, `STRUCTURE.md` (wohin etwas gehört) und `TESTING.md` (Testebenen, Prüfungen je Commit und je Plan). Die laufende Phase steht in `.planning/ROADMAP.md`.

## Planung

Planungsdokumente liegen in `.planning/` (Form wie jarlens): `phases/<n>-<name>/` mit `<n>-CONTEXT.md` (Warum, vom PO entschieden, Regeln, Vorbereitung), `<n>-0m-PLAN.md` (Ziel, Entwurf, Schritte, Prüfungen, Risiken) und `<n>-0m-SUMMARY.md` (Commits, Ergebnis, Abweichungen, offen für den PO). Erst der konsolidierte Plan als Datei, dann die Umsetzung. Eine Entscheidung des PO steht datiert im Kontext der Phase und im `STATE.md`.

## Regeln, die immer gelten

- Die Regeldatei `.planning/codebase/CONVENTIONS.md` ändert sich im selben Commit wie jede Regel, Absicherung oder jedes Limit.
- Ein Refactoring-Commit ändert keine Ausgabe, Refactoring und Feature stehen nie im selben Commit. Den Beweis liefert der Vergleich zweier Jars (`TESTING.md`), nicht Augenschein.
- Ein Commit je Aufgabe. Dateien einzeln stagen, nie `git add .` oder `-A`. Form `type(phase-plan): subject`, Englisch. Push, Tag und Release nur, wenn der PO es sagt.
- Vor jedem Commit `gradlew clean test`.
- Der Output-Vertrag (Dateinamen, Spaltennamen und -reihenfolge, Schema-Version) ändert sich nur durch ausdrückliche Entscheidung.
- Keine Mutationstests.
- Ein Fehler, der unterwegs auffällt, geht an den PO und kommt nicht in den Refactoring-Commit.
