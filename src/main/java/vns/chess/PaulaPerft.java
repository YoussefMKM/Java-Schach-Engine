package vns.chess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class PaulaPerft {

    private record TaskResult(String thread, long ns) {}

    static long[] counts;


    /**-------------------------------normales Array--------------------------------------*/

    public static long perftStarter(Board board, int depth) {

        int threadsCount = Runtime.getRuntime().availableProcessors();


        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        if (depth == 0) {
            return 1;
        }

        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);

        counts = new long[n];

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

                    concurrentPerft(boards[ii], depth-1,1, localMoveLists, ii);

                    long end = System.nanoTime() - start;

                    String threadName = Thread.currentThread().getName(); // "pool-2-thread-7"

                    return new TaskResult(threadName, end);
                }));
            }

            Map<String, Long> threadTime = new HashMap<>();
            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                threadTime.merge(r.thread, r.ns, Long::sum);
            }

            long result = 0;
            for (long x : counts) {
                result += x;
            }
            return result;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        } finally {
            pool.shutdown();
        }
    }

    private static void concurrentPerft(Board board, int depth, int ply, int[][] localMoveLists, int taskNumber) {
        if (depth == 0) {
            counts[taskNumber] += 1;
            return;
        }

        int[] moves = localMoveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            concurrentPerft(board, depth - 1, ply + 1, localMoveLists, taskNumber);
            board.undoMove();
        }
    }

    /**Mit 16*i Array*/
    public static long perftStarter16(Board board, int depth) {

        int threadsCount = Runtime.getRuntime().availableProcessors();


        if (depth < 0 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        if (depth == 0) {
            return 1;
        }

        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);

        counts = new long[16*n];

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

                    concurrentPerft(boards[ii], depth-1,1, localMoveLists, 16 * ii);

                    long end = System.nanoTime() - start;

                    String threadName = Thread.currentThread().getName(); // "pool-2-thread-7"

                    return new TaskResult(threadName, end);
                }));
            }

            Map<String, Long> threadTime = new HashMap<>();
            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                threadTime.merge(r.thread, r.ns, Long::sum);
            }

            long result = 0;
            for (long x : counts) {
                result += x;
            }
            return result;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        } finally {
            pool.shutdown();
        }
    }


}
