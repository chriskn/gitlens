# Plan 16-01 Zusammenfassung: Vergleichswerkzeug und typisierte Pipeline

**Status:** umgesetzt 2026-12-01, **nicht released**: Version, CHANGELOG, Tag und Push stehen aus, bis der PO es sagt (`CLAUDE.md`). Vorgesehene Version 0.2.1.

## Commits
| Commit | Inhalt |
|---|---|
| `7c11905` | `compare_outputs.py` (Schritt 0), Baseline-Jar 0.2.0 unter `C:\workspace\gitlens-baseline\` |
| `d9ea2d3`, `89e5a8f` | Vergleich: Jar-Pfade maskiert, echter leerer Zeitraum, Insight-Teilmengen als Varianten |
| `163c144` | `pipeline`-Paket mit `PipelineTest`, Schicht `Pipeline` im `ArchitectureTest` (Schritt 1) |
| `2ab8abb` | Fenster, Historie (Cache, Mailmap, Anonymisieren in einem Step), Filter, Index (Schritt 2) |
| `c7bdfc8` | Dateihistorie, Klassen- und Package-Zeilen, Coupling (Schritt 3) |
| `3692561` | Blame-Kette als vier Steps (Schritt 4) |
| `37c7b5b` | Insights als Steps (Schritt 4) |
| `d8baccd` | Summary als Step; `AnalysisRunner.run` nur noch Aufbau und Aufruf (Schritt 5) |

## Ergebnis
- `AnalysisRunner.kt`: 133 statt rund 250 Zeilen; `run` baut die Stufen und liest die Ergebnisse.
- **Null Unterschiede** zum 0.2.0-Jar (`compare_outputs.py`) auf `gitlens`, `checkstyle` und `beam`: Standardlauf, `--blame`, Insights `history_risk_score`, `churn_size,commit_risk`, `author_graphs,features` und `none`, je alle vier Formate; dazu `--help`, `--version`, keine Argumente, fehlendes Repo, leerer Zeitraum (Exit 1). Die Selbsttests des Werkzeugs sind grün.
- Cache-Schlüssel unverändert: Das neue Jar traf Snapshot- und Blame-Cache, die das 0.2.0-Jar geschrieben hatte (keine neue Datei) und schrieb dieselben Tabellen. Das war eine einmalige Handprüfung auf `checkstyle`, kein Test (siehe offen).
- `gradlew clean test` grün vor jedem Commit; `-Dgitlens.equivalence=true` grün.

## Messung (checkstyle, `--no-cache --blame`, abwechselnd, je 3 Läufe)
| | 0.2.0 | Kandidat |
|---|---|---|
| Laufzeit | 122,7 / 123,2 / 124,0 s | 128,5 / 128,7 / 129,5 s (rund +4 %, in jedem Paar) |
| Heap vor GC, Spitze (`-Xlog:gc`) | 207 / 209 / 213 MB | 216 / 229 / 240 MB |

Das ist kein Einbruch, liegt aber in jedem Paar über 0.2.0. Ursache nicht untersucht; die Heap-Messung ist grob (größter Wert vor einer GC-Pause).

## Abweichungen vom Plan
1. **Schichten:** Steps liegen wie geplant in `reader`, `filter`, `index`, `analyzer`. Dafür wurden Schichten erweitert: `Pipeline` nutzt `Config` und `Model`; `Reader`, `Filter`, `Index`, `Analyzer` nutzen `Pipeline`; `Index` nutzt zusätzlich `Reader` und `Filter`. `ReadWindow`, `CachedHistory`, `FilterResult`, `CachedBlameScan` sind nach `model` gezogen (vier Testdateien änderten nur ihre Imports). Stand in `CONVENTIONS.md`, Regeln 1, 5 und 6.
2. **Blame nicht als ein Step**, sondern als vier (`TextFiles` in index, `BlameKeys` und `BlameByAuthor` im Analyzer, `Blame` im Reader). Das widerspricht dem Satz im Plan „nicht aufgeteilt“; Grund: Sonst hätte `cli` die Ausnahme von Regel 5 oder `Analyzer` einen Zugriff auf `Reader` gebraucht. Vom PO am 2026-12-01 gewählt.
3. **Insight-Steps sind lambda-basiert** (`InsightSteps`, eine kleine private Klasse), nicht eine Klasse je Insight; ein deaktivierter Insight hat keinen Step.
4. **Warnungen** laufen über einen `Warnings`-Sammler als Pipeline-Eingang, nicht als Ergebnis je Step, damit ihre Reihenfolge gleich bleibt.
5. **Die Vergleichsläufe nutzen `--no-cache`**, damit der Cache-Zustand nichts verdeckt.

## Offen für den PO
- **Release 0.2.1:** Version in `build.gradle.kts`, CHANGELOG, `chore: release`-Commit und lokaler Tag. Soll ich das jetzt tun?
- Die Laufzeit liegt rund 4 % und die Heap-Spitze etwas über 0.2.0. Akzeptabel oder untersuchen?
- Der Test „Cache-Treffer und Cache-Fehlschlag geben dieselbe Ausgabe“ (Plan, Risiken) fehlt noch als Test; bisher nur von Hand geprüft. Als eigener `test`-Commit nachziehen?
- Die Regel „kein Step kennt einen anderen Step“ als ArchUnit-Test kommt laut Plan in 16-05.
