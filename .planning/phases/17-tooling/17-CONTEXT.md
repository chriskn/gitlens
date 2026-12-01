# Phase 17: Werkzeuge (detekt, JaCoCo, Hook)

**Status:** geplant, beginnt erst nach Phase 16. **Kontext:** Entscheidung D41 (`../16-architecture-rules/16-CONTEXT.md`). Der Plan `17-01-PLAN.md` wird geschrieben, wenn die Phase beginnt.

## Warum eine eigene Phase
jarlens hält seine Regeln mit detekt (`maxIssues: 0`), JaCoCo-Gates (global und je Package, nur anheben) und einem Pre-Commit-Hook. Der Hook führt dort nur detekt aus, Tests laufen von Hand, und es gibt kein CI; das ist die Lücke, die gitlens nicht übernimmt. gitlens hat bisher keins davon. Ein Linter auf rund 9.700 Zeilen ohne Linter gibt viele Funde; das gehört nicht in Refactoring-Commits der Phase 16 (Refactoring ändert keine Ausgabe, und ein Formatierungsrauschen würde den Vergleich der Diffs wertlos machen).

## Umfang (Entwurf)
- detekt mit einer `detekt.yml` nach jarlens (Zeile 120, Methode 60, Klasse 600, 11 Funktionen, Komplexität 15, Verschachtelung 4); die Werte werden am Bestand gemessen, bevor sie festgelegt werden. Funde einmal bereinigen oder mit `@Suppress` und Grund markieren.
- JaCoCo: Bundle-Gates und Baseline je Package als Ratchet (`.jacoco-baseline.properties`), nur anheben.
- Pre-Commit-Hook führt detekt **und** `gradlew test` aus (die volle Suite läuft derzeit kurz genug; wird gemessen).
- Keine Mutationstests (D42).
- Danach: Zeile in `CONVENTIONS.md` für die Regeln 16 bis 18 auf T setzen.
