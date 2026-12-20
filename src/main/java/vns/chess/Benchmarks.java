package vns.chess;

import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Messungen mit JMH (Java Microbenchmark Harness), hier für die vorgegebenen sequentiellen Versionen.
 * Ergänzen Sie für jede Ihrer Varianten eine Methode mit {@code @Benchmark}.
 *
 * <p>Aufruf: {@code java -jar target/a1.jar jmh [Regex] [Optionen]}, z. B.
 * {@code jmh perft -p perftTiefe=5} (nur Methoden, deren Name "perft" enthält, mit Tiefe 5) oder
 * {@code jmh -prof gc} (zusätzlich angelegte Bytes pro Aufruf und Zahl der Speicherbereinigungen).
 * Optionen auf der Kommandozeile überschreiben die Annotationen, z. B. {@code -wi 0 -i 1} zum Ausprobieren.
 *
 * <p>Regeln:
 * <ul>
 *   <li>Jede Methode gibt ihr Ergebnis zurück. Sonst darf der JIT-Compiler die Rechnung weglassen.
 *   <li>Ihre Varianten verwenden so viele Threads, wie die JVM CPUs sieht
 *       ({@code Runtime.getRuntime().availableProcessors()}). Die Zahl der CPUs legen Sie mit
 *       {@code docker run --cpuset-cpus=…} fest; {@code @Threads} bleibt auf der Voreinstellung 1,
 *       denn Ihre Variante startet ihre Threads selbst.
 *   <li>Jeder Aufruf beginnt von vorn: neues {@code Board}, gemeinsame Zähler zurückgesetzt, und ein
 *       {@code ExecutorService} wird am Ende des Aufrufs geschlossen (try-with-resources). Ein Thread,
 *       der weiterläuft, hält die Messung auf.
 *   <li>Keine Assertions in den Benchmarks: Ob eine Variante richtig rechnet, prüfen die JUnit-Tests.
 * </ul>
 *
 * <p>{@code SingleShotTime}: Jede Iteration ruft die Methode genau einmal auf. JMH startet für jede
 * Methode eine neue JVM ({@code @Fork}), wärmt mit {@code @Warmup} Aufrufen auf und misst dann
 * {@code @Measurement} Aufrufe. Ausgegeben werden Mittelwert und Fehlerintervall (99,9 %).
 * Zähler wie {@code gc.count} (bei {@code -prof gc}) summiert JMH dagegen über alle Messaufrufe;
 * für den Wert pro Aufruf teilen Sie durch {@code Cnt}.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.SingleShotTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
@Warmup(iterations = 2)
@Measurement(iterations = 5)
@Fork(1)
public class Benchmarks {
    /** Name aus positions.txt oder FEN; auf der Kommandozeile z. B. {@code -p stellung=kiwipete}. */
    @Param("start")
    public String stellung;

    /** Tiefe für Perft; auf der Kommandozeile z. B. {@code -p perftTiefe=5}. */
    @Param("6")
    public int perftTiefe;

    /** Tiefe für die Suche; auf der Kommandozeile z. B. {@code -p suchTiefe=7}. */
    @Param("8")
    public int suchTiefe;

    @Benchmark
    public long perftSequentiell() {

        return Perft.perft(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public Search.Result sucheSequentiell() {

        return Search.bestMove(Positions.board(stellung), suchTiefe);
    }

    @Benchmark
    public long perftStatisch(){
        Perft.statistic = false;
        return Perft.staticConcurrentPerftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftDynamisch(){
        Perft.statistic = false;
        return Perft.dynamicConcurrentPerftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftKaiUnsynchronisiert() {
        return KaiPerft.KaiPerftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftKaiSynchronisiert() {
        return KaiPerft.synchronisedKaiPerftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftPaulaNormal() {
        return PaulaPerft.perftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftPaulaAbstand16() {
        return PaulaPerft.perftStarter16(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftMemCopyBoard() {
        return MemPerft.copyBoardPerftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public long perftMemCopyMoves() {
        return MemPerft.copyMovesPerftStarter(Positions.board(stellung), perftTiefe);
    }

    @Benchmark
    public Search.Result sucheParallelOhneGrenze() {
        return Search.bestMoveParallelNoBound(Positions.board(stellung), suchTiefe);
    }

    @Benchmark
    public Search.Result sucheParallelErsterZug() {
        return Search.bestMoveParallelFirstMove(Positions.board(stellung), suchTiefe);
    }
}
