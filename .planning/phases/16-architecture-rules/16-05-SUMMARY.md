# Plan 16-05 Zusammenfassung: Erzwingen und Doku-Pflege

**Status:** umgesetzt 2026-12-01. Tests und Dokumente, kein Release.

## Commits
| Commit | Inhalt |
|---|---|
| `277cce9` | ArchUnit: Steps nur in `reader`, `filter`, `index`, `analyzer` und ohne Step-Abhängigkeit; keine Zyklen (Schichten und alle Tiefen); Library-Grenzen (JGit, kaml, POI, kotlinx.html, Clikt) |
| `d4e49a1` | `FormatEquivalenceTest` um eine Insight-Tabelle erweitert |
| `fd090ef` | Quellscan: kein Rechnen im Export |
| (dieser) | `CONVENTIONS.md`, `ARCHITECTURE.md`, `STRUCTURE.md`, `TESTING.md`, README, `PLAN-ARCH.md` und `JARLENS-REVIEW.md` als Historie, diese Zusammenfassung, Zusammenfassung der Phase, ROADMAP, STATE |

## Ergebnis
- Neun ArchUnit-Regeln in diesem Plan; zusammen mit denen aus 16-02 bis 16-04 gelten außerdem drei Quellscans (`distinctBy` nur in `FactsBuilder`, Zahlformat nur in `MetricText`, kein Rechnen im Export) und die Regel „nur `FactsBuilder` nutzt Touches“. **Jede wurde mit einer Probe rot gesehen**, die sie absichtlich verletzte (nicht committet). Die Probe für den Export-Scan fand einen Fehler im Test selbst: Ein Backspace-Zeichen statt `\b` in der Regex ließ den Test nichts finden. Er ist behoben, grün ohne und rot mit Probe.
- Alle Library-Grenzen und die Zyklenfreiheit galten schon vor den Regeln; es musste nichts verschoben werden (offene Frage aus `16-CONTEXT.md`: ja, sie galten).
- Der Scan nach Rechnen im Export läuft ohne Fehlalarme (offene Frage: ja, er bleibt); freigegeben sind nur die zwei `maxOf` des Excel-Layouts.
- `CONVENTIONS.md` führt für jede Regel den Stand von „gehalten von“; die Regeln 3, 4, 5, 7, 8, 9, 10 und 13 sind jetzt durch Tests gehalten. Teilweise gehalten sind 11 und 12 (Golden-Dateien, Zwei-Läufe-Test) und 7 (R1 gilt für die Dateihistorie, nicht für jede Berechnung); nur Prosa bleibt: 14, 15, 19, 20; Phase 17 bringt 16, 17 und 18.
- Die Aussage zum Logging stimmt: keine Klasse importiert slf4j oder ruft einen Logger auf.

## Abweichungen vom Plan
1. Schritte 1 und 2 (Schichten, Library-Grenzen) in einem Commit.
2. **Der Konsistenztest** erweitert den vorhandenen `FormatEquivalenceTest` um eine Insight-Tabelle, statt einen neuen `CrossFormatConsistencyTest` zu bauen; jede Registry-Spalte in einer Tabelle prüft `MetricRegistryTest` (16-03).
3. **Das Lücken-Problem der Zeilen-Property ohne Spalte** (Frage „Namensvergleich der Java-Felder gegen `Metric.id`“) habe ich **nicht** umgesetzt: Eine Zeilen-Property ohne Spalte fällt weiter nicht auf. Der Aufwand (Reflexion über alle Zeilenklassen und camelCase-Abbildung) stand in keinem Verhältnis zum Schutz; eine neue Spalte braucht ohnehin einen Registry-Eintrag, und heute wird jede Property jeder Zeilenklasse in `Tables.kt` gelesen (einmalig per Skript geprüft, grob: irgendwo in der Datei, nicht je Tabelle). Das ist offene Absicherung, kein Beschluss des PO.
4. Die ArchitectureTest-Regeln sind einzelne Tests, nicht Daten wie in jarlens.

## Offen für den PO
- Die Lücke aus Abweichung 3 (eine Property ohne Spalte): hinnehmen oder per Reflexionstest schließen?
- `PLAN-ARCH.md` ist auf Entscheidung des PO gelöscht (2026-12-01); `JARLENS-REVIEW.md` bleibt als Historie, weil die Phase-16-Dokumente es zitieren.
