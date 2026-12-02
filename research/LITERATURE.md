# gitlens — Literatur- und Tool-Recherche

Stand: 2026-10-19 (Abschnitt 1.8 und die Quellenliste ergänzt 2026-12-02)
Zielprojekt: CLI-Tool `gitlens` (Kotlin + JGit, shadowJar) zur Git-History-Analyse.
Zweck dieses Dokuments: Fundament und Vokabular aus Forschung + bestehenden Tools,
damit wir weder Rad neu erfinden noch Metriken naiv implementieren.

---

## 1. Akademische Grundlagen

### 1.1 Truck / Bus Factor

- **Avelino, Passos, Hora, Valente (2016): "A Novel Approach for Estimating Truck Factors"** — ICPC 2016.
  Formalisiert Truck Factor (TF) über eine *Degree of Authorship* (DoA) Formel pro
  (Autor, Datei): `DOA(e, f) = 3.293 + 1.098*FA + 0.164*DL - 0.321*ln(1 + AC)` (natürlicher Logarithmus, laut Volltext geprüft 2026-11-26)
  mit `FA` = First-Authorship (1 wenn Erstautor), `DL` = eigene Commits auf die Datei,
  `AC` = fremde Commits auf die Datei. Ein Autor ist "Autor" einer Datei, wenn
  `DOA_norm > 0.75` (DOA_norm = DOA / höchster DOA der Datei) **und** `DOA >= 3.293`. TF = minimale Zahl der Autoren,
  die entfernt werden müssen, bis >50 % aller Dateien "verwaist" sind.
  Studie über 133 GitHub-Projekte: 65 % haben TF ≤ 2.
  Validiert von 67 Projekten (84 % Zustimmung).
  arXiv: https://arxiv.org/abs/1604.06766

- **Jabrayilzade et al. (2022): "Bus Factor In Practice"** — ICSE SEIP.
  Realitäts-Check gegen Avelino: Developer-Interviews zeigen, dass pure Git-basierte
  TF oft falsch sind (Reviewer, Architekten, Doku-Owner nicht sichtbar).
  arXiv: https://arxiv.org/pdf/2202.01523

- **Klimov et al. (JetBrains, 2024): "Bus Factor Explorer"** — Open-Source-Tool
  (JetBrains) rund um TF, kombiniert mehrere Heuristiken.
  arXiv: https://arxiv.org/html/2403.08038v1

- Follow-up "Fast and Accurate Heuristics for Bus-Factor Estimation" (2025)
  arXiv: https://arxiv.org/html/2508.09828v1

Terminologie: Die Community nutzt "Bus Factor" (populär) und "Truck Factor"
(akademisch) synonym. **Avelino hat sich im Paper für "Truck Factor" entschieden.**

### 1.2 Change Coupling / Co-Change / Logical Coupling

- **Gall, Hajek, Jazayeri (1998): "Detection of Logical Coupling Based on Product
  Release History"** — ICSM 1998. Ursprung des Begriffs *logical coupling*.
  Dateien, die gemeinsam geändert werden, sind "logisch gekoppelt", auch wenn
  kein struktureller Code-Link existiert.
  PDF: https://plg.uwaterloo.ca/~migod/846/papers/gall-coupling.pdf

- **Zimmermann, Weißgerber, Diehl, Zeller (2004): "Mining Version Histories to
  Guide Software Changes"** — ICSE 2004 (*Most Influential Paper Award 2014*).
  Nutzt Association Rules ("Programmers who changed X also changed Y") über
  Commit-Transaktionen. Vorhersage: Top-3-Vorschläge enthalten in 64 % der Fälle
  eine korrekte Datei.
  PDF: https://thomas-zimmermann.com/publications/files/zimmermann-icse-2004.pdf
  Retrospektive 2024: https://www.computer.org/csdl/journal/ts/5555/01/10854513/23QQWOC5ZYc

- Standardmetriken aus Association-Rule-Mining (Apriori):
  - **Support** = `|commits_mit_A_und_B| / |alle_commits|`
  - **Confidence** = `P(B | A) = support(A ∪ B) / support(A)` (asymmetrisch)
  - **Lift** = `confidence / support(B)` — > 1 bedeutet überzufällige Kopplung
  Codefinity/GeeksforGeeks für die Formeln.

- Code Maat nennt die symmetrische Variante **"Sum of Coupling (SOC)"** —
  wie oft eine Datei insgesamt zusammen mit anderen geändert wurde.

### 1.3 Hotspot & Change Prediction

- **Nagappan & Ball (2005): "Use of Relative Code Churn Measures to Predict
  System Defect Density"** — ICSE 2005. Relative Churn-Metriken (Churn /
  Komponentengröße, Churn / Zeit) sagen Defektdichte mit ~89 % Accuracy voraus.
  **Absolute** Churn allein ist schwach — es muss normalisiert sein.
  PDF: https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/icse05churn.pdf

- **Tornhill: "Your Code as a Crime Scene" (2015, 2. Aufl. 2024)** und
  **"Software Design X-Rays"** (Pragmatic Bookshelf). Definiert die populäre
  **Hotspot = Komplexität × Change-Frequenz** Heuristik. Das Buch beschreibt
  temporal coupling, knowledge map, change coupling, onion/hotspot visuals,
  code biomarkers.
  https://pragprog.com/titles/atcrime2/your-code-as-a-crime-scene-second-edition/

