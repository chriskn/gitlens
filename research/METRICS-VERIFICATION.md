# gitlens — Prüfung der Metriknamen und -bedeutungen gegen die Literatur

Stand: 2026-11-26. Ziel: saubere Metriken und Bezeichner. Geprüft wurden die Spalten des PRD (`Anforderungsdokument Gitlens.md`, §3), die Insights und die Formeln in `PLAN-PRD.md`.

**Prüfstand:** *Original gelesen* heißt, die Definition steht im Volltext oder Quelltext, den ich lokal gelesen habe. *Suchtreffer* heißt, ich kenne die Aussage nur aus Zusammenfassungen von Suchergebnissen und Sekundärquellen. *Eigene Definition* heißt, es gibt dafür keinen Literaturbegriff, die Spalte ist unsere Festlegung.

## Ergebnis in Kürze

| Spalte / Begriff | Prüfstand | Urteil | Maßnahme |
|---|---|---|---|
| `fractal_value` | Original gelesen | stimmt mit D'Ambros, Lanza, Gall (2005) überein | keine |
| `ownership_ratio`, `main_author` | Original gelesen | stimmt (commit-basiert, Bird et al. 2011) | Beschreibung sagt „commit-basiert“ (erledigt) |
| `coupling_degree` | Original gelesen (Code-Maat-Quelltext) | stimmt: `shared-revs / average-revs`, Spalte `degree` | PRD nutzt `avg` (erledigt) |
| `jaccard_index` | Suchtreffer | Standardformel | keine |
| Truck Factor (Avelino) | Original gelesen | Algorithmus und DoA-Koeffizienten bestätigt; PRD-Kennzahl ist keiner | `class_majority_authors`, `package_majority_authors` (erledigt) |
| `lines_churned` | Suchtreffer | Summe aus hinzugefügt und gelöscht ist die übliche Definition | umbenannt von `net_lines_changed` (erledigt) |
| `bugfix_commit_count`, `bugfix_ratio` | Original gelesen (Śliwerski) | Śliwerski verknüpft Bug-Nummern mit Änderungen; reine Schlüsselwort-Erkennung ist eine Vereinfachung | Doku nennt es Heuristik (erledigt), Korrektur unten |
| `days_since_last_change` | Suchtreffer | passt zu „Code Age“ bei CodeScene (Zeit seit der letzten Änderung) | keine |
| `age_days` | Suchtreffer | **Namenskonflikt:** „Code Age“ meint die Zeit seit der *letzten* Änderung, unsere Spalte die seit dem *ersten* Commit | umbenannt in `days_since_first_commit` (erledigt) |
| `active_authors_ratio` | Eigene Definition | **entartet:** Wenn das Fenster der gelesene Zeitraum ist, ist jeder Autor darin aktiv, der Wert ist immer 1,0 | neu definiert über `analysis.activeAuthorPeriod`, Dauer, Default `2m` (erledigt) |
| `hotspots` (Insight) | Suchtreffer | Tornhill: Änderungshäufigkeit × Komplexität. Unser Score (Churn × log(1+LoC)) enthält keine Komplexität | Spalte `churn_size_score`, Insight `churn_size`, „Hotspot“ erst im Join mit jarlens (erledigt) |
| MTBC (Insight) | Suchtreffer | keinen etablierten Begriff gefunden | umbenannt in `mean_days_between_changes` (erledigt) |
| `code_health` (Insight) | Hintergrundwissen, nicht geprüft | **Namenskollision** mit CodeScenes „Code Health“, das Code-Qualität misst | umbenannt in `history_risk_score` (erledigt) |
| `package_commit_count`, `package_churn_lines`, `package_bugfix_commits`, `package_distinct_authors`, `co_changed_packages_count`, `coupling_type` | Eigene Definition | keine Literatur nötig | keine, die Formeln stehen im PRD |

## Einzelprüfung

