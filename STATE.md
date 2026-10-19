# gitlens — Session-Stand

Stand: 2026-10-19
Zweck: Einstiegsdokument für Fortsetzung in einer späteren Sitzung.
Verweist auf alles andere, enthält selbst nur Zusammenfassung + Nächste Schritte.

---

## Wo wir stehen

**Phase:** Planung abgeschlossen (inkl. Umsetzbarkeits-Review und Phasen-Restrukturierung 2026-10-19), Implementierung noch nicht gestartet.
**Nächster Schritt:** `TaskCreate`-Liste anlegen aus `PLAN.md` §8 (1 Parent-Task je Phase: 0, 1, 2, 3a, 3b, 3c, 4, 5, 6 — Subtasks je Analyzer/Exporter — ca. 35 Tasks), dann Phase 0.

## Dateien im Projekt

| Datei | Inhalt |
|---|---|
| `requirements.txt` | Original-Anforderungen des Users (DE). Nicht geändert. |
| `research/LITERATURE.md` | Literatur- und Tool-Recherche (Papers, OSS-Tools, Vokabular). ~400 Zeilen. |
| `PLAN.md` | Konsolidierter Umsetzungsplan. Verbindliche Referenz für Implementierung. |
| `STATE.md` | *diese Datei.* |

## Verbindliche Entscheidungen

- **Stack:** Kotlin 2.x + JGit + shadowJar + Clikt. JDK/JRE 21 wird vorausgesetzt.
  (Alternative GraalVM native-image bewusst verworfen — jarlens-Konsistenz > minimale Portabilität.)
- **Scope:** Ein lokales Repo, ausgechecker Branch. Multi-Repo + Branch-Vergleich sind Nach-PoC.
- **Terminologie festgelegt:** Truck Factor (nicht Bus), Change Coupling (nicht Co-Change / Logical Coupling), MTBC = Mean Time Between Changes, Code-Maat-Vokabular für CSV-Spalten.
- **Methodische Standards:**
  - Ownership = Blame-Lines UND DoA (Avelino-Formel), beide reporten.
  - Truck Factor DoA-basiert als Default.
  - Minor-Contributor-Count als Headline-Metrik (Bird 2011).
  - Churn absolut UND relativ (Nagappan 2005).
  - Change Coupling mit Default-Filtern (Merges aus, Big-Bang-Commits aus) + Export-Cap (top-5000).
  - Rename-Tracking + `.mailmap` sind Pflicht, nicht optional.
  - Code-Health als normalisierter Z-Score (nicht fixe Abzüge); Kalibrierung in Phase 6.
- **CLI-Rollen:** `scan` = Headline-Zahlen, `analyze` = volle Pipeline, `diff` / `check` / `offboard` konsumieren vorhandenes `app-data.json` (kein Reader-Rerun).
- **Report-Sprache:** Englisch (jarlens-Konsistenz).
- **Anonymisierung:** `plain | pseudonymize | role-only`. Doku unterscheidet klar Pseudonymisierung ≠ DSGVO-Anonymisierung.
- **Reports:** HTML (interaktiv, self-contained) + JSON (`app-data.json`, additives Schema mit `schemaVersion`) + CSVs im Code-Maat-Spalten-Vokabular.
- **Umsetzungsprinzip:** Walking Skeleton — Phase 3a liefert bereits End-to-End-Report mit 2 Analyzern. Keine Big-Bang-Analyzer-Welle vor dem ersten lauffähigen Report.

## Feature-Umfang

Siehe `PLAN.md` §7. Kurzform:

- **MUST (Phase 3a/b/c):**
  - 3a: BasicMetrics, Ownership (+ Thin-Slice Exporter).
  - 3b: TruckFactor, CommitMessages, ChangeCoupling, FeatureFootprint.
  - 3c: CodeHealth, Offboarding (als eigenes Subcommand `gitlens offboard`).
- **SOLL (Phase 5):** Hotspots, RepeatOffender, CoAuthorshipGraph, SocialGravity, CommitRhythm, ChurnMatrix, RiskPerCommit, BugFixStorm, Delta-Analyse, ThresholdCheck.
- **v2 (dokumentiert, nicht geplant):** X-Ray, LLM-Report, Multi-Repo-Rankings, Natural Component Boundaries, PR-Integration.

## Offene Fragen (keine blockierend)