### 1.4 Code Ownership

- **Bird, Nagappan, Murphy, Gall, Devanbu (2011): "Don't Touch My Code!
  Examining the Effects of Ownership on Software Quality"** — FSE 2011.
  Windows Vista / Windows 7 Dataset. Zentrale Erkenntnis:
  **Zahl der Minor Contributors** (< 5 % Beiträge) einer Datei korreliert
  stärker mit Fehlern als fast jede andere Metrik.
  Minor contributor = < 5 %, Major contributor = ≥ 5 %.
  PDF: https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/bird2011dtm.pdf
  Replikation (Greiler, Herzig, Czerwonka): bestätigt an 4 weiteren MS-Produkten.

- **"An Analysis of the Effect of Code Ownership on Software Quality"** —
  Weitere Microsoft-Studie zu Ownership-Metriken.
  https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/ownership.pdf

- Übersicht moderner Ownership-Konzepte (2024): "Code Ownership: The Principles,
  Differences, and Their Associations with Software Quality"
  arXiv: https://arxiv.org/html/2408.12807v1

### 1.5 Developer Collaboration & Knowledge

- **Zimmermann (2006): "Knowledge Collaboration by Mining Software
  Repositories"** — Indirekte Kollaboration über Co-Authorship im VCS.
  PDF: https://thomas-zimmermann.com/publications/files/zimmermann-kcsd-2006.pdf

- **Nassif & Robillard (ICSE 2017): "Revisiting Turnover-Induced Knowledge
  Loss in Open Source Projects"** / Rigby et al.: Knowledge Loss durch
  Developer-Turnover ist messbar: Successor-Developer sind weniger produktiv
  und machen mehr Fehler.
  Verwandt: Mockus "Quantifying and Mitigating Turnover-Induced Knowledge Loss"
  (ICSE 2016): https://dl.acm.org/doi/10.1145/2884781.2884851

- Netzwerkanalyse-Reviews: arxiv.org/abs/1712.00865
  "On Using Network Science in Mining Developers Collaboration"

### 1.6 Code Decay

- **Eick, Graves, Karr, Marron, Mockus (2001): "Does Code Decay? Assessing the
  Evidence from Change Management Data"** — IEEE TSE 27(1).
  15 Jahre Change-History eines Telefon-Switching-Systems. Definiert
  **Code Decay Indices**: zunehmende Zahl von Dateien pro Change, zunehmende
  Zahl von Autoren pro Datei, zunehmende Spans pro Change usw.
  PDF: https://wwwbroy.in.tum.de/lehre/vorlesungen/sw/SS2004/files/2001_Eick_Decay.pdf

### 1.7 Übergreifende MSR-Referenzen

- **Hassan (2008): "The Road Ahead for Mining Software Repositories"** —
  ICSM FoSM 2008. Field-definierender Rückblick + Ausblick.
  PDF: https://research.cs.queensu.ca/home/ahmed/home/teaching/CISC880/F09/presentations/MSRTheRoadAhead_ICSM2008_Ahmed_Hassan.pdf

- **Kagdi, Collard, Maletic (2007): "A Survey and Taxonomy of Approaches for
  Mining Software Repositories in the Context of Software Evolution"** —
  JSME 19:77–131. Taxonomie entlang 4 Achsen: what / why / how / quality.
  https://onlinelibrary.wiley.com/doi/abs/10.1002/smr.344

### 1.8 Quellen der Legendentexte (Stand 2026-12-02)

Diese Arbeiten stehen hinter den Texten von `gitlens_metrics_legend` (`model/Metric.kt`). „Gelesen“ heißt: der Volltext oder die genannte Stelle wurde am 2026-12-02 geöffnet (PDF lokal in Text umgewandelt) oder in der zweiten Prüfrunde gelesen (`METRICS-VERIFICATION.md`). Links, die nur auflösen, sind so vermerkt. Was sie für gitlens heißen, steht in `METRICS-VERIFICATION.md`, „Dritte Prüfrunde“.

- **Fritz, Ou, Murphy, Murphy-Hill (2010): "A Degree-of-Knowledge Model to Capture Source Code Familiarity"** — ICSE 2010 (Cape Town), Bd. 1, S. 385–394. Gelesen. Ursprung der Gewichte `3.293`, `1.098`, `0.164`, `-0.321` (lineare Regression auf Selbsteinschätzungen von Entwicklern, 1 bis 5, über 40 Code-Elemente, zwei Teams). DOI: nicht bestätigt.
  PDF: https://www.cs.ubc.ca/~fritz/papers/icse10_dok_web.pdf
- **Fritz, Murphy, Murphy-Hill, Ou, Hill (2014): "Degree-of-Knowledge: Modeling a Developer's Knowledge of Code"** — ACM TOSEM 23(2). Nicht gelesen (kostenpflichtig); Artikelnummer nicht bestätigt. Von Avelino als Quelle der Gewichte genannt.
  https://doi.org/10.1145/2512207 (löst auf, Seite nicht gelesen)
