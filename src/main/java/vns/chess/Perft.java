package vns.chess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Perft („performance test“) zählt alle Zugfolgen der Länge depth ab einer Stellung.
 * Für viele Stellungen sind die Werte bekannt (siehe positions.txt), so lässt sich der
 * Zuggenerator prüfen. Perft ist auch ein gutes Maß dafür, wie schnell Züge erzeugt werden.
 */
public final class Perft {
    /** Eine Zugliste pro Tiefe, damit beim Zählen kein Speicher angelegt wird. */
    private static final int[][] moveLists = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];

    public static boolean statistic = false;

    private record TaskResult(long count, String thread, long ns) {}

    private Perft() {}


    /**  -------------------------------Sequentieller Teil--------------------------------------------*/

    public static long perft(Board board, int depth) {
        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        return perft(board, depth, 0);
    }

    private static long perft(Board board, int depth, int ply) {
        if (depth == 0) return 1;
        int[] moves = moveLists[ply]; // moves zeigt die Züge an der Stelle ply
        int n = MoveGenerator.generateLegal(board, moves); //hier wird moveLists befüllt, indem moves übergeben wird
        long count = 0;
        for (int i = 0; i < n; i++) { // Alle legalen Züge n "vertiefen"
            board.makeMove(moves[i]); // i-ter Move wird ausgeführt
            count += perft(board, depth - 1, ply + 1); // Es wird mit diesem "neuen" bzw. veränderten Board die Funktion erneut aufgerufen, Funktion gibt zurück wie viele Moves jetzt gemacht werden können
            board.undoMove(); // move wird rückgängig gemacht
        }
        return count;
    }

    /** Wie perft, gibt aber die Anzahl für jeden Zug der Ausgangsstellung einzeln aus. */
    public static long divide(Board board, int depth) {
        if (depth < 1 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        long total = 0;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            long count = perft(board, depth - 1);
            board.undoMove();
            System.out.printf("%-6s %d%n", Move.toUci(moves[i]), count);
            total += count;
        }
        return total;
    }


    /**---------------------------------Nebenläufiger Teil--------------------------------------------*/

    /**statische Verteilung der Arbeit**/
    public static long staticConcurrentPerftStarter(Board board, int depth) {

        int threadsCount = Runtime.getRuntime().availableProcessors();
        if (statistic) {
            System.out.println("-------Start: static-------");
            System.out.println("Processors: " + threadsCount);
        }

        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        if (depth == 0) return 1;

        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);

        Thread[] threads = new Thread[threadsCount];
        long[] count = new long[threadsCount];
        Board[] boards = new Board[n];

        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            boards[i] = board.copy();
            board.undoMove();
        }

        for (int i = 0; i < threadsCount; i++) {
            int ii = i;
            int von = i * n / threadsCount; int bis = (i+1) * n / threadsCount;

            int[][] moveLists = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];
            threads[i] = new Thread(() -> {

                long start = System.nanoTime();

                long summe = 0;
                for (int y = von; y < bis; y++) {
                    summe += concurrentPerft(boards[y], depth-1, 1, moveLists);
                }
                count[ii] = summe;

                long end = System.nanoTime() - start;
                if (statistic)
                    System.out.println("Thread " + ii + ": " + end + "ns");
            });
            threads[i].start();
        }

        for (Thread th : threads) {
            try {
                th.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        }

        long gesamt = 0;
        for (long a : count) gesamt += a;

        if (statistic)
            System.out.println("-------------End: static-------------");

        return gesamt;
    }

    /**dynamische Verteilung der Arbeit*/
    public static long dynamicConcurrentPerftStarter(Board board, int depth) {
        if (statistic)
            System.out.println("-------------Start: dynamic-------------");

        int threadsCount = Runtime.getRuntime().availableProcessors();
        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        if (depth == 0) return 1;

        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);

        Board[] boards = new Board[n];

        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            boards[i] = board.copy();
            board.undoMove();
        }

        ExecutorService pool = Executors.newFixedThreadPool(threadsCount);
        try {
            List<Future<TaskResult>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int ii = i;
                int[][] localMoveLists = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];

                futures.add(pool.submit(() -> {
                    long start = System.nanoTime();

                    long result = concurrentPerft(boards[ii], depth-1,1, localMoveLists);

                    long end = System.nanoTime() - start;
                    //if (statistic)
                    //    System.out.println("Zug " + ii + ": " + end + "ns");
                    return new TaskResult(result, Thread.currentThread().getName(), end);
                }));
            }

            Map<String, Long> threadTime = new HashMap<>();
            long gesamt = 0;
            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                gesamt += r.count;
                threadTime.merge(r.thread, r.ns, Long::sum);
            }

            if (statistic)
                for (Map.Entry<String, Long> e : threadTime.entrySet()) {
                    System.out.println(e.getKey() + ": " + e.getValue() + "ns");
                }

            return gesamt;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        } finally {
            if (statistic)
                System.out.println("-------------End: dynamic-------------");
            pool.shutdown();
        }
    }


    private static long concurrentPerft(Board board, int depth, int ply, int[][] localMoveLists) {
        if (depth == 0) return 1;
        int[] moves = localMoveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        long count = 0;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            count += concurrentPerft(board, depth - 1, ply + 1, localMoveLists);
            board.undoMove();
        }
        return count;
    }

}