# gitlens: Plan Architektur-Regeln (compute once, Descriptions am Model, einheitliche Formatierung)

Stand: 2026-12-01 (gitlens 0.2.0)
Begleitend zu `research/JARLENS-REVIEW.md`. Ergänzt `PLAN-PRD.md` (Phasen 8 bis 15 abgeschlossen), ersetzt es nicht.

> **Historie (Phase 16 umgesetzt, 2026-12-01):** Dieser Entwurf wird nicht mehr gepflegt; der Stand steht in `.planning/codebase/` und in den Zusammenfassungen unter `.planning/phases/16-architecture-rules/`. Ob die Datei gelöscht wird, entscheidet der PO.
>
> **Abgelöst (2026-12-01):** Dieser Entwurf ist in `.planning/phases/16-architecture-rules/` aufgegangen (CONTEXT und Pläne 16-01 bis 16-05). Dort stehen die geprüften Befunde, die getroffenen Entscheidungen und die geänderte Reihenfolge (typisierte Pipeline zuerst, D37). Diese Datei bleibt als Historie.
>
> **Status (Entwurf):** Entwurf, nichts entschieden und nichts umgesetzt. Die Befunde zu gitlens stammen aus einer Übersichtsprüfung durch einen Explore-Agenten (Dateinamen und Zeilen nicht einzeln nachgelesen). **Vor Phase 16 jede genannte Stelle im Code bestätigen.** Entscheidungen werden wie im PRD-Plan als D37 ff. nummeriert.

---

## 1. Ziel und Regeln

Zwei verbindliche Regeln für gitlens:

- **R1: Jede Metrik wird in einem Lauf genau einmal berechnet.** Alle weiteren Verbraucher (andere Analyzer, Insights, Package-Zeilen, Summary, Checks, Writer) lesen den Wert und rechnen ihn nicht neu.
- **R2: Descriptions der Werte stehen am Model und werden einheitlich verwendet, ebenso die Ausgabeformatierung.** Es gibt eine Quelle für Name, Beschreibung, Typ und Einheit je Wert. CSV, JSON, Excel, HTML, Summary und `check`/`diff` beziehen alles daraus.

Beide Regeln werden **durch Tests erzwungen**, nicht nur beschrieben (Lehre aus dem jarlens-Review: dort sind sie Prosa und werden genau an den ungeprüften Stellen gebrochen).

## 2. Ist-Zustand (zu bestätigen)

**R1: mehrfach berechnete Werte**
- Commit-Liste pro Datei (`history[path].map{it.commit}.distinctBy{it.sha}`) wird an rund 8 Stellen neu gebildet: `ClassMetricsAnalyzer`, `PackageMetricsAnalyzer`, `OwnershipInsight` (Zeile 56), `HistoryRiskInsight` (31), `WorkInsights` (169), dreimal in `analyzer/CodeInsights.kt`.
- `ChurnSizeInsight` (`CodeInsights.kt` 34 bis 38) rechnet `commitCountTotal` und `daysSinceLastChange` neu, die `ClassMetricsAnalyzer.row` schon liefert.
- `RepeatOffendersInsight` und `BugfixStormsInsight` rechnen Bugfix-Zahl und -Quote bzw. die Bugfix-Commits neu.
- Churn (`added + deleted`) in `HistoryRiskInsight` (27), `PackageMetricsAnalyzer` (24) und `ClassMetricsAnalyzer`.
- `AuthorStats`/`fractalValue`/`ownershipRatio`/`ActiveAuthors`/`mainAuthor` in `HistoryRiskInsight`, `ClassMetricsAnalyzer`, `OwnershipInsight`, `WorkInsights`, obwohl `ClassRow` sie trägt.
- Bugfix-Gesamtzahl in `AnalysisRunner` (214) für die Summary.
- `AnalysisRunner.run` (rund 160 Zeilen) verkettet `ownership_doa` und `history_risk_score` von Hand.

**R2: Descriptions und Formatierung**
- Keine Descriptions: `ClassRow`, `PackageRow`, `CouplingRow` sind reine Data Classes, `Column` hat nur `name`, `type`, `value`. Es gibt keine Legende. Spaltennamen sind Literale in `export/table/Tables.kt`, doppelt zu den Property-Namen und zum README (ab Zeile 91). `Summary` nutzt `@SerialName`-Strings ohne Beschreibung.
- `MetricText` ist solide (eine Rundungsregel, drei Nachkommastellen, wirft bei nicht endlichen Werten) und wird von CSV, JSON, Excel, HTML und `SummaryWriter` genutzt.
- Ausnahmen: `cli/ReportTools.kt` Zeile 12 hat ein eigenes `percent()` (`%.0f%%`), dadurch formatieren `check` und `diff` anders als die Reports. `ExcelWriter` 96/97 rundet über `BigDecimal(MetricText.decimal(v))`. `MetricText` kennt weder Prozent noch Einheit. `CheckThresholds` und deren Meldungen sind Literale in `ReportChecker`. `SummaryWriter` baut das Verhältnis per Hand als `JsonUnquotedLiteral`.

