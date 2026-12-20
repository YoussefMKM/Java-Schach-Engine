package vns.chess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class KaiPerft {

    private static boolean statistic = false;

    private record TaskResult(String thread, long ns) {}

    static long leaves;


    /**-------------------------------Unsynchronisierter Part--------------------------------------*/

    public static long KaiPerftStarter(Board board, int depth) {

        if (statistic)
            System.out.println("-------------Start: dynamic-------------");

        leaves = 0;

        int threadsCount = Runtime.getRuntime().availableProcessors();
        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        if (depth == 0) {
            leaves++;
            return leaves;
        }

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

                    concurrentPerft(boards[ii], depth-1,1, localMoveLists);

                    long end = System.nanoTime() - start;

                    return new TaskResult(Thread.currentThread().getName(), end);
                }));
            }

            Map<String, Long> threadTime = new HashMap<>();
            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                threadTime.merge(r.thread, r.ns, Long::sum);
            }

            if (statistic)
                for (Map.Entry<String, Long> e : threadTime.entrySet()) {
                    System.out.println(e.getKey() + ": " + e.getValue() + "ns");
                }

            return leaves;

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

    private static void concurrentPerft(Board board, int depth, int ply, int[][] localMoveLists) {
        if (depth == 0) {
            leaves++;
            return;
        }
        int[] moves = localMoveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            concurrentPerft(board, depth - 1, ply + 1, localMoveLists);
            board.undoMove();
        }
    }

    /**-------------------------------------Synchronisierter Part------------------------------------------*/


    public static long synchronisedKaiPerftStarter(Board board, int depth) {

        if (statistic)
            System.out.println("-------------Start: dynamic-------------");

        leaves = 0;

        int threadsCount = Runtime.getRuntime().availableProcessors();
        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        if (depth == 0) {
            erhoehe();
            return leaves;
        }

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

                    synchronizedConcurrentPerft(boards[ii], depth-1,1, localMoveLists);

                    long end = System.nanoTime() - start;

                    return new TaskResult(Thread.currentThread().getName(), end);
                }));
            }

            Map<String, Long> threadTime = new HashMap<>();
            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                threadTime.merge(r.thread, r.ns, Long::sum);
            }

            if (statistic)
                for (Map.Entry<String, Long> e : threadTime.entrySet()) {
                    System.out.println(e.getKey() + ": " + e.getValue() + "ns");
                }

            return leaves;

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

    private static void synchronizedConcurrentPerft(Board board, int depth, int ply, int[][] localMoveLists) {
        if (depth == 0) {
            erhoehe();
            return;
        }
        int[] moves = localMoveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            synchronizedConcurrentPerft(board, depth - 1, ply + 1, localMoveLists);
            board.undoMove();
        }
    }

    private synchronized static void erhoehe() {
        leaves++;
    }
}