### `fractal_value` — stimmt
- D'Ambros, Lanza, Gall (2005), *Fractal Figures: Visualizing Development Effort for CVS Entities*, VISSOFT. [PDF](https://www.si.usi.ch/assets/publications/conf/vissoft/vissoft2005/DAmbrosLG05.pdf). **Original gelesen.**
- Formeln 1 und 2: `Fractal Value = 1 − Σ (nc(aᵢ) / NC)²`, `nc(aᵢ)` = Commits des Autors, `NC` = Summe. Wertebereich 0 (ein Autor) bis 1 (nicht erreichbar). Das ist die PRD-Formel. CodeScene nennt dieselbe Größe „Fragmentation“. Der Name `fractal_value` ist der Originalname.

### `ownership_ratio`, `main_author` — stimmt
- Bird, Nagappan, Murphy, Gall, Devanbu (2011), *Don't Touch My Code!*, FSE. [PDF](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/bird2011dtm.pdf). **Original gelesen.**
- *Ownership* = Anteil des Contributors mit dem höchsten Anteil, gemessen in **Commits**. *Minor Contributor* = unter 5 % der Commits, *Major Contributor* = 5 % oder mehr. Avelino und Rigby meinen mit Ownership dagegen DoA beziehungsweise Blame. Die Spalte ist daher als „commit-basiert“ beschrieben.

