# Messmethodik & Benchmark-Ergebnisse (Praktische Übung 1)

## 1. Messumgebung
- **Betriebssystem:** Fedora Linux (x86_64) — Docker läuft nativ direkt auf dem Linux-Kernel (keine VM / kein Hypervisor).
- **CPU (`lscpu -e`):** 16 logische Kerne (Hybrid-Architektur):
  - CPUs `0–5`: 6 P-Cores (bis 5,1 GHz)
  - CPUs `6–13`: 8 E-Cores (bis 4,4 GHz)
  - CPUs `14–15`: 2 LP-E-Cores (bis 2,5 GHz)
- **Ausgewählte Kerne:** Für alle Messungen wurden ausschließlich die homogenen **P-Cores** per `--cpuset-cpus` gepinnt, damit alle Threads auf identischen Kernen laufen und nicht zwischen P- und E-Cores migrieren:
  - $k = 1$: `--cpuset-cpus=0`
  - $k = 2$: `--cpuset-cpus=0,1`
  - $k = 4$: `--cpuset-cpus=0,1,2,3`
  - $k = 6$: `--cpuset-cpus=0,1,2,3,4,5`
- **Container:** Multi-Stage `Dockerfile` (Build mit `maven:3.9-eclipse-temurin-25`, Laufzeit mit `eclipse-temurin:25-jre`, Image-Größe 503 MB statt 791 MB).

## 2. JMH-Konfiguration (`Benchmarks.java`)
- **Modus:** `Mode.SingleShotTime` (ms/op) — jede Iteration führt genau einen vollständigen Aufruf aus.
- **Parameter:** `@Warmup(iterations = 2)`, `@Measurement(iterations = 5)`, `@Fork(1)`, `@Threads(1)` (die Varianten starten ihre Threads selbst über `Runtime.getRuntime().availableProcessors()`).
- **Feste Arbeitslasten:**
  - Perft (2b–2e): `perft start 6` (119 060 324 Zugfolgen)
  - Alpha-Beta-Suche (2f): `search start 8` (bester Zug `a2a4 (-88)`)
- **Speicher/GC (2e):** zusätzlich `-prof gc` für `gc.alloc.rate.norm` (Bytes/Aufruf) und `gc.count` (Summe über alle 5 Messaufrufe).
- **Reproduzierbarkeit:** Ergebnisse werden als CSV über `-v "$PWD/ergebnisse:/out:Z"` (das `:Z` ist auf Fedora wegen SELinux nötig) aus dem Container gespeichert.

### Verwendete Befehle
```bash
docker build -t vns-a1 .

for cpus in 0 0,1 0,1,2,3 0,1,2,3,4,5; do
    # 2b: Statisch vs. Dynamisch
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'perft(Sequentiell|Statisch|Dynamisch)' -rf csv -rff /out/2b-cpus-$cpus.csv

    # 2c & 2d: Kai (leaves) & Paula (counts[])
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'perft(Kai|Paula)' -rf csv -rff /out/2cd-cpus-$cpus.csv

    # 2e: Speicherallokation & GC
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'perft(Sequentiell|Dynamisch|Mem)' -prof gc -rf csv -rff /out/2e-cpus-$cpus.csv

    # 2f: Parallele Alpha-Beta-Suche
    docker run --rm --cpuset-cpus=$cpus -v "$PWD/ergebnisse:/out:Z" vns-a1 \
        jmh 'suche' -rf csv -rff /out/2f-cpus-$cpus.csv
done
```

---

## 3. Übersicht der Ergebnisse (Mittelwert ± 99,9 % Fehlerintervall & Speedup $T_{\text{seq}}/T_k$)

> **Definition Speedup:** $S(k) = T_{\text{seq}}(k=1) / T_k$ mit $T_{\text{seq}}(1) = 6\,853\text{ ms}$ (2b–2d), $6\,785\text{ ms}$ (2e mit `-prof gc`) bzw. $20\,995\text{ ms}$ (2f). Bei $k > 1$ läuft die sequentielle Baseline etwas langsamer (~8,3 s bzw. ~24–25 s) durch geringeren Single-Core-Turbo/Wärmeentwicklung.
>
> **Diagramme:** Alle einheitlichen Präsentations-Diagramme (Laufzeit + Speedup $T_{\text{seq}}/T_k$) liegen in `diagramme/` und lassen sich jederzeit per `python3 plot_benchmarks.py` neu erzeugen.

### Aufgabe 2b — Statisch vs. Dynamisch (`ergebnisse/2b-cpus-*.csv`)
| Variante | k=1 (ms) | k=2 (ms) | k=4 (ms) | k=6 (ms) | Speedup $T_{\text{seq}}/T_k$ (k=1 / 2 / 4 / 6) |
|---|---:|---:|---:|---:|---:|
| `perftSequentiell` | 6 853 ± 112 | 8 379 ± 138 | 8 413 ± 441 | 8 270 ± 502 | 1,00× / 0,82× / 0,81× / 0,83× |
| `perftStatisch` | 6 742 ± 33 | 4 617 ± 106 | 2 971 ± 100 | 1 965 ± 64 | 1,02× / 1,48× / 2,31× / **3,49×** |
| `perftDynamisch` | 7 036 ± 57 | 4 368 ± 93 | 2 269 ± 490 | 1 595 ± 560 | 0,97× / 1,57× / 3,02× / **4,30×** |

