## Aufgabe 2b
Per-Thread Runtimes(`perft start 6`, 6 P-cores, warmed up)
| Thread | Static (`ms`) | Dynamic (`ms`) |
| --- | ---: | ---: |
| Thread 0 / 1 | 971.8 | 1,088.1 |
| Thread 1 / 2 | 981.0 | 1,087.1 |
| Thread 2 / 3 | 1,459.7 | 1,052.4 |
| Thread 3 / 4 | 1,670.8 | 998.8 |
| Thread 4 / 5 | 1,269.8 | 1,075.4 |
| Thread 5 / 6 | 1,346.5 | 1,198.3 |
| Spread (max − min) | 699.0 ms (+71.9%) | 199.6 ms (+20.0%) |

note: 
static splits 20 moves into k blocks
dynamic 1 task per root move to a fixed thread pool, when thread finish it starts the next move from the queue

why different?
opening moves not equal, some openings generate more moves than others like center pawns -> more work. unlike edge moves

20 moves and 6 threads cannot be dieded equally between threads, some have 4 some have 3

dynamic fixes it etc etc

```
docker build -t vns-a1 .

# Task 2b: per-thread System.nanoTime() output for static vs. dynamic (e.g. k=4 and k=6)
docker run --rm --cpuset-cpus=0,1,2,3 vns-a1 perft-stats start 6
docker run --rm --cpuset-cpus=0,1,2,3,4,5 vns-a1 perft-stats start 6
```

## Aufgabe 2f 
F: Warum besucht die parallele Suche mehr Stellungen?

A: bei der Sequentielle suche, `alpha` steigt monotone für jede gesuchte  moves 0,1,2...... spätere moves 

in `bestMoveParallelNoBound` starten alle Züge gleichzeitig mit `alpha = -INFINITY`. kein zug kennt die Grenze der anderen, daher entfällt das Pruning zwischen den Wurzelzügen
In `bestMoveParallelFirstMove` liefert der erste Zug zwar eine Startgrenze `alpha0` für die übrigen Züge, aber wenn einer der parallelen Züge einen noch besseren Wert findet, sehen die anderen laufenden Tasks diese engere Grenze nicht.

Schranken-Falle (> statt >=): Ein geprunter Zug liefert scheinbar alpha0 zurück, kann aber schlechter sein, daher darf bestMove nur bei strikt score > bestScore aktualisiert werden.

Ergebnis (search start 8):
Bei 𝑘=1
sind beide parallelen Varianten wegen des Search Overheads langsamer als sequentiell (50,4s / 32,5s vs. 21,0 s). 

Bei 𝑘=2, 4 ist ErsterZug dank alpha0 klar schneller

bei 𝑘=6 holen beide auf (~10,3 s, Speedup ~2×), weil das sequentielle Warten auf Zug 0 (Amdahls Gesetz) den Pruning-Vorteil wieder ausgleicht

| Variante | k=1 | k=2 | k=4 | k=6 | Speedup (k=6 vs. seq k=1) |
| --- | ---: | ---: | ---: | ---: | ---: |
| `sucheSequentiell` | 20 995 ± 749 ms | 24 070 ± 692 ms | 24 054 ± 567 ms | 25 157 ± 435 ms | 1,00× |
| `sucheParallelOhneGrenze` | 50 449 ± 1 440 ms | 28 671 ± 264 ms | 15 863 ± 401 ms | 10 357 ± 269 ms | 2,03× |
| `sucheParallelErsterZug` | 32 494 ± 1 111 ms | 21 311 ± 308 ms | 13 638 ± 141 ms | 10 295 ± 234 ms | 2,04× |

### Search.nodes

| Variant | `Search.nodes` | Factor vs. Sequential | JMH Runtime at k=1k=1k=1 (Factor) |
| --- | ---: | ---: | ---: |
| `bestMove` (Sequential) | 51,348,158 | 1.00× | 20,995 ms (1.00×) |
| `bestMoveParallelFirstMove` | 78,840,106 | 1.54× | 32,494 ms (1.55×) |
| `bestMoveParallelNoBound` | 124,341,191 | 2.42× | 50,449 ms (2.40×) |

```
docker build -t vns-a1 .

# Task 2f: visited node counts for start 8 (deterministic, same for any k)
docker run --rm --cpuset-cpus=0,1,2,3,4,5 vns-a1 search-nodes start 8

```