### `coupling_degree` — stimmt mit Code Maat
- Quelltext von Code Maat (Tornhill), `logical_coupling.clj`. **Original gelesen.** Formel `coupling = shared-revs / average-revs` (als Prozent), Kommentar: „the number of shared revisions divided by the average number of revisions for the two coupled modules“. Ausgabespalten `entity`, `coupled`, `degree`, `average-revs`. Quelle: [github.com/adamtornhill/code-maat](https://github.com/adamtornhill/code-maat).
- Die frühere PRD-Formel mit `min` ist nirgends belegt und ersetzt. Varianten mit `max` im Nenner („Jaccard-ähnlich“) gibt es in der Literatur, der Name `coupling_degree` ist an die Code-Maat-Formel gebunden. Code Maat gibt Prozent aus, wir geben den Anteil 0 bis 1 aus.

### `jaccard_index`
- `shared / (a + b − shared)` ist die Standardformel (**Suchtreffer**, keine einzelne Primärquelle geprüft).

### Change Coupling — Begriff und Definition belegt
- D'Ambros, Lanza, Robbes (2009), *On the Relationship Between Change Coupling and Software Defects*, WCRE. [PDF](https://inf.usi.ch/lanza/Downloads/DAmb2009e.pdf). **Suchtreffer:** Change Coupling ist die implizite Beziehung zwischen Artefakten, die während der Evolution häufig gemeinsam geändert wurden.
- Gall et al. (1998): „logical coupling“. Tornhill, CodeScene: „temporal coupling“. Die Entscheidung für **Change Coupling** passt zur Literatur von D'Ambros und Lanza.

### Truck Factor — Algorithmus bestätigt, PRD-Kennzahl ist keiner
- Avelino, Passos, Hora, Valente (2016), *A Novel Approach for Estimating Truck Factors*, ICPC. [arXiv](https://arxiv.org/pdf/1604.06766). **Original gelesen** (Abschnitt III, Algorithmus 1).
- **DoA:** `DOA(md, fp) = 3.293 + 1.098·FA + 0.164·DL − 0.321·ln(1 + AC)`. `FA` = 1, wenn der Entwickler die Datei angelegt hat, `DL` = Änderungen des Entwicklers an der Datei, `AC` = Änderungen aller anderen. Es ist der natürliche Logarithmus.
- **Autor einer Datei:** normalisierter DoA (höchster Wert der Datei = 1) größer als `k = 0,75` **und** absoluter DoA nicht kleiner als `m = 3,293`.
- **Truck Factor:** Greedy. Start bei 0. Solange Autoren übrig sind: Abdeckung (Anteil der Dateien, die noch einen Autor haben) berechnen. Liegt sie unter 0,5, Abbruch. Sonst den Autor mit den meisten Dateien entfernen und den Zähler um 1 erhöhen. Der Truck Factor ist die Zahl der Entfernungen.
- Die PRD-Kennzahl für das Package („kleinste Gruppe mit über 50 % der Package-**Commits**“) ist damit kein Truck Factor: andere Größe (Commits statt abgedeckter Dateien), keine DoA, andere Autorenauswahl. Deshalb heißen die Spalten `class_majority_authors` und `package_majority_authors` (Definition im PRD). Den Truck Factor gibt es nur nach Avelino, in der Insight `ownership_doa`.
- Ferreira, Mombach, Valente (2019, *Software Quality Journal*) vergleichen Avelino, Rigby (Blame) und Cosentino (pro Artefakt), keine rechnet über Commit-Anteile eines Packages (**Original gelesen**, ICPC-2017-Fassung *A Comparison of Three Algorithms for Computing Truck Factors*; die Journalfassung 2019 nicht). Einen etablierten Namen für die Commit-Variante habe ich nicht gefunden.

### `lines_churned` — früher `net_lines_changed`
- Die meisten Studien definieren Code Churn als Summe aus hinzugefügten und gelöschten Zeilen (**Suchtreffer**, [Making Software, Code Churn](https://www.oreilly.com/library/view/making-software/9780596808310/ch23s03.html)). Nagappan und Ball (2005, [PDF](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/icse05churn.pdf)): „Churned LOC“ = hinzugefügt plus geändert, „Deleted LOC“ getrennt; absolute Werte sind schwache, relative Werte starke Prädiktoren (**Suchtreffer**). „Net“ klingt nach Differenz und ist falsch.
- Eine relative Churn-Spalte (normiert auf Dateigröße) steht im PoC als `rel-churn` und fehlt im PRD.

### `bugfix_commit_count`, `bugfix_ratio`
- Śliwerski, Zimmermann, Zeller (2005), *When do changes induce fixes?*, MSR. [PDF](https://www.st.cs.uni-saarland.de/edu/softmine2007/Papers/sliwerski05a.pdf). **Original gelesen.** Sie verknüpfen Bugreports aus einer Fehlerdatenbank mit Änderungen über Bug-Nummern in der Message (Konfidenz steigt mit Schlüsselwort wie „fixed“). Unsere musterbasierte Erkennung ist die vereinfachte Variante ohne Bugdatenbank. Details und Korrektur in der zweiten Prüfrunde. Die Muster sind konfigurierbar (PLAN-PRD §2.5), es bleibt eine Heuristik.

### `days_since_last_change` und `age_days`
- CodeScene definiert **Code Age** als die Zeit seit der letzten Änderung der Datei, in Monaten ([Doku](https://docs.enterprise.codescene.io/latest/guides/technical/code-age.html), **Suchtreffer**). Jede Änderung zählt, auch ein Verschieben der Datei macht sie „jünger“.
- `days_since_last_change` entspricht dem. `age_days` (Tage seit dem ersten Commit) trägt im Alltagsgebrauch genau den Namen, der bei CodeScene die letzte Änderung meint. Mit `since` ist es zudem nicht das Anlagedatum, sondern der erste Commit im gelesenen Zeitraum. Vorschlag: **`days_since_first_commit`**.

### `active_authors_ratio`
- PRD: „Anteil der beteiligten Autoren, die im Analysezeitfenster noch im Repo aktiv waren.“ Seit der Entscheidung, dass das Fenster der gelesene Zeitraum ist, kommen alle beteiligten Autoren aus diesem Zeitraum und sind per Definition aktiv. Der Wert ist immer 1,0. Eine Literaturdefinition habe ich nicht gesucht. Entschieden 2026-11-26: „aktiv“ = mindestens ein Commit im Repository innerhalb einer Dauer vor `window_end_date`, `analysis.activeAuthorPeriod`, Default `2m` (der PoC-Wert `orphanInactiveMonths = 12` für verwaiste Dateien bleibt davon getrennt und heißt künftig `insights.mainAuthorInactivePeriod: 12m`).

### Hotspot, MTBC, Code Health (Insights)
- **Hotspot:** Tornhill definiert Hotspots als Kombination aus Änderungshäufigkeit und Komplexität ([InfoQ, 2015](https://www.infoq.com/news/2015/03/code-as-a-crime-scene), **Suchtreffer**). Der Insight-Score (Churn × log(1 + LoC), recency-gewichtet) enthält keine Komplexität. Vorschlag: Spalte `churn_size_score`, das Wort Hotspot erst im Join mit der Jarlens-Komplexität.
- **MTBC:** Eine etablierte Definition habe ich nicht gefunden (Suchtreffer nennen nur Churn, Change Frequency, Volatility). Der Begriff stammt aus dem PoC, die Definition lautet „Tage zwischen aufeinanderfolgenden Commits auf die Datei“. Vorschlag: `mean_days_between_changes` oder streichen.
- **Code Health:** Der PoC-Wert ist ein gewichteter Score aus Git-Historie (Churn, Minor Contributors, Truck Factor, Fragmentierung, Orphans). CodeScenes „Code Health“ misst Code-Qualität aus dem Quelltext (nach meinem Wissen, nicht geprüft; Quelle zum Lesen: Tornhill, Borg, *Code Red*, [arXiv 2203.04374](https://ar5iv.labs.arxiv.org/html/2203.04374)). Namenskollision. Vorschlag: `history_risk_score`.

## Zweite Prüfrunde (2026-11-26): Insights und Rest

Geprüft wurde, was die PoC-Analyzer tatsächlich berechnen (`src/main/.../analyzer/*.kt`), gegen die Primärquellen. Diese Quellen habe ich lokal als Volltext gelesen: Nagappan und Ball (2005), Śliwerski et al. (2005), Eyolfson et al. (2011), Kamei et al. (2013), Hindle et al. (2008), Ferreira et al. (2017, ICPC, *A Comparison of Three Algorithms for Computing Truck Factors*) sowie die Code-Maat-Quelltexte `sum_of_coupling.clj` und `communication.clj`. Nicht lesbar waren D'Ambros et al. (2009, die Datei ist auf dem Server nicht abrufbar) und Rigby et al. im Original (nur über Ferreira).

### Übersicht

| Metrik (PoC) | Prüfstand | Befund | Vorschlag |
|---|---|---|---|
| DoA-Berechnung (`ownership_doa`) | Original gelesen (Avelino) | **PoC weicht von der Formel ab:** `DL` ist dort die Zahl der eigenen Änderungen, im PoC sind es hinzugefügte Zeilen. `AC` ist dort die Zahl der Änderungen *aller anderen*, im PoC die eigenen. | Bei der Migration nach Avelino implementieren |
| Truck Factor, Orphan-Algorithmus | Original gelesen | Greedy-Schleife stimmt mit Algorithmus 1 überein | keine |
| Truck Factor pro Datei | Original gelesen (Ferreira über Cosentino) | **Existiert:** Cosentino et al. definieren ihn pro Artefakt (siehe unten) | Als Quelle für `class_majority_authors` nennen, kein Namenskonflikt |
| Minor/Major Contributors | Original gelesen (Bird) | **PoC zählt über Blame-Zeilen (5 %), Bird über Commits** | Doku: „blame-basiert“ oder auf Commits umstellen |
| `orphan` | Original gelesen (Ferreira/Rigby) | PoC: Hauptautor seit N Monaten inaktiv. Avelino: Datei verwaist, wenn *alle* Autoren weg sind. Rigby: ≥ 90 % der Zeilen von ausgeschiedenen Entwicklern. | Vorschlag `main_author_inactive` |
| `knowledge_island` | Suchtreffer (CodeScene) | PoC: genau ein Autor in der gesamten Historie. CodeScene: Datei, die *überwiegend* von einer Person stammt. | Vorschlag `single_author_file` |
| SOC (Sum of Coupling) | Original gelesen (Code-Maat-Quelltext) | **PoC: Summe der Confidence-Werte. Code Maat: Summe über Commits von (Dateien im Commit − 1).** Nicht dasselbe. | Entfällt im Plan; wenn nötig `sum_of_coupling` nach Code Maat |
| `relative churn` | Original gelesen (Nagappan) | Analog zu M1/M2, aber andere Größen (siehe unten) | Formel dokumentieren |
| `lines_churned` | Original gelesen (Nagappan) | Nagappan: „Churned LOC“ = hinzugefügt **plus geändert**, „Lines worked on“ = Churned plus gelöscht. Unser Wert (aus `git numstat`) zählt geänderte Zeilen doppelt. | Definition im PRD präzisieren |
| Bugfix-Erkennung | Original gelesen (Śliwerski) | Śliwerski verlangt eine Bug-Nummer; Schlüsselwort allein ist dort keine Verknüpfung. Reine Schlüsselwort-Klassifikation ist eine verbreitete Vereinfachung. | Aussage im Dokument korrigiert (unten) |
| `repeat_offenders`, `bugfix_storms` | Eigene Begriffe | **Zwei verschiedene Bugfix-Definitionen im PoC:** Offenders nehmen Typ `fix` *oder* Schlüsselwort (`fix|bug|hotfix|patch`), Storms nur den Typ `fix`. | Beide aus `bugfixPatterns` speisen (Plan §2.5) |
| `hotspots`/`churn_size`, Recency-Gewichtung | Suchtreffer (Graves 2000) | Zeitgewichtung der Historie ist in der Literatur üblich (Graves et al. 2000 nutzen die Beiträge der Historie als besten Prädiktor; die Form „weighted time damp“ nenne ich aus dem Gedächtnis, nicht geprüft). Die **Halbwertszeit von 180 Tagen ist unsere Wahl**. | Als eigener Parameter ausweisen, konfigurierbar machen |
| `commit_risk` | Original gelesen (Kamei, Eyolfson, Hindle), Suchtreffer (Mockus/Weiss) | Faktoren teils belegt, **Gewichte (3/2/2/1,5/1,5) sind unvalidiert** | Als Heuristik kennzeichnen |
| Nachtcommits (`night`) | Original gelesen (Eyolfson) | **PoC rechnet in UTC mit 22:00 bis 05:59.** Eyolfson: lokale Zeit des Committers, Zeitfenster Mitternacht bis 4 Uhr. | Lokale Zeit aus dem Git-Offset, Fenster konfigurierbar |
| `social_gravity` | Suchtreffer (Cataldo) | Begriff ist nicht in der Literatur. Zugrunde liegt die Idee der Socio-Technical Congruence. | Vorschlag `coordination_gap_ratio` |
| `churn_matrix` | Eigene Definition | Kein Literaturbegriff gefunden | Vorschlag `cross_owner_changes` |
| Co-Authorship-Graph | Original gelesen (Code Maat) | Kanten „gemeinsame Dateien“ entsprechen Code Maats `communication` (`shared`). Dort ist die Stärke `shared / average`. | Kante `shared_files`, optional `strength` nach Code Maat |
| `code_health` / `history_risk_score` | Eigene Definition | Komponenten haben Literatur, die **Kombination über z-Werte und Gewichte nicht** | bleibt „beta“ |

### Befunde im Detail

**DoA im PoC weicht von Avelino ab (wichtig für die Migration).**
- Avelino (Abschnitt III, Schritt 4): „`DL`: number of changes in `f` made by `md`“ und „`AC`: number of changes in `f` made by any developer, except `md`“.
- PoC (`OwnershipAnalyzer`, `TruckFactorAnalyzer`): `deliveredLines` summiert `linesAdded` (also Zeilen statt Änderungen), und `acceptedChanges` zählt die Commits *desselben* Autors (also nicht die der anderen).
- Folge: Die Formel `3,293 + 1,098·FA + 0,164·DL − 0,321·ln(1+AC)` liefert damit andere Werte, und der Abzug für fremde Änderungen fehlt. Die `ownership_doa`-Insight muss bei der Migration nach Avelino neu gerechnet werden. Der Greedy-Algorithmus und die Schwellen sind dagegen korrekt (`k = 0,75`, Abbruch bei Abdeckung unter 0,5; Avelino verlangt `DoA ≥ m`, der PoC `>`).

**Truck Factor pro Datei (Cosentino).**
- Ferreira et al. beschreiben den CST-Algorithmus: Primäre Entwickler eines Artefakts haben mindestens Wissen `Kp = 1/D` (`D` = alle Entwickler, die das Artefakt je geändert haben), sekundäre mindestens `Ks = Kp/2`. Der Truck Factor des Artefakts ist `|P ∪ S|`.
- Das ist eine andere Definition als `class_majority_authors` (kleinste Gruppe über 50 % der Commits), aber derselbe Gedanke auf Dateiebene. Wer den Literaturbegriff will, bräuchte CST; wir bleiben bei der dokumentierten eigenen Kennzahl.
- Rigby et al. (laut Ferreira): Blame-basiert, Zeile verwaist, wenn der letzte Autor ausgeschieden ist, Datei verwaist ab 90 % verwaister Zeilen, zufällige Gruppen, nicht deterministisch.

**Minor Contributors.** Bird et al. zählen Commits (unter 5 % der Commits). Der PoC zählt Blame-Zeilen (`blame.linesByAuthor`, Anteil unter 5 % der Zeilen) und nennt das trotzdem Bird-Metrik. Der Name „Minor Contributors“ ist nur mit Commit-Basis korrekt.

**Bugfix nach Śliwerski, Korrektur meiner früheren Aussage.** Ich hatte geschrieben, ein Commit gelte als Fix, wenn die Message eine Bug-Nummer *oder* Schlüsselwörter enthält. Aus dem Volltext: Śliwerski verknüpft Bugreports aus einer Fehlerdatenbank mit Änderungen. Die syntaktische Konfidenz steigt, wenn die Zahl ein Bug-Nummern-Muster trifft und die Message ein Schlüsselwort wie „fixed“ enthält oder nur aus Nummern besteht. Ohne Bugdatenbank gibt es das Verfahren so nicht. Unsere Erkennung (Schlüsselwörter oder Muster in der Message) ist die vereinfachte, in der MSR-Praxis verbreitete Variante. Mockus und Votta (2000) klassifizieren Änderungen automatisch nach dem Beschreibungstext (**Suchtreffer**), ihr Verfahren habe ich nicht im Volltext gelesen. Beides ist eine Heuristik.

**Nachtcommits.** Eyolfson et al. (2011, Abstract): Commits zwischen Mitternacht und 4 Uhr sind signifikant fehleranfälliger, Commits zwischen 7 und 12 Uhr weniger. Zeiten werden in der lokalen Zeit des Committers ausgewertet, die Git je Commit mitspeichert. Der PoC (`CommitRhythmAnalyzer`, `RiskPerCommitAnalyzer`) rechnet in UTC und zählt 22:00 bis 05:59. Für Teams in anderen Zeitzonen sind die Werte damit verzerrt. Die Studie wurde an Linux-Kernel und PostgreSQL gemacht, die Aussage ist nicht auf jedes Team übertragbar.

**Commit Risk.**
- Größe und Streuung als Risikofaktor: Kamei et al. (2013) nutzen `NS`, `ND`, `NF`, Entropie (Streuung) und `LA`, `LD`, `LT` (Größe); Erfahrung als `EXP`, `REXP`, `SEXP`. Mockus und Weiss nennen Größe, Streuung, Zweck und Erfahrung (**Suchtreffer**). Der Faktor „new to module“ entspricht `SEXP = 0` nur grob (der PoC nimmt das erste Verzeichnissegment der ersten Datei als Modul).
- Gegenbefund zu „Big-Bang = Risiko“: Hindle et al. (2008) zeigen, dass große Commits überwiegend perfektiv (Umbauten, Lizenz, Formatierung) und kleine eher korrektiv sind. Ein Big-Bang-Commit ist daher nicht automatisch fehlerträchtig.
- Kein Beleg gefunden für „Commit ohne Issue-Key“ als Risikofaktor.
- Die Gewichte (Big-Bang 3, Nacht 2, Hotspot 2, kein Key 1,5, neu im Modul 1,5) sind nirgends kalibriert. Das ist eine Heuristik, kein Vorhersagemodell.

**SOC.** Code Maat (`sum_of_coupling.clj`): „The metric gives the number of shared transactions for a module“, berechnet als Summe über alle Commits von „Dateien im Commit minus 1“ je Datei. Der PoC summiert dagegen Confidence-Werte der Paare über `minSupport` und `confidence ≥ 0,5`. Der Name SOC passt nicht zu dem, was im PoC berechnet wird. Da der Plan Confidence und Lift ohnehin streicht, entfällt die PoC-Variante.

**Relative Churn.** Nagappan und Ball: M1 = Churned LOC / Total LOC (Churned = hinzugefügt plus geändert), M2 = Deleted LOC / Total LOC, M6 „Lines worked on“ = Churned plus Deleted. Der PoC rechnet `(hinzugefügt + gelöscht) / aktuelle Zeilen` (aus Blame). Die Richtung stimmt, die Größen sind nicht gleich: Geänderte Zeilen zählen in `numstat` auf beiden Seiten. Im PRD sollte stehen: „Summe aus `git`-Zeilen hinzugefügt und gelöscht“, nicht „Churned LOC nach Nagappan“.

**Co-Authorship, Social Gravity, Churn-Matrix.**
- Code Maat `communication` (Quelltext): Idee nach Conway's Law, Zahl der gemeinsam bearbeiteten Entitäten zwischen Autorenpaaren, Stärke `shared / average` (der Durchschnitt der Gesamtzahlen beider Autoren). Das entspricht der Kante `sharedFiles` im Graph.
- „Social Gravity“ (`sharedFiles / coCommits`) ist ein PoC-Begriff. Verwandt ist die Socio-Technical Congruence von Cataldo et al. (2008): Koordinationsbedarf aus gemeinsam geänderten Dateien gegen tatsächliche Koordination (**Suchtreffer**). `coCommits` (Co-Authored-By) ist nur ein schwacher Stellvertreter für Koordination. Der Name sollte das als Näherung zeigen.

### Vorschläge (umgesetzt am 2026-11-26 in PRD und Plan §2.7; PoC-Code unverändert)

| Jetzt | Vorschlag | Grund |
|---|---|---|
| Minor Contributors (Blame) | `minor_contributors` nur mit Commit-Basis, sonst `minor_contributors_blame` | Bird zählt Commits |
| `orphan` | `main_author_inactive` | Avelino und Rigby meinen etwas anderes |
| `knowledge_island` | `single_author_file` | CodeScene meint „überwiegend ein Autor“ |
| `social_gravity`, `gravity_ratio` | `coordination_gap_ratio` | Näherung an Socio-Technical Congruence |
| `churn_matrix` | `cross_owner_changes` | beschreibt, was gezählt wird |
| `night_commits` (UTC, 22 bis 6 Uhr) | `late_night_commits`, lokale Zeit, Fenster `insights.lateNightHours` (Default 0 bis 4 Uhr) | Eyolfson |
| `commit_risk` | Name bleibt, Spalte `risk_score`, Doku „Heuristik, nicht validiert“ | Gewichte unkalibriert |
| SOC | streichen oder `sum_of_coupling` nach Code Maat | PoC-Wert ist ein anderer |

### Noch nicht gelesen
D'Ambros et al. (2009) und Rigby et al. (2016) im Original, Mockus und Weiss (2000) und Mockus und Votta (2000) im Volltext, Graves et al. (2000) im Original, Claes et al. (2018, *Do programmers work at night or during the weekend?*), Thongtanunam et al. (2016) zu Ownership. Die Zeitgewichtung mit Halbwertszeit 180 Tage und die Parameter der Storms (3 Fixes in 30 Tagen) haben keine Quelle.

## Entschieden (2026-11-26)
`package_bus_factor` (PRD) heißt `package_majority_authors`, dazu kommt `class_majority_authors`: kleinste Zahl von Autoren mit mehr als 50 % der Commits, eigene dokumentierte Kennzahl, kein Truck Factor. Der Truck Factor nach Avelino bleibt dem System und der Insight `ownership_doa` vorbehalten.

## Dritte Prüfrunde (2026-12-02): Texte der Legende gegen die Quellen

Anlass: ein Review der Legende (`gitlens_metrics_legend`). Die Quellen aus `LITERATURE.md` 1.8 wurden gelesen und die Texte in `model/Metric.kt` danach geändert (Commit `fix(legend)`). Was die Quellen für unsere Spalten heißen:

| Spalte | Befund aus der Quelle | Folge im Text |
|---|---|---|
| `doa_main_value` | Die Gewichte stammen von Fritz et al. 2010 (Regression auf Selbsteinschätzungen, andere Systeme), Avelino übernimmt sie; `FA` ist dort 1, wenn der Entwickler die Datei angelegt hat; `DL` und `AC` zählen Commits. Bei uns ist `FA` der Autor der ersten Änderung im gelesenen Zeitraum, das ist nur ohne `since` der Ersteller | Quelle und `FA` genau benannt |
| `doa_author_count` | `k = 0.75` und `m = 3.293` hat Avelino von Hand an 120 Dateien aus sechs Projekten abgestimmt (64 % der Autoren sind Top-1 nach `git blame`); Autorenschaft ist „not a strict notion“ | Hinweis auf die Abstimmung |
| `rel_churn` | Nagappan und Ball: Churned LOC = hinzugefügt plus geändert, ohne gelöschte; gelöschte Zeilen sind M2; es gibt kein „(hinzugefügt + gelöscht) / Größe“ | „inspired by“, keine Aussage zur Vorhersagekraft |
| `minor_contributors_blame` | Bird et al. zählen Commits je Binary über die ganze Entwicklung, 5 % mit Sensitivität 2 bis 10 %; wir zählen überlebende Blame-Zeilen | Unterschied genannt |
| `late_night` | Eyolfson et al.: lokale Zeit des Committers, 0 bis 4 Uhr (wie unser Standard `0-4`), Korrelation ohne Ursache | Quelle als Anlass, kein Bug-Anspruch |
| `new_to_module` | Eyolfson misst Erfahrung als Zeit seit dem ersten Commit im Projekt; Mockus und Weiss zählen frühere Änderungen, insgesamt (EXP) und je Subsystem (SEXP) | als eigene Heuristik beschrieben |
| `fractal_value` | D'Ambros et al.: Commit-Anteile, Wertebereich 0 bis nahe 1, nie 1 | „Commits, nicht Zeilen“ |
| `coordination_gap_ratio` | Cataldo et al.: Congruence ist der Anteil der Koordinationsanforderungen, die durch Kommunikation erfüllt wurden; Co-Authorship zählt nicht | „kein Maß für tatsächliche Koordination“ |
| `coupling_degree` | Code Maat: `shared / average` als ganze Prozentzahl 0 bis 100; ist gleich dem Sørensen-Dice-Koeffizienten | Verhältnis 0 bis 1, Skala genannt |
| `shared_commits`, `coupling_commits_excluded` | Code Maat (`--max-changeset-size`, Standard 30) und Zimmermann et al. 2005 (mehr als 30 Entitäten, CVS-Merges) lassen große Change-Sets aus; unser Standard `maxFilesPerCommit` ist ebenfalls 30. Warum Code Maat 30 wählt, steht weder im README noch in `cmd_line.clj` | Grund „Massenänderungen“ statt interner Nummer |
| Change Coupling allgemein | Gall et al. messen gemeinsame Änderungen über Releases, nicht Commits | Abweichung bekannt, im Legendentext nicht eigens genannt |

Offen und nicht geprüft: die TOSEM-Fassung von Fritz et al. 2014 (kostenpflichtig) und das Warum der Zahl 30 bei Code Maat.