- **Thread-Laufzeiten bei $k=6$ (`System.nanoTime()`, aufgewärmt):**
  - Statisch: min **972 ms**, max **1 671 ms** → Spanne **699 ms (+71,9 %)** (ungleiche Teilbaumgrößen + 3 vs. 4 Züge pro Thread).
  - Dynamisch: min **999 ms**, max **1 198 ms** → Spanne **200 ms (+20,0 %)** (~71 % weniger Ungleichgewicht).

### Aufgabe 2c & 2d — Kai & Paula (`ergebnisse/2cd-cpus-*.csv`)
| Variante | k=1 (ms) | k=2 (ms) | k=4 (ms) | k=6 (ms) | Speedup $T_{\text{seq}}/T_k$ (k=1 / 2 / 4 / 6) | Korrekt? |
|---|---:|---:|---:|---:|---:|---|
| `perftKaiSynchronisiert` | 9 424 ± 321 | 11 312 ± 739 | 28 963 ± 717 | 20 388 ± 306 | 0,73× / 0,61× / 0,24× / **0,34×** | Ja (starke Lock Contention) |
| `perftKaiUnsynchronisiert` | 6 844 ± 42 | 4 768 ± 170 | 2 940 ± 184 | 2 942 ± 820 | 1,00× / 1,44× / 2,33× / **2,33×** | **Nein** (Data Race / Lost Updates) |
| `perftPaulaNormal` (`counts[i]`) | 6 698 ± 112 | 4 974 ± 107 | 2 403 ± 2 655 | 2 456 ± 444 | 1,02× / 1,38× / 2,85× / **2,79×** | Ja (False Sharing) |
| `perftPaulaAbstand16` (`counts[16*i]`) | 6 707 ± 91 | 4 398 ± 99 | 2 286 ± 206 | 1 652 ± 656 | 1,02× / 1,56× / 3,00× / **4,15×** | Ja (~33 % schneller bei $k=6$) |

### Aufgabe 2e — Speicher & GC (`ergebnisse/2e-cpus-*.csv`, `-prof gc`)
| Variante | k=1 (ms) | k=2 (ms) | k=4 (ms) | k=6 (ms) | Speedup $T_{\text{seq}}/T_k$ (k=1 / 2 / 4 / 6) | `gc.alloc.rate.norm` | `gc.count` (k=1 → k=6) |
|---|---:|---:|---:|---:|---:|---:|---:|
| `perftSequentiell` | 6 785 ± 131 | 8 267 ± 131 | 8 735 ± 331 | 8 364 ± 274 | 1,00× / 0,82× / 0,78× / 0,81× | **50 KB/op** | 0 → 0 |
| `perftDynamisch` | 6 595 ± 180 | 4 374 ± 46 | 2 250 ± 238 | 1 526 ± 64 | 1,03× / 1,55× / 3,02× / **4,44×** | **1,4 MB/op** | 0 → 1 |
| `perftMemCopyMoves` | 6 946 ± 229 | 4 804 ± 845 | 2 460 ± 143 | 1 617 ± 64 | 0,98× / 1,41× / 2,76× / **4,20×** | **5,28 GB/op** | 195 → 50 |
| `perftMemCopyBoard` | 17 858 ± 126 | 10 438 ± 306 | 5 055 ± 194 | 3 721 ± 99 | 0,38× / 0,65× / 1,34× / **1,82×** | **75,5 GB/op** | 2 777 → 316 |

### Aufgabe 2f — Parallele Alpha-Beta-Suche (`ergebnisse/2f-cpus-*.csv`, `start 8`)
| Variante | k=1 (ms) | k=2 (ms) | k=4 (ms) | k=6 (ms) | Speedup $T_{\text{seq}}/T_k$ (k=1 / 2 / 4 / 6) | `Search.nodes` (Faktor) |
|---|---:|---:|---:|---:|---:|---:|
| `sucheSequentiell` | 20 995 ± 749 | 24 070 ± 692 | 24 054 ± 567 | 25 157 ± 435 | 1,00× / 0,87× / 0,87× / 0,83× | **51 348 158** (1,00×) |
| `sucheParallelErsterZug` | 32 494 ± 1 111 | 21 311 ± 308 | 13 638 ± 141 | 10 295 ± 234 | 0,65× / 0,99× / 1,54× / **2,04×** | **78 840 106** (1,54×) |
| `sucheParallelOhneGrenze` | 50 449 ± 1 440 | 28 671 ± 264 | 15 863 ± 401 | 10 357 ± 269 | 0,42× / 0,73× / 1,32× / **2,03×** | **124 341 191** (2,42×) |