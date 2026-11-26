# Phase 8: Messung des Readers

Ergebnis, Messaufbau und Entscheidung D3 stehen in `PLAN-PRD.md` (§5, Phase 8). Dieses Verzeichnis enthält die Programme und die Rohdaten der Messung vom 2026-11-26.

- `Bench.java`: Messprogramm (Modi `jgit`, `jgit-blame` mit dem PoC-Reader, `jgit-par`, `gitlog`, `gitlog-par`, `gitlog-wq`, `gitlog-drain`, `loc`). Kein Teil des Produkts.
- `run.py`: startet je Lauf eine frische JVM, misst Wanduhrzeit und Heap aus dem GC-Log, hängt eine Zeile an `results.csv`. Umgebungsvariable `BENCH_TIMEOUT` (Sekunden) beendet einen Lauf nach Ablauf.
- `matrix_checkstyle.sh`, `matrix_beam.sh`: die Messreihen, nacheinander ausgeführt.
- `results.csv`: alle gewerteten Läufe. Nicht enthalten sind der Funktionstest vor der Messung, die drei fehlgeschlagenen `loc`-Läufe auf Beam (Gitlink, danach behoben) und die Diagnoseläufe zur Chunk-Verteilung (`gitlog-wq`).

**Wiederholen:** `./gradlew shadowJar` im Projekt, dann `javac -cp build/libs/gitlens-0.1.0-SNAPSHOT-all.jar Bench.java` und `python run.py <name> <repo> <modus> <läufe> [-D…]`. Der Pfad zum JAR steht in `run.py`. Die Repos waren Checkstyle @ `7092d5fe55` und apache/beam @ `f168ee3f6de` (Clone ohne Checkout).

**Grenzen:** Ein Rechner (Notebook, 15-W-CPU), warme Dateicaches, 2 bis 3 Läufe je Variante, Blame nur auf Checkstyle (2 Läufe). Die Ursache des Plateaus bei paralleler Ausführung auf Beam ist nicht untersucht.