## 3. Zielbild

```
Read → Message-Merkmale → Mailmap → Anonymize → Filter → Index   (unverändert, D28)
        ↓
     Facts      einmal pro Datei: Commits (dedupliziert), Daten, Churn, Bugfix-Zahl, Author-Stats
        ↓
     Metrics    Klassen- und Package-Zeilen, lesen nur Facts
        ↓
     Insights   lesen Zeilen und Facts, nie die Roh-History
        ↓
     AnalysisResult   ← einzige Quelle für alle Writer und für check/diff
        ↓
     Writers    lesen nur: Name, Description, Typ, Einheit aus dem Model, Format aus MetricText
```

Neue Bausteine:
- **`FileFacts`** (Paket `model`, reine Daten) plus `FactsBuilder` (Paket `analyzer`). Einmal pro Lauf, unveränderlich.
- **`Metric`-Registry** (Enum oder gleichwertig, Paket `model`) mit `id` (= Spaltenname), `description`, `type`, `unit`, `level`, `category`. Analog zu jarlens `MetricMetadata` plus `ValueDescriptor`, aber in einem Typ, solange die Menge klein ist (siehe D38).
- **`Column`** in `Tables.kt` referenziert die Registry statt Namen und Typ als Literal zu tragen.
- **`MetricText`** bekommt Prozent und Einheit. `ReportTools.percent()`, der Excel-Umweg und der Handbau in `SummaryWriter` entfallen.
- **Legende** (`gitlens_metrics_legend.csv` bzw. Excel-Sheet) wird aus der Registry erzeugt.

## 4. Phasen

Jede Phase ist ein eigener Commit-Block, baut und testet sauber (`gradlew clean test`), und **ändert keinen Output**, außer es steht ausdrücklich dabei. Refactoring und neue Features werden nicht gemischt.

### Phase 16: Absicherung vor dem Umbau
- Golden-Test: Ausgabe der Referenzläufe (Test-Repo plus `checkstyle`) als CSV/JSON festhalten, damit die folgenden Phasen byte-gleich beweisbar sind. Bestehenden `-Dgitlens.equivalence`-Test prüfen, ob er das schon leistet.
- Ist-Zustand aus §2 gegen den Code bestätigen und die Liste der Verstöße korrigieren.
- Entscheidungen D37 bis D39 treffen (§6).
- **Abnahme:** Golden-Test grün, Liste bestätigt.

### Phase 17: `FileFacts` (R1)
- `FileFacts` und `FactsBuilder`. Der Runner baut sie einmal nach dem Index.
- `ClassMetricsAnalyzer` und `PackageMetricsAnalyzer` lesen Facts.
- Insights nacheinander umstellen (`CodeInsights`, `OwnershipInsight`, `HistoryRiskInsight`, `WorkInsights`, `RepeatOffenders`, `BugfixStorms`). Danach liest kein Insight mehr `history` direkt.
- `AnalysisRunner`: Bugfix-Gesamtzahl und die handverkettete Reihenfolge kommen aus Facts bzw. deklarierten Eingängen.
- **Abnahme:** Output byte-gleich, `distinctBy{it.sha}` kommt nur noch im `FactsBuilder` vor (per grep und per Test).

### Phase 18: Registry und Descriptions (R2, Teil 1)
- Registry für alle Spalten der Tabellen und der Summary (Anzahl vorab zählen, siehe D38).
- `Column` referenziert die Registry. Spaltennamen als Literale in `Tables.kt` entfallen.
- Beschreibungen aus README (Spaltenliste ab Zeile 91) und PRD in die Registry überführen. Das README wird danach aus der Registry erzeugt oder verweist auf die Legende (D39).
- Legende als Ausgabe (CSV, Excel-Sheet, ein Abschnitt in HTML).
- Summary: `@SerialName`-Literale durch Registry-Ids ersetzen.
- **Abnahme:** Output der Tabellen byte-gleich, nur die Legende ist neu. Jede Spalte hat eine nicht leere Description.