- **Hotspot-Komplexitätsquelle:** Default = `Churn × log(1+LoC)`. Pluggable JSON-Input (`--complexity-input`) als Erweiterungspfad vorgesehen. Formaler Vertrag zu dem JSON (Schlüssel = relativer Pfad, Wert = Zahl) in Phase 5 festzulegen.
- **HTML-Report-Framework:** aktuell Kotlinx HTML + inlined Vanilla-JS. Falls Jarlens-Report-Komponenten wiederverwendet werden sollen (Cytoscape, Canvas-Matrix), beim Start von Phase 4 checken.
- **Code-Health-Gewichte:** Default-Gewichte sind Ersteinschätzung (`rel-churn=0.3`, `minor-count=0.3`, `inv-TF=0.2`, `fragmentation=0.1`, `orphan=0.1`). Kalibrierung an realen Repos (`jarlens`, OSS-Repo) in Phase 6.
- **Pro-Commit-Caching:** PoC nutzt HEAD-SHA-Invalidierung (Cache weg bei Branch-Switch). Merkle-ähnlicher Pro-Commit-Cache ist dokumentierter Erweiterungspfad.

## Was ich bisher gelernt habe (für die Fortsetzung relevant)

### Methodische Erkenntnisse aus der Recherche

1. **Pure Blame-Linien-Zählung für Truck Factor ist akademisch widerlegt.** Avelino 2016 definierte die DoA-Formel (`3.293 + 1.098·FA + 0.164·DL − 0.321·log(1+AC)`); 65% der untersuchten Projekte haben TF ≤ 2. Jabrayilzade 2022 zeigt zusätzlich: rein git-basierter TF unterschätzt Reviewer/Architekten/Doku-Owner.
2. **Birds Headline-Finding (FSE 2011): Zahl der Minor Contributors (<5%) korreliert stärker mit Bugs als fast jede andere Metrik.** Muss prominente eigene Metrik sein, nicht Nebenprodukt.
3. **Nagappan 2005: absolute Churn-Zahlen sind schwache Prädiktoren, relative Churn (/Size, /Age) ~89% Accuracy.** Unser Report muss relative Werte zeigen.
4. **Change-Coupling ohne Filter ist Müll.** Mass-Renames, Format-Commits, Merges dominieren das Signal. Default-Filter sind Pflicht.
5. **CodeScene definiert "Hotspot = Komplexität × Change-Frequenz" mit Zeitfenster.** Ohne Zeitfenster wird's sinnlos. Default 180 Tage.

### Tool-Landscape

- **Code Maat** (Tornhill, Clojure, GPL-3.0): die inhaltlich nächste OSS-Lösung, deckt ~70% unserer MUST-Analysen ab. Lücken: kein Conventional Commits, keine Issue-Keys, keine Anonymisierung, VCS-Log-Input (nicht Repo), kaum Aktivität. Legitim zu schlagen — aber Analyse-Namen übernehmen.
- **CodeScene** (kommerziell, Gold-Standard): Vokabel-Vorbild (Code Health, Hotspot Goals OK/Supervise/Refactor, Knowledge Map, Social Gravity, X-Ray). Features wie Offboarding-Simulation und Delta-Analyse haben wir in den Plan aufgenommen.
- **Hercules** (src-d, Go): Churn-Matrix-Idee übernommen. Projekt selbst Maintenance-Risiko.
- **PyDriller/Git-Truck/git-of-theseus/onefetch**: Teilaspekte, kein Direktkonflikt.
- **Niemand** kombiniert Kotlin/JVM + direktes Repo-Input + Conventional Commits + Issue-Keys + Anonymisierung + permissive Lizenz. Das ist unsere Nische.

### Prozess-Lernen

- User möchte Methoden-Validierung VOR Code. Research-Pass hat den Plan substantiell verändert (DoA statt naive Blame, Minor-Contributors als Headline, Co-Change-Filter als Pflicht, Code Health + Offboarding von CodeScene übernommen).
- "Erst Plan konsolidieren, dann Tasks anlegen" — Plan-Dokument wurde separat geschrieben bevor Task-Infrastruktur bemüht wurde.
- **Umsetzbarkeits-Review 2026-10-19** hat den Plan nach der Konsolidierung ein zweites Mal überarbeitet: Phase 3 war monolithisch, jetzt in 3a/3b/3c gesplittet mit Walking-Skeleton-Exporter in 3a; Config/Testdaten-Builder nach Phase 0 vorgezogen; UTF-8/Binary-Handling in Phase 1 statt Phase 6; Code-Health als Z-Score formalisiert; Change-Coupling-Export-Cap ergänzt; Offboarding als eigenes Subcommand statt `analyze`-Flag.

## So geht's weiter

1. In nächster Session: `PLAN.md` einmal überfliegen (ist self-contained, Delta-Review ist eingearbeitet).
2. `TaskCreate`-Liste anlegen entsprechend §8 des Plans (Phasen 0, 1, 2, 3a, 3b, 3c, 4, 5, 6).
3. Phase 0 starten: Gradle-Setup, Dependencies, Modul-Layout, CLI-Stubs **inkl. ConfigLoader und RepositorySnapshotBuilder-Test-DSL**.

Falls sich an den verbindlichen Entscheidungen (§Verbindliche Entscheidungen oben) etwas ändert: hier oben updaten, in `PLAN.md` die betroffene Stelle anpassen.