- **Nagappan, Ball (2005): "Use of Relative Code Churn Measures to Predict System Defect Density"** — ICSE 2005. Gelesen. Churned LOC = hinzugefügte plus geänderte Zeilen, gelöschte Zeilen zählen getrennt (M2); acht relative Maße M1 bis M8 auf Windows Server 2003. Eine Spalte „(hinzugefügt + gelöscht) / Größe“ ist keins davon.
- **Bird, Nagappan, Murphy, Gall, Devanbu (2011): "Don't Touch My Code!"** — FSE 2011. Gelesen. Ownership = Anteil der Commits je Komponente (Windows-Binary), Minor Contributor unter 5 % (Sensitivität 2 bis 10 %), gezählt werden Commits, nicht Zeilen; Merges zählen nicht.
- **Eyolfson, Tan, Lam (2011): "Do Time of Day and Developer Experience Affect Commit Bugginess?"** — MSR 2011, S. 153–162. Gelesen. Lokale Zeit des Committers; Commits zwischen Mitternacht und 4 Uhr sind in Linux und PostgreSQL fehlerreicher (Korrelation, keine Ursache); Erfahrung ist die Zeit seit dem ersten Commit des Autors im Projekt, nicht je Modul.
  https://doi.org/10.1145/1985441.1985464 (nicht geöffnet) · https://patricklam.ca/papers/11.msr.time-of-day.pdf
- **D'Ambros, Lanza, Gall (2005): "Fractal Figures: Visualizing Development Effort for CVS Entities"** — VISSOFT 2005, S. 46–51. Gelesen. Fractal Value = 1 − Σ (nc(aᵢ)/NC)², gezählt in Commits, Wertebereich 0 bis nahe 1.
  https://doi.org/10.1109/VISSOF.2005.1684303 (nicht geöffnet; die DOI schreibt VISSOF) · https://www.inf.usi.ch/lanza/PUBS/P/DAmb2005b.pdf
- **Cataldo, Herbsleb, Carley (2008): "Socio-Technical Congruence: A Framework for Assessing the Impact of Technical and Work Dependencies on Software Development Productivity"** — ESEM 2008, S. 2–11. Gelesen. Congruence = Anteil der Koordinationsanforderungen (aus Abhängigkeiten, z. B. gemeinsam geänderte Dateien), die durch tatsächliche Koordination erfüllt wurden; als Koordination dienen Team, Ort, Kommentare in Modification Requests und Chat, nicht Co-Authorship.
  https://doi.org/10.1145/1414004.1414008 (nicht geöffnet) · https://herbsleb.org/web-pubs/pdfs/cataldo-socio-2008.pdf
- **Gall, Hajek, Jazayeri (1998): "Detection of Logical Coupling Based on Product Release History"** — ICSM 1998. Gelesen. Logische Kopplung = beobachtetes gleiches Änderungsverhalten von Elementen über Releases (Module und Programme), nicht Commits.
- **Zimmermann, Zeller, Weißgerber, Diehl (2005): "Mining Version Histories to Guide Software Changes"** — IEEE TSE 31(6), S. 429–445 (Journalfassung, nicht die ICSE-2004-Fassung aus 1.2). Gelesen. Ignoriert „all changes that affect more than 30 entities“ (CVS-Merge-Transaktionen); Einheit sind Entitäten (Datei, Klasse, Methode).
  https://doi.org/10.1109/TSE.2005.72 (löst auf)
- **Mockus, Weiss (2000): "Predicting Risk of Software Changes"** — Bell Labs Technical Journal 5(2), S. 169–180. Gelesen. Risikofaktoren: Größe, Intervall, Diffusion (Dateien, Module, Subsysteme, Entwickler), Erfahrung, Zweck der Änderung. Erfahrung EXP = Zahl früherer Deltas des Entwicklers; SEXP zählt nur Deltas im berührten Subsystem.
  https://doi.org/10.1002/bltj.2229 (nicht geöffnet) · https://mockus.org/papers/bltj13.pdf
- **Kamei, Shihab, Adams, Hassan, Mockus, Sinha, Ubayashi (2013): "A Large-Scale Empirical Study of Just-in-Time Quality Assurance"** — IEEE TSE 39(6), S. 757–773. Gelesen in der zweiten Prüfrunde.
  https://doi.org/10.1109/TSE.2012.70 (löst auf)
- **Śliwerski, Zimmermann, Zeller (2005): "When Do Changes Induce Fixes?"** — MSR 2005. Gelesen in der zweiten Prüfrunde (SZZ). Seitenzahl nicht bestätigt.
  https://doi.org/10.1145/1083142.1083147 (nicht geöffnet)
- **Ferreira, Valente, Ferreira (2017): "A Comparison of Three Algorithms for Computing Truck Factors"** — ICPC 2017, S. 207–217. Gelesen in der zweiten Prüfrunde.
  https://doi.org/10.1109/ICPC.2017.35 (löst auf)
- **Hindle, German, Holt (2008): "What Do Large Commits Tell Us? A Taxonomical Study of Large Commits"** — MSR 2008, S. 99–108. Gelesen in der zweiten Prüfrunde.
  https://doi.org/10.1145/1370750.1370773 (nicht geöffnet)
- **Code Maat** (Tornhill), https://github.com/adamtornhill/code-maat — `degree` ist `shared-revs / average-revs` als ganze Prozentzahl (0 bis 100); Standardwerte: `--max-changeset-size 30`, `--min-revs 5`, `--min-shared-revs 5`, `--min-coupling 30`. Die Quelltexte `logical_coupling.clj` und `communication.clj` wurden über eine Zusammenfassung gelesen, die Option aus `cmd_line.clj` im Wortlaut.

---

## 2. Existierende Tools