### Phase 19: Einheitliche Formatierung (R2, Teil 2)
- `MetricText`: Prozent und Einheit ergänzen, ein Formatter je `type`/`unit`.
- `ReportTools.percent()`, Excel-Umweg und `JsonUnquotedLiteral`-Handbau entfernen.
- `CheckThresholds` und deren Meldungstexte auf Registry und `MetricText` umstellen.
- **Abnahme:** Reports byte-gleich. **Bewusste Änderung:** `check` und `diff` formatieren Quoten künftig wie die Reports. Im CHANGELOG nennen und prüfen, ob maschinelles Lesen der Meldungen betroffen ist.

### Phase 20: Erzwingen
- ArchUnit-Test nach jarlens-Muster: Schichten als Daten, Writer und `export` nutzen nur `model`, Analyzer nutzen `history` nicht (nur `FactsBuilder`), Library-Grenzen. Zyklen auf **allen** Package-Ebenen prüfen, nicht nur Top-Level (V7 im Review).
- **Konsistenztest** (R2): jede Spalte jeder Tabelle und jedes Summary-Feld hat einen Registry-Eintrag, jeder Registry-Eintrag kommt in einem Output vor oder ist ausdrücklich ausgenommen (Inventartest wie `MetricInventoryTest`).
- **Kein-Rechnen-im-Writer-Test** (R1): Wertvergleich zwischen den Formaten (CSV = JSON = Excel = HTML), dazu eine Suche im Export-Paket nach `average`, `sumOf`, `maxOf`, `count{`, die nur freigegebene Stellen zulässt. Das ist grob, aber besser als Prosa.
- Coverage-Gates und Per-Package-Baseline wie in jarlens einführen, falls nicht vorhanden.
- **Abnahme:** Tests schlagen nachweislich an, wenn man testweise in einem Writer einen Wert neu berechnet bzw. eine Spalte ohne Description anlegt.

### Phase 21: Doku und Hook
- Eine lebendige Regeldatei (R1, R2, Schichten, Format), im selben Commit wie jede Regeländerung gepflegt. Kein zweites Konventionsdokument.
- `STATE.md` und README aktualisieren, CHANGELOG-Eintrag, Version anheben.
- Pre-Commit-Hook oder CI führt Tests und ArchUnit aus, nicht nur den Linter (jarlens-Lücke).
- Dieses Dokument und `JARLENS-REVIEW.md` nach Abschluss auf „Historie“ setzen.

## 5. Risiken

- **Output-Drift beim Umbau.** `distinctBy` und Reihenfolgen können Werte verschieben, wenn Facts anders sortieren als die bisherigen Analyzer. Gegenmittel: Golden-Test in Phase 16, jede Phase einzeln committen.
- **Die Registry wird zur Pflegelast.** Jede neue Metrik braucht Eintrag, Description und Typ. Das ist gewollt, aber der Inventartest muss klare Fehlermeldungen liefern.
- **`check`/`diff`-Formatwechsel** in Phase 19 ist der einzige beabsichtigte Output-Unterschied.
- **Falsche Annahmen über den Ist-Zustand,** da die Befunde nicht einzeln nachgelesen sind. Phase 16 fängt das ab.

## 6. Offene Entscheidungen

- **D37: Facts als Pipeline-Schritt mit typisierten Ergebnis-Schlüsseln (wie jarlens `Step`/`ResultKey`) oder als einmal gebautes Objekt, das der Runner durchreicht?** Empfehlung: Objekt, weil gitlens nur wenige Stufen hat. Die Pipeline lohnt sich erst, wenn Reihenfolge-Fehler real auftreten. Trade-off: Ohne Schlüssel prüft kein Runner die Reihenfolge, das fängt dann nur der ArchUnit-Test.
- **D38: Eine Registry (`Metric`) oder zwei wie in jarlens (`MetricMetadata` plus `ValueDescriptor`)?** Empfehlung: eine, bis Nicht-Metrik-Spalten (Namen, Status, Relationen) die Metrik-Felder `level`/`category` unbrauchbar machen.
- **D39: README-Spaltenliste aus der Registry erzeugen oder nur auf die Legende verweisen?** Erzeugen verhindert Drift, braucht aber einen Gradle-Task und einen Test, der den Stand prüft.
- **D40: Soll die Legende Teil der Standardausgabe sein oder per Flag?** Empfehlung: immer, sie ist klein.

## 7. Nicht Teil dieses Plans

- Neue Metriken oder Namensänderungen (das PRD bleibt maßgeblich).
- Ein HTML-Redesign. Falls der HTML-Writer wächst, JS und CSS in Resource-Dateien legen (jarlens V3), aber erst, wenn es soweit ist.
- Eine Pipeline-Architektur wie in jarlens, solange D37 nicht anders entscheidet.
