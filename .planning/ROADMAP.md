# Roadmap: gitlens

## Meilensteine

- PoC, Phasen 0 bis 7b (2026-10 bis 2026-11-26), Historie in `PLAN.md` und `STATE-ARCHIVE.md`
- gitlens 0.2.0 Produkt nach PRD, Phasen 8 bis 15 (abgeschlossen 2026-11-27; Plan `PLAN-PRD.md`, Entscheidungen D1 bis D36)
- gitlens 0.3.0 Architektur-Regeln, Phase 16 (abgeschlossen 2026-12-02; Pläne 16-01 bis 16-05 umgesetzt, 0.3.0 released 2026-12-01, danach Legendentexte nach dem Review korrigiert, released als 0.3.1 am 2026-12-02)
- Phase 17 Werkzeuge: detekt, JaCoCo, Hook (geplant, nach Phase 16)

## Phasen

### Phasen 8 bis 15 (abgeschlossen)
Vertrag und Skelett, Reader und Filter, Klassen- und Package-Tabelle, Change Coupling, Formate und Insights, Abnahme. Pläne und Abnahmekriterien stehen in `PLAN-PRD.md` §5; sie werden nicht in Phasenordner umgezogen (Entscheidung 2026-12-01).

### Phase 16: Architektur-Regeln (abgeschlossen 2026-12-02)
**Ziel:** R1 (jede Metrik einmal berechnen) und R2 (Descriptions am Model, ein Format) gelten und sind durch Tests gesichert. **Kontext:** `.planning/phases/16-architecture-rules/16-CONTEXT.md`. Abschluss und Folgepunkte: `16-SUMMARY.md`. Entscheidungen D37 (typisierte Pipeline), D38 (eine Registry), D39 (README per Test), D40 (Legende immer), D41 (Werkzeuge als Phase 17), D42 (keine Mutationstests) gelten; offene Fragen werden bei der Umsetzung geprüft (Liste in `16-CONTEXT.md`).

Pläne:
- [x] 16-01: Vergleichswerkzeug und typisierte Pipeline (umgesetzt 2026-12-01, in 0.3.0)
- [x] 16-02: `FileFacts` als Step (umgesetzt 2026-12-01, in 0.3.0)
- [x] 16-03: Registry und Descriptions, Legende (umgesetzt 2026-12-01, in 0.3.0)
- [x] 16-04: Einheitliche Formatierung, `check`/`diff` (umgesetzt 2026-12-01, in 0.3.0)
- [x] 16-05: Erzwingen: ArchUnit, Konsistenztests, Doku-Pflege (umgesetzt 2026-12-01)

### Phase 17: Werkzeuge
**Ziel:** detekt (`maxIssues: 0`), JaCoCo-Gates mit Baseline je Package, Hook mit Tests. **Kontext:** `.planning/phases/17-tooling/17-CONTEXT.md`. Plan wird geschrieben, wenn die Phase beginnt.

## Später / offen
- Offene Punkte nach dem Release 0.2.0 stehen am Ende von Phase 15 in `PLAN-PRD.md`.
- HTML-Redesign: Falls der HTML-Writer wächst, JS und CSS in Resource-Dateien legen (jarlens V3), erst wenn es soweit ist.