| Tool | Stack | Fokus | Lizenz | Status |
|---|---|---|---|---|
| CodeScene | Clojure/Java (closed) | Behavioral Code Analysis, SaaS + Enterprise | kommerziell | aktiv |
| Code Maat | Clojure (JAR) | CLI-Vorgänger von CodeScene | GPL-3.0 | low activity, stabil |
| git-of-theseus | Python + matplotlib | Code-Alterung (Theseus-Paradox) | Apache 2.0 | low activity |
| hercules | Go + Python plots | DAG-basierte Analyse-Engine | Apache 2.0 | src-d-Firma zerschlagen; sporadisch |
| PyDriller | Python Framework | Programmierbares Mining-Framework | Apache 2.0 | aktiv |
| Git-Truck | TypeScript/React | Hierarchisches Repo-Treemap | MIT | aktiv |
| GitStats | Python | HTML-Report (klassisch) | GPL-2.0 | legacy |
| git-fame | Ruby / Python | Autor-Linien-Statistik via `git blame` | MIT | moderat |
| gitinspector | Python | HTML/XML-Statistik pro Autor | GPL-3.0 | kaum gewartet |
| onefetch | Rust | Terminal-"neofetch" fürs Repo | MIT | sehr aktiv |
| git-sim | Python + Manim | Simuliert Git-Kommandos visuell | GPL-2.0 | aktiv — anderer Zweck |
| git-quick-stats | Bash | Interaktives Stats-CLI | MIT | aktiv |
| GrimoireLab (CHAOSS) | Python + Elastic + Kibana | Komplette Analytics-Plattform | GPL-3.0 | aktiv |

### CodeScene (Tornhill, kommerziell)
- Gold-Standard-Referenz. Analysen: Hotspots (Komplexität × Change-Freq),
  Change Coupling, X-Ray (function-level), Code Health 1–10, Knowledge Map,
  Team Coupling, "Virtual Code Review".
- Hat ein eigenes Konzept "Goals" (Supervise / Refactor / OK) um Hotspots zu
  klassifizieren.
- Doku: https://codescene.com/product/behavioral-code-analysis
  https://docs.enterprise.codescene.io/

### Code Maat (Open-Source-Vorgänger von CodeScene)
- Clojure, GPL-3.0. Nimmt Git/Hg/SVN/P4/TFS-Logs als Input (nicht direkt Repo).
- Analyse-Namen (nützlich als Vokabular!): `abs-churn`, `age`, `author-churn`,
  `authors`, `communication`, `coupling`, `entity-churn`, `entity-effort`,
  `entity-ownership`, `fragmentation`, `identity`, `main-dev`,
  `main-dev-by-revs`, `messages`, `refactoring-main-dev`, `revisions`, `soc`
  (Sum of Coupling), `summary`.
- https://github.com/adamtornhill/code-maat

### git-of-theseus (Erik Bernhardsson)
- Python, Apache 2.0. Fragestellung: Wie viele Zeilen aus Jahr X leben noch?
- Nutzt `git blame` zur Analyse der Zeilen-Kohorten → Survival-Plots,
  Autor-Cohorts, Stackplots.
- Blog: "The half-life of code" — zeigt oft 3–5 Jahre Code-Halbwertszeit.
- Rust-Rewrite existiert: `gix-of-theseus`.
- https://github.com/erikbern/git-of-theseus

### hercules (source{d})
- Go + Python-Plot-Companion `labours`. Apache 2.0. source{d} als Firma ist
  weitgehend verschwunden (seit ~2019), die Entwicklung ist seit 2020 nur
  sporadisch (Hauptautor hat Entwicklung "schrittweise wieder aufgenommen").
  Technisch beeindruckend (DAG-basierte Plugins, incrementelles RB-Tree-
  Blaming), aber langfristiger Support ist unsicher.
- Analysen: Burndown (schneller als git-of-theseus), File-Burndown, Churn-Matrix
  (Wer ändert wessen Code?), Code Ownership, File Coupling, Structural Hotness,
  Sentiment-Analyse der Commit-Messages.
- https://github.com/src-d/hercules

### PyDriller
- Python Framework, Apache 2.0. Keine fertige Analyse — ein API-Toolkit zum
  Mining. Großer akademischer Nutzerkreis.
- Lazy-Iteration über Commits, bequeme Diff-APIs. ~50 % weniger LoC als GitPython-
  Lösungen.
- https://github.com/ishepard/pydriller

### Git-Truck
- TypeScript/Vite/React/Remix, MIT. Lokale, interaktive **Treemap-Visualisierung**.
  Dateien hierarchisch nach Verzeichnisstruktur; Mapping Farbe/Größe auf
  Metrik (LoC, Commits, Top-Autor, etc.).
- Von Mircea Lungu et al. als Academic Tool entwickelt (IEEE 2022).
- https://github.com/git-truck/git-truck

### GitStats, git-fame, gitinspector
- Klassische "statisches HTML aus git log"-Tools. Gut für Autor-Rankings und
  simple Churn-Graphen, kein Konzept von Coupling/Hotspot/Ownership-Qualität.
- git-fame = einfache `git blame`-Aggregation nach Autor.

### onefetch (Rust)
- Terminal "neofetch für git repos" — Autoren, LoC, Sprachenverteilung, LICENSE,
  erstellt am, Head, Size. ASCII-Art des Sprachen-Logos. **Kein Analyse-Tool,
  eher Repo-Visitenkarte.**
