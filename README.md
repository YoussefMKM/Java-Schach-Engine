# Parallele Schachsuche (Java)

Teamprojekt im Modul **Verteilte und nebenläufige Systeme (WS 2026/27)** an der **RPTU Kaiserslautern**.

> *Hinweis:* Das Projekt wurde ursprünglich in der GitLab-Instanz der Universität entwickelt und hier als abgeschlossener Stand veröffentlicht, daher enthält dieses Repository nur einen Commit.

Ausgangspunkt ist eine sequentielle Schach-Engine im Paket `vns.chess` (Java 21+, Maven). Ziel war es, eine reproduzierbare Docker-Messumgebung aufzusetzen, die rechenintensiven Verfahren **Perft** und **Alpha-Beta-Suche** ohne nebenläufige Hilfsstrukturen (`AtomicLong`, `LongAdder`, parallele Streams, `ForkJoinPool`) korrekt zu parallelisieren und die Effekte von Arbeitsverteilung, Synchronisation, Cache-Kohärenz, Speicherallokation und Suchgrenzen mit **JMH** zu messen.

## Inhalt

- [Parallele Schachsuche (Java)](#parallele-schachsuche-java)
  - [Inhalt](#inhalt)
  - [Überblick \& Referenzwerte](#überblick--referenzwerte)
  - [Schnellstart \& Befehle](#schnellstart--befehle)
    - [Lokal mit Maven](#lokal-mit-maven)
    - [Mit Docker](#mit-docker)
    - [Weitere CLI-Befehle (`Main.java`)](#weitere-cli-befehle-mainjava)
    - [Benchmarks reproduzieren](#benchmarks-reproduzieren)
  - [Klassenübersicht](#klassenübersicht)
  - [Docker-Setup \& Messumgebung](#docker-setup--messumgebung)
    - [Multi-Stage-Dockerfile](#multi-stage-dockerfile)
    - [`--cpus=2` vs. `--cpuset-cpus=0,1`](#--cpus2-vs---cpuset-cpus01)
    - [Hardware \& Kernauswahl](#hardware--kernauswahl)
  - [JMH-Messmethodik](#jmh-messmethodik)
  - [Parallelisierung von Perft \& Alpha-Beta-Suche](#parallelisierung-von-perft--alpha-beta-suche)
    - [Geteilter Zustand \& JUnit-Tests](#geteilter-zustand--junit-tests)
    - [Statische vs. dynamische Arbeitsverteilung](#statische-vs-dynamische-arbeitsverteilung)
    - [Gemeinsamer Zähler: Data Race \& Lock Contention](#gemeinsamer-zähler-data-race--lock-contention)
    - [Array-Zähler \& False Sharing](#array-zähler--false-sharing)
    - [Speicherallokation \& Garbage Collection](#speicherallokation--garbage-collection)
    - [Parallele Alpha-Beta-Suche](#parallele-alpha-beta-suche)
  - [Zentrale Erkenntnisse](#zentrale-erkenntnisse)
  - [Projektstruktur](#projektstruktur)

---

## Überblick & Referenzwerte

Als Korrektheitsreferenz für den Zuggenerator dient `Perft` (bekannte Knotenzahlen aus `src/main/resources/positions.txt`):

| Stellung | $d = 1$ | $d = 2$ | $d = 3$ | $d = 4$ | $d = 5$ | $d = 6$ |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Grundstellung (`start`) | 20 | 400 | 8 902 | 197 281 | 4 865 609 | 119 060 324 |
| Kiwipete (`kiwipete`) | 48 | 2 039 | 97 862 | 4 085 603 | 193 690 690 | – |

---

## Schnellstart & Befehle

### Lokal mit Maven

```sh
mvn -q package                            # bauen inkl. JUnit-Tests
java -jar target/a1.jar perft start 5     # 4 865 609 Zugfolgen
java -jar target/a1.jar divide start 5    # Perft getrennt nach jedem Wurzelzug
java -jar target/a1.jar search start 7    # bester Zug mit Alpha-Beta-Suche
```

### Mit Docker

```sh
docker build -t vns-a1 .
docker run --rm vns-a1 perft start 5
docker run --rm --cpuset-cpus=0,1 vns-a1 cpus
```

### Weitere CLI-Befehle (`Main.java`)

| Befehl | Beschreibung |
| --- | --- |
| `perft <Stellung> <Tiefe>` | Zählt alle legalen Zugfolgen der Länge `<Tiefe>`. |
| `divide <Stellung> <Tiefe>` | Wie `perft`, getrennt pro Wurzelzug. |
| `search <Stellung> <Tiefe>` | Bestimmt den besten Zug per Alpha-Beta-Suche. |
| `cpus` | Gibt `Runtime.getRuntime().availableProcessors()` aus. |
| `perft-stats <Stellung> <Tiefe>` | Thread-Laufzeiten (`System.nanoTime()`) für statisches vs. dynamisches Perft. |
| `search-nodes <Stellung> <Tiefe>` | Vergleicht besuchte Stellungen (`Search.nodes`) aller Suchvarianten. |
| `jmh [JMH-Optionen]` | Startet JMH (z. B. `jmh -l`, `jmh -prof gc`, `jmh -p perftTiefe=5`). |

`<Stellung>` ist ein Name aus `positions.txt` (z. B. `start`, `kiwipete`) oder eine FEN in Anführungszeichen.

### Benchmarks reproduzieren

```sh
mkdir -p ergebnisse
for cpus in 0 0,1 0,1,2,3 0,1,2,3,4,5; do
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'perft(Sequentiell|Statisch|Dynamisch)' -rf csv -rff /out/2b-cpus-$cpus.csv
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'perft(Kai|Paula)' -rf csv -rff /out/2cd-cpus-$cpus.csv
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'perft(Sequentiell|Dynamisch|Mem)' -prof gc -rf csv -rff /out/2e-cpus-$cpus.csv
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'suche' -rf csv -rff /out/2f-cpus-$cpus.csv
done
```

*(Das Flag `:Z` ist auf Fedora wegen SELinux erforderlich.)*

---

## Klassenübersicht

| Klasse | Inhalt |
| --- | --- |
| `Board` | Spielstellung, `makeMove`, `undoMove`, `copy`, FEN-Ein-/Ausgabe |
| `Move`, `Piece` | Züge und Figuren als `int` |
| `MoveGenerator` | Legale Züge und angegriffene Felder |
| `Perft` | Sequentielles, statisch und dynamisch paralleles Perft |
| `KaiPerft` | Gemeinsamer Zähler `static long leaves` (unsynchronisiert & `synchronized`) |
| `PaulaPerft` | Gemeinsames `long[] counts` (`counts[i]` & `counts[16 * i]`) |
| `MemPerft` | Speichervarianten (`copyBoardPerftStarter`, `copyMovesPerftStarter`) |
| `Search`, `Evaluation` | Sequentielle und parallele Alpha-Beta-Suche sowie Stellungsbewertung |
| `Positions` | Lädt Stellungen und Referenzwerte aus `src/main/resources/positions.txt` |
| `Benchmarks` | JMH-Messdefinitionen |
| `Main` | Kommandozeilen-Einstiegspunkt |

---

## Docker-Setup & Messumgebung

### Multi-Stage-Dockerfile

- **Stage 1 (`maven:3.9-eclipse-temurin-25`)**: Kopiert zuerst nur `pom.xml` und lädt Abhängigkeiten (`dependency:go-offline`) fürs Docker-Caching, danach den Quellcode und baut `a1.jar`.
- **Stage 2 (`eclipse-temurin:25-jre`)**: Übernimmt ausschließlich `a1.jar` in ein reines JRE-Image. `ENTRYPOINT ["java", "-jar", "/app/a1.jar"]` macht den Container direkt als CLI nutzbar.

![Single-Stage vs. Multi-Stage Docker-Image](diagramme/docker_vergleich.png)

### `--cpus=2` vs. `--cpuset-cpus=0,1`

Beide melden in der JVM `availableProcessors() == 2`, verhalten sich beim Scheduling aber unterschiedlich:

- **`--cpus=2`**: Vergibt nur ein Rechenzeit-Kontingent (z. B. 200 ms CPU-Zeit pro 100 ms Echtzeit). Das OS darf Threads frei verschieben, auf Hybrid-CPUs also auch auf langsamere Kerne.
- **`--cpuset-cpus=0,1`**: Bindet den Container fest an die physischen Kerne `0` und `1`, ohne Drosselung oder Kernmigration (vermeidet kalte L1-/L2-Caches).

### Hardware & Kernauswahl

Messungen liefen nativ auf Fedora Linux (`x86_64`, ohne VM/Hypervisor). Für konsistente Ergebnisse wurden ausschließlich die homogenen **P-Cores** per `--cpuset-cpus` gepinnt (`0`, `0,1`, `0,1,2,3`, `0,1,2,3,4,5`).

![Hybrid-CPU-Architektur und ausgewählte P-Cores](diagramme/hybrid_cpu.png)

---

## JMH-Messmethodik

- **Modus & Parameter:** `Mode.SingleShotTime` (`ms/op`), `@Warmup(2)`, `@Measurement(5)`, `@Fork(1)`, `@Threads(1)` (Threads werden intern über `availableProcessors()` erzeugt)
- **Auswertung:** Mittelwert ± 99,9 %-Konfidenzintervall, Speedup $S(k) = T_{\text{seq}}(k=1) / T_k$
- **Arbeitslasten:** `perft start 6` (119 060 324 Zugfolgen) bzw. `search start 8` (`a2a4`, Wert `-88`), Speicher/GC zusätzlich mit `-prof gc`

> **Hinweis zur Baseline:** Ab $k \ge 2$ läuft $T_{\text{seq}}$ etwas langsamer als bei $k = 1$, weil die JVM automatisch von SerialGC ($k=1$) auf G1GC ($k \ge 2$) wechselt (sowie geringerer Single-Core-Turbo/Wärme). Der Speedup bezieht sich daher einheitlich auf $T_{\text{seq}}(k=1)$.

---

## Parallelisierung von Perft & Alpha-Beta-Suche

### Geteilter Zustand & JUnit-Tests

In der sequentiellen Vorlage gab es zwei Quellen für geteilten, veränderlichen Zustand:
1. **`Board`**: Wird über `makeMove`/`undoMove` verändert. Greifen mehrere Threads gleichzeitig zu, wird die Stellung verfälscht.
2. **`static moveLists` in `Perft`**: Ist klassenweit geteilt, sodass sich parallele Rekursionen gegenseitig die Zuglisten überschreiben.

Deshalb erhält jede Task eine eigene `Board`-Kopie und lokale Zuglisten. In `PerftTest.java` sind alle Varianten in einer `Map` registriert und werden gegen `positions.txt` sowie auf Unverändertheit des übergebenen `Board` getestet.

---

### Statische vs. dynamische Arbeitsverteilung

- **Statisch:** Die 20 Wurzelzüge werden vorab in `k` Blöcke aufgeteilt (ein Thread pro Block).
- **Dynamisch:** Ein fester Thread-Pool mit `k` Threads arbeitet eine Task pro Wurzelzug ab; Teilergebnisse kommen über `Future` zurück.

Da die Teilbäume stark variieren (`b1a3`: ~4,86 Mio. vs. `e2e3`: ~9,73 Mio. Zugfolgen) und 20 Züge nicht glatt durch 6 teilbar sind, entsteht bei statischer Verteilung eine große Laufzeitspanne. Dynamische Verteilung reduziert dieses Ungleichgewicht um rund **71 %**.

![Thread-Laufzeiten bei k=6 (statisch vs. dynamisch)](diagramme/thread_zeiten.png)

![Statische vs. dynamische Arbeitsverteilung bei perft start 6](diagramme/statisch_dynamisch.png)

---

### Gemeinsamer Zähler: Data Race & Lock Contention

Statt Rückgabewerte über `Future` zu sammeln, erhöhen alle Tasks in `KaiPerft` im Basisfall gemeinsam `static long leaves`, einmal unsynchronisiert und einmal über `synchronized`:

- **Unsynchronisiert:** Zählt bei größeren Tiefen massiv falsch (bei `perft start 5` mit 14 Threads ca. **70 % Verlust** durch Lost Updates) und stagniert wegen Cache-Zeilen-Transfers.
- **Synchronisiert:** Zählt korrekt, ist aber schon ab $k = 1$ langsamer als sequentiell und bricht durch Lock Contention mit mehr Kernen weiter ein.

![Gemeinsamer Zähler: Lock Contention vs. Data Race](diagramme/gemeinsamer_zaehler.png)

---

### Array-Zähler & False Sharing

In `PaulaPerft` schreibt jede Task `i` in ihren eigenen Eintrag von `long[] counts`, der am Ende aufsummiert wird. Das hat zwar **kein Data Race**, aber:

- **`counts[i]`**: 8 `long`-Werte teilen sich eine 64-Byte-Cache-Zeile; parallele Schreibzugriffe invalidieren sich gegenseitig (**False Sharing**). Das große Fehlerintervall bei $k = 4$ entsteht je nachdem, welche Tasks zufällig zeitgleich auf derselben Zeile liegen.
- **`counts[16 * i]`**: 128 Byte Abstand legt jeden Eintrag in eine eigene Cache-Zeile und erreicht fast wieder das Niveau von `perftDynamisch` (~33 % schneller bei $k = 6$).

![Array-Zähler und False Sharing](diagramme/array_zaehler_false_sharing.png)

---

### Speicherallokation & Garbage Collection

Vergleich von `undoMove` (`perftDynamisch`) mit `MemPerft` (`copyMoves` / `copyBoard`) unter `-prof gc`:

- **Neue Zugliste (`copyMoves`):** Trotz **5,28 GB/op** kaum langsamer als `perftDynamisch`, da junge, kurzlebige Objekte in Java (TLAB) sehr günstig anzulegen sind.
- **Brett kopieren (`copyBoard`):** Mit **75,5 GB/op** und tausenden GC-Läufen schon bei $k = 1$ rund **2,7× langsamer** als die Basisversion.

![Speicherallokation und Garbage Collection](diagramme/speicher_gc.png)

---

### Parallele Alpha-Beta-Suche

In `Search.java` wurden zwei Varianten für `bestMove` umgesetzt (jeweils mit eigenem `Board`, eigenen Zuglisten und lokalem Knotenzähler):

1. **Ohne Grenze (`bestMoveParallelNoBound`)**: Alle Wurzelzüge starten sofort parallel mit `alpha = -INFINITY`. Dadurch gibt es kein Pruning zwischen den Wurzelzügen.
2. **Erster Zug zuerst (`bestMoveParallelFirstMove`)**: Sucht nach `orderMoves` den ersten Zug sequentiell für die Startgrenze `alpha0`, dann die übrigen parallel mit `alpha0`.

> **Schranken-Falle (`>` statt `>=`):** Ein beschnittener Zug liefert nur eine obere Schranke (kann also schlechter sein als `alpha0`). `bestMove` darf daher nur bei strikt `score > bestScore` aktualisiert werden.

In der sequentiellen Suche steigt `alpha` monoton von Zug zu Zug. Parallel fehlt dieser Informationsfluss, sodass deutlich mehr Stellungen besucht werden. Bei $k = 6$ ziehen beide Varianten auf ca. **10,3 s (~2× Speedup)** gleich, da das sequentielle Warten auf Zug 0 (**Amdahls Gesetz**) den Pruning-Vorteil wieder ausgleicht.

![Parallele Alpha-Beta-Suche: Laufzeit und Speedup](diagramme/alphabeta_suche.png)

![Besuchte Stellungen bei search start 8](diagramme/besuchte_stellungen.png)

---

## Zentrale Erkenntnisse

1. **Kein geteilter Zustand:** Eigene Kopien pro Task mit Rückgabe über `Future` sind korrekt und am schnellsten (~**4,3×** Speedup bei $k = 6$).
2. **Dynamische Verteilung lohnt sich:** Ungleiche Teilbäume werden besser ausgeglichen (**4,30×** vs. **3,49×** bei $k = 6$).
3. **Geteilte Schreibzugriffe vermeiden:** Ohne Lock entstehen Data Races, mit Lock dominiert Contention, und selbst benachbarte Array-Einträge bremsen durch False Sharing.
4. **Allokation gezielt betrachten:** Neue Zuglisten sind in Java überraschend billig; ständiges Kopieren des gesamten Bretts überlastet jedoch den GC.
5. **Suchalgorithmen skalieren begrenzt:** Fehlendes Pruning erhöht die Knotenanzahl deutlich und bremst zusammen mit Amdahls Gesetz den Speedup auf ca. **2×**.

---

## Projektstruktur

- `src/main/java/vns/chess/`: Schach-Engine, parallele Varianten, CLI und JMH-Benchmarks
- `src/main/resources/positions.txt`: Teststellungen und Referenzwerte
- `src/test/java/vns/chess/`: JUnit-Tests (`FenTest`, `PerftTest`, `SearchTest`)
- `diagramme/`: Eingebettete Benchmark- und Architektur-Diagramme (PNG)
- `ergebnisse/`: Rohdaten der JMH-Läufe als CSV
- `Dockerfile`, `pom.xml`: Multi-Stage-Docker-Build und Maven-Konfiguration
- `Messemethodik.md`: Tabellarische Gesamtübersicht aller JMH-Messwerte
- `Aufgabe_1_Antworte.md`, `Aufgabe_2_Antworte.md`: Arbeitsnotizen