- https://github.com/o2sh/onefetch

### git-sim
- Simuliert, was ein `git`-Befehl **tun würde** (via Manim-Animation).
  Anderes Problemfeld — kein History-Mining.
- https://github.com/initialcommit-com/git-sim

### git-quick-stats
- Bash-Script, MIT. Interaktives Terminal-Menü für Standard-Statistiken
  (Commits per Autor, pro Tag, etc.). Pragmatisch, kein Framework.
- https://github.com/git-quick-stats/git-quick-stats

### GrimoireLab (CHAOSS Foundation)
- Große Analytics-Plattform (Perceval + GrimoireELK + Kibana). Schluckt nicht nur
  Git, sondern GitHub Issues, Mailinglisten, Jira, Slack. Für wissenschaftliche
  Community-Analysen und OSS-Health-Dashboards.
- Deutlich schwergewichtiger als unser Scope.
- https://chaoss.github.io/grimoirelab/

### Weitere (knapp)
- **cregit** — generiert Views zur Provenance eines Linux-Kernel-Code-Stücks.
- **git-pandas** — Python/Pandas-Wrapper um Git für Ad-hoc-Analyse im Notebook.
- **git-ownership** (MichaelMure, Go) — HTML-Report der Ownership-Entwicklung.
- **AskGit / Mergestat** — "SELECT * FROM commits WHERE …" — SQL über Git.
- **Repowise, GitClear, Haystack** — kommerzielle SaaS-Konkurrenten zu CodeScene.

---

## 3. Konzept-Vokabular, das wir übernehmen sollten

Wir sollten die etablierten akademischen und Code-Maat-Begriffe nutzen,
nicht neue erfinden.

- **Truck Factor** (akademischer Begriff, Avelino). "Bus Factor" als Synonym
  erwähnen, aber primär "Truck Factor" verwenden.
- **Degree of Authorship (DoA)** — konkrete Formel für Ownership (Avelino).
  Alternative/einfachere Varianten: *lines-owned* via `git blame` (Bird).
- **Major vs. Minor Contributor** — Cutoff 5 % (Bird et al.). Metriken:
  - *# major developers*
  - *# minor developers*
  - *ownership of top owner* (Prozent)
  Bird fand den **count of minor contributors** als stärksten Defekt-Prädiktor —
  das sollten wir prominent reporten.
- **Logical / Change Coupling** (Gall) == **Co-Change** (Zimmermann) ==
  **Temporal Coupling** (Tornhill). In unserem Report konsistent **einen** Namen
  wählen (Vorschlag: "Change Coupling" oder "Logical Coupling").
- **Support / Confidence / Lift** — Association-Rule-Metriken sauber nennen
  und nicht als "Score" zusammenwerfen.
- **Sum of Coupling (SOC)** — Code-Maat-Begriff für die symmetrische
  Gesamt-Kopplung einer Datei (nützlich fürs CLI-Ranking).
- **Hotspot** = Komplexität × Change-Frequenz (Tornhill). Für Change-Frequenz
  einen Zeitraum (z. B. "last 180 days") angeben, sonst wird's sinnlos.
- **Code Decay Indices** (Eick): # Autoren pro Datei, # Changes mit vielen
  Dateien, Alter des Codes vs. Churn. Nicht als eine Zahl, als ein Vektor.
- **Code Churn** sauber unterscheiden:
  - *absolute churn* (lines added + lines deleted)
  - *relative churn* (churn / size, churn / age) — nach Nagappan/Ball viel
    besserer Prädiktor.
- **Code Age / Code Freshness** — Alter des aktuellen Zustands einer Datei
  (letzter Change-Timestamp). Git-of-Theseus-Terminologie: *cohort* (Jahr, in
  dem die Zeile hinzugefügt wurde).
- **Knowledge Map** (Tornhill) — pro Datei: Top-Owner mit Farbe/Namen.
  Komplement zu Hotspot-Map.
- **Fragmentation** (Code Maat) — Shannon-Entropie der Autoren-Verteilung
  einer Datei. Niedrige Fragmentation = ein Owner; hohe = alle fassen alles an.
- **Churn Matrix** (hercules) — Wer ändert *wessen* Code? Verwandt mit
  "Knowledge Transfer"-Signal.
- **Communication** (Code Maat) — welche Autoren bearbeiten dieselben Dateien
  (impliziter Kommunikationsbedarf).
- **Feature Spread** — in der Literatur weniger standardisiert. Vorschlag:
  Zahl der distinct Dateien, die ein Issue-Key / eine Feature-Branch berührt.
  Verwandt mit **Scattering** / **Tangling** aus der Concern-Mining-Literatur.
- **Conventional Commits** — https://www.conventionalcommits.org/ — Standard
  Format `<type>(<scope>): <desc>`. Types: feat, fix, docs, style, refactor,
  test, chore, build, ci, perf, revert. **Breaking changes** entweder per `!`
  oder Footer `BREAKING CHANGE:`. Scope ist optional aber sehr nützlich für
  Grouping. SemVer-Mapping: `fix` → patch, `feat` → minor, breaking → major.
- **Issue Keys** — GitHub: `#123`, `GH-123`, `owner/repo#123`.
  GitLab: `#123`, `GL-123`, `group/project#123`.
  Jira: `[A-Z]{2,}-\d+` (z. B. `PROJ-42`) — Standard-Regex.
  Close-Keywords (GitHub): `close[sd]?`, `fix(e[sd])?`, `resolve[sd]?`
  (case-insensitive).

### Metriken, die man leicht übersieht

- **First-Authorship Flag** — wer hat die Datei erstellt? Sehr starkes
  Ownership-Signal (Avelino's `FA` wiegt mit Faktor 1.098).
- **Author Entropy / Fragmentation** — siehe oben.
- **Churn Matrix** — "Who modifies whose code" nicht pro Datei, sondern pro
  (Author × Author)-Paar.
- **Commit-Message-Länge/-Qualität** — proxy für "flüchtige" vs. "sorgfältige"
  Commits.
- **Weekend / Nighttime Commits** — proxy für Stress/Overtime (vorsichtig,
  heikel bzgl. Privacy).
- **Branch-Lifetime** / **PR-Review-Latenz** — Flow-Metriken.
- **Co-Authorship via `Co-Authored-By:`-Trailer** — mittlerweile GitHub-Standard,
  oft übersehen.

---

## 4. Lücken und Chancen für gitlens

Nach Durchsicht der Konkurrenz:

1. **Kein populäres Tool im JVM-Ökosystem.** Code Maat (Clojure/JAR) ist die
   nächstgelegene JVM-Lösung, aber (a) GPL-3.0, (b) niedrige Aktivität,
   (c) Input ist der *Log* (nicht das Repo), (d) Clojure schreckt viele
   Contributors ab. Kotlin + JGit ist ein offenes Feld.

2. **Konvention Commits + Issue-Linking machen die wenigsten.** Code Maat hat
   `messages`-Analyse, aber ohne Conventional-Commits-Parsing und ohne
   Issue-Key-Extraktion. Hier können wir mit sehr wenig Code Mehrwert liefern
   (Feature-Spread via Issue-Keys = unser USP).

3. **Hotspot-Analyse ohne externes Complexity-Backend** — die meisten Tools
   brauchen externen Lizen-/Complexity-Zähler. JGit allein liefert Change-
   Frequenz; für die Komplexitätsdimension brauchen wir mindestens LoC
   (billig) oder ein Pluggable-Interface für cloc/tokei/Lizard-Output.
   Wenn wir das sauber lösen (JSON-Input), schlagen wir viele Tools.

4. **Anonymisierung ist bei den freien Tools fast nirgends vorhanden.**
   CodeScene hat es; Code Maat / git-of-theseus / hercules nicht nativ.
   Für DSGVO-Kontext in europäischen Unternehmen ist das ein echtes Argument.
   Wichtig: *Pseudonymisierung* (stabiler Hash) ist nicht gleich
   *Anonymisierung* (GDPR: Rückschluss unmöglich). Deshalb:
   - deterministischer HMAC(secret, email) für konsistente IDs über Reports,
   - optionale "Role-Flatten"-Modi (nur Rolle, keine Identität),
   - `.mailmap`-Support unbedingt (siehe `onefetch`-FAQ).

5. **Co-Authorship via Trailer wird fast nie ausgewertet.** Git-fame und
   gitinspector ignorieren `Co-Authored-By:`-Zeilen komplett → unterschätzte
   Pairing-/Mob-Effekte. Easy Win.

6. **Reproduzierbare CLI-Output-Formate** (JSON + Markdown + optional HTML)
   sind bei den älteren Tools ein Mix. Onefetch zeigt gut, wie man JSON/YAML
   als first-class ausgibt. PyDriller ist Framework, kein Reporting-Tool.
   Wenn gitlens standardmäßig **sauberes JSON + hübsches Markdown** liefert,
   ist das besser als 90 % der Konkurrenz.

7. **Keiner macht "Feature Spread" explizit.** Alle machen file-centric
   Analysen; aber "Wie weit greift ein Jira-Ticket in den Code?" ist eine
   genuin interessante Projektleitungs-Frage, die mit Ticket-Keys trivial
   messbar ist.

8. **Change Coupling-Tools berechnen Support/Confidence oft asymmetrisch**,
   zeigen das aber nicht klar in der Ausgabe. Symmetrische **Sum of Coupling**
   plus klassisches Support/Confidence/Lift-Tripel wäre methodisch sauber.

9. **Rust-Tools (gix-of-theseus, onefetch) sind extrem schnell.** JVM-Start
   ist unser Bottleneck. shadowJar + nativer Image (GraalVM native-image)
   als späterer Build-Target wäre ein Diskussionspunkt — mindestens
   `-Xss`/`-Xmx`-Defaults sinnvoll setzen, warmen JGit-ObjectReader cachen.

### "Warum nicht einfach X nutzen?" — die berechtigten Fragen

- **Code Maat**: Reifstes Tool, deckt sehr viele Analysen ab. Ernsthafte
  Konkurrenz. Gegenargumente: GPL-3.0 (bei kommerziellen Nutzern problematisch),
  Clojure-Codebase (Contributor-Hürde), Input nur über VCS-Logs (nicht direkt
  Repo — mühsam), kein Conventional-Commits/Issue-Key-Parsing, kein
  Anonymisierungs-Modus, 2024 nur noch wenige Commits. **Legitim das zu
  schlagen**, aber wir sollten die Analyse-Namen 1:1 übernehmen.
- **PyDriller**: Nur Framework. Kein End-User-Tool. Kein direkter Konkurrent,
  eher Vorbild für die interne API.
- **Hercules**: Technisch spannend (DAG, inkrementelles Blaming), aber
  Maintenance-Risk; src-d-Firma zerschlagen. Nicht als "einfach übernehmen"
  tauglich.
- **CodeScene**: Kommerziell. Nicht ersetzbar für den vollen Umfang, aber als
  Benchmark für die Vokabel-Wahl ideal.

Zusammengefasst: **Code Maat ist die ernsthafteste "Warum nicht das nutzen?"-
Frage.** Antwort: Kotlin-first, modernes CLI-UX, Conventional-Commits-Nativität,
Anonymisierung by default, direkte JGit-Integration statt Log-Preprocessing,
Permissive License (nicht GPL).

---

## 5. Konkrete Empfehlungen für unseren Feature-Katalog

### Ergänzen

- **Degree of Authorship (DoA)** als zweite Ownership-Berechnung neben
  simpler Blame-Linien-Zählung. Formel in der Doku zitieren.
- **Minor-Contributor-Count pro Datei** als eigene Metrik — das ist Birds
  Headline-Finding und einfach zu berechnen.
- **Churn relativ** (lines-churned pro LoC, pro Woche) zusätzlich zu absolut.
- **Author Entropy / Fragmentation** (Shannon über Autor-Linien-Verteilung)
  pro Datei.
- **Churn Matrix** (Autor × Autor): wer hat wie viele Zeilen von wem geändert?
  Kleines Zusatz-Report, aber starkes Signal für Knowledge-Flow.
- **Code-Age-Verteilung** à la git-of-theseus (Cohorts).
  Reicht als Report über Jahrestöpfe; keine Plot-Pflicht.
- **Co-Authored-By-Trailer-Parsing.** Default an.
- **`.mailmap`-Respekt.** Default an.
- **Breaking-Change-Erkennung** aus Conventional Commits (`!`-Flag und
  `BREAKING CHANGE:`-Footer).
- **Issue-Key-Dedup** über definierbare Regex-Liste (nicht nur Jira — auch
  Linear `[A-Z]+-\d+`, GitHub `#\d+`, GH-URL etc.).

### Anders benennen

- Unser internes "Bus Factor" sollte **"Truck Factor"** heißen (akademisch
  korrekt + weniger makaber). Entscheidung 2026-11-26: nur "Truck Factor", kein Alias.
- "Ownership" präzisieren: wir meinen entweder **Blame-based Ownership**
  (Zeilen) oder **DoA-based Ownership** (Commits + First-Authorship). Beide
  in der Doku unterscheiden.
- "Co-Change" vs. "Logical Coupling" vs. "Temporal Coupling" — **einen**
  Namen festlegen. Entscheidung 2026-11-26: **"Change Coupling"** überall, kein Synonym.

### Risiken (wo wir zu simpel sein könnten)

- **Truck Factor nur über Blame-Lines** ist naiv (lineare Zählung berücksichtigt
  weder Erstautor noch Zeitabklang). Mindestens **DoA-Variante** anbieten;
  idealerweise die Avelino-Validierungs-Studie als Default-Algorithmus.
- **Co-Change ohne Zeitfenster** liefert Noise aus Repo-Umbauten (Mass-Renames,
  Format-Commits). Standardmäßig:
  - Commits > N Dateien (z. B. > 20) ausschließen oder downweighten,
  - Merge-Commits ausschließen,
  - Zeitfenster-Option (`--since`).
- **Hotspot ohne Komplexitäts-Signal** = reine Change-Frequenz-Liste. Wir
  brauchen mindestens LoC-Dimension. Pluggable Complexity-Input ist ein Muss.
- **Churn ohne Normalisierung** = Nagappans Fehlerbild. Immer *relative* Churn
  mitreporten.
- **Autoren-Identität ohne `.mailmap`** → zerstört Ownership-Metriken komplett.
- **Rename-Tracking.** JGit kann Follow-Rename, aber muss explizit aktiviert
  werden (`DiffConfig`). Sonst verlieren wir File-History nach Umbenennungen
  → Hotspot & Ownership werden lügen. **Nicht vergessen.**

---

## 6. Quellen

### Papers
- [A Novel Approach for Estimating Truck Factors — Avelino et al., 2016 (arXiv)](https://arxiv.org/abs/1604.06766)
- [Mining Version Histories to Guide Software Changes — Zimmermann et al., 2004 (PDF)](https://thomas-zimmermann.com/publications/files/zimmermann-icse-2004.pdf)
- [A Retrospective on Mining Version Histories (2024)](https://www.computer.org/csdl/journal/ts/5555/01/10854513/23QQWOC5ZYc)
- [Detection of Logical Coupling Based on Product Release History — Gall et al., 1998 (PDF)](https://plg.uwaterloo.ca/~migod/846/papers/gall-coupling.pdf)
- [Use of Relative Code Churn Measures to Predict System Defect Density — Nagappan & Ball, 2005 (PDF)](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/icse05churn.pdf)
- [Don't Touch My Code! — Bird et al., 2011 (PDF)](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/bird2011dtm.pdf)
- [An Analysis of the Effect of Code Ownership on Software Quality — Microsoft Research](https://www.microsoft.com/en-us/research/wp-content/uploads/2016/02/ownership.pdf)
- [Does Code Decay? — Eick et al., 2001 (PDF)](https://wwwbroy.in.tum.de/lehre/vorlesungen/sw/SS2004/files/2001_Eick_Decay.pdf)
- [The Road Ahead for Mining Software Repositories — Hassan, 2008 (PDF)](https://research.cs.queensu.ca/home/ahmed/home/teaching/CISC880/F09/presentations/MSRTheRoadAhead_ICSM2008_Ahmed_Hassan.pdf)
- [A Survey and Taxonomy of Approaches for Mining Software Repositories — Kagdi, Collard, Maletic, 2007 (Wiley abstract)](https://onlinelibrary.wiley.com/doi/abs/10.1002/smr.344)
- [Knowledge Collaboration by Mining Software Repositories — Zimmermann, 2006 (PDF)](https://thomas-zimmermann.com/publications/files/zimmermann-kcsd-2006.pdf)
- [Quantifying and Mitigating Turnover-Induced Knowledge Loss — Rigby et al., 2016 (ACM)](https://dl.acm.org/doi/10.1145/2884781.2884851)
- [Bus Factor In Practice — Jabrayilzade et al., 2022 (arXiv)](https://arxiv.org/pdf/2202.01523)
- [Bus Factor Explorer — JetBrains, 2024 (arXiv)](https://arxiv.org/html/2403.08038v1)
- [Fast and Accurate Heuristics for Bus-Factor Estimation (2025, arXiv)](https://arxiv.org/html/2508.09828v1)
- [Code Ownership: Principles, Differences, and Associations with Software Quality (2024, arXiv)](https://arxiv.org/html/2408.12807v1)
- [Git-Truck: Hierarchy-Oriented Visualization — IEEE 2022 (PDF)](https://mircealungu.com/docs/assets/papers/22-Git-Truck.pdf)
- [A Degree-of-Knowledge Model to Capture Source Code Familiarity — Fritz et al., 2010 (PDF)](https://www.cs.ubc.ca/~fritz/papers/icse10_dok_web.pdf)
- [Degree-of-Knowledge: Modeling a Developer's Knowledge of Code — Fritz et al., 2014 (ACM)](https://doi.org/10.1145/2512207)
- [Do Time of Day and Developer Experience Affect Commit Bugginess? — Eyolfson et al., 2011 (PDF)](https://patricklam.ca/papers/11.msr.time-of-day.pdf)
- [Fractal Figures — D'Ambros, Lanza, Gall, 2005 (PDF)](https://www.inf.usi.ch/lanza/PUBS/P/DAmb2005b.pdf)
- [Socio-Technical Congruence — Cataldo, Herbsleb, Carley, 2008 (PDF)](https://herbsleb.org/web-pubs/pdfs/cataldo-socio-2008.pdf)
- [Mining Version Histories to Guide Software Changes — Zimmermann et al., TSE 2005 (DOI)](https://doi.org/10.1109/TSE.2005.72)
- [Predicting Risk of Software Changes — Mockus, Weiss, 2000 (PDF)](https://mockus.org/papers/bltj13.pdf)
- [A Large-Scale Empirical Study of Just-in-Time Quality Assurance — Kamei et al., 2013 (DOI)](https://doi.org/10.1109/TSE.2012.70)
- [When Do Changes Induce Fixes? — Śliwerski, Zimmermann, Zeller, 2005 (DOI)](https://doi.org/10.1145/1083142.1083147)
- [A Comparison of Three Algorithms for Computing Truck Factors — Ferreira et al., 2017 (DOI)](https://doi.org/10.1109/ICPC.2017.35)
- [What Do Large Commits Tell Us? — Hindle, German, Holt, 2008 (DOI)](https://doi.org/10.1145/1370750.1370773)

### Bücher
- [Your Code as a Crime Scene (2nd ed.) — Adam Tornhill, Pragmatic Bookshelf](https://pragprog.com/titles/atcrime2/your-code-as-a-crime-scene-second-edition/)

### Specs
- [Conventional Commits 1.0.0](https://www.conventionalcommits.org/)

### Tools
- [CodeScene — Behavioral Code Analysis](https://codescene.com/product/behavioral-code-analysis)
- [CodeScene Enterprise Docs](https://docs.enterprise.codescene.io/)
- [Code Maat (GitHub)](https://github.com/adamtornhill/code-maat)
- [git-of-theseus (GitHub)](https://github.com/erikbern/git-of-theseus)
- [hercules (src-d, GitHub)](https://github.com/src-d/hercules)
- [PyDriller (GitHub)](https://github.com/ishepard/pydriller)
- [Git-Truck (GitHub)](https://github.com/git-truck/git-truck)
- [GitStats (fork, GitHub)](https://github.com/dmitryn/GitStats)
- [gitinspector (GitHub)](https://github.com/ejwa/gitinspector)
- [git-fame (Ruby, GitHub)](https://github.com/oleander/git-fame-rb)
- [git-fame (Python, PyPI)](https://pypi.org/project/git-fame/)
- [onefetch (GitHub)](https://github.com/o2sh/onefetch)
- [git-sim (GitHub)](https://github.com/initialcommit-com/git-sim)
- [git-quick-stats (GitHub)](https://github.com/git-quick-stats/git-quick-stats)
- [GrimoireLab (CHAOSS)](https://chaoss.github.io/grimoirelab/)
- [git-ownership (MichaelMure, GitHub)](https://github.com/MichaelMure/git-ownership)
