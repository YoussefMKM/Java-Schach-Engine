package vns.chess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class MemPerft {

    private record TaskResult(long count, String thread, long ns) {}

    public static long copyBoardPerftStarter(Board board, int depth) {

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

                    long result = copyBoardConcurrentPerft(boards[ii], depth-1,1, localMoveLists);

                    long end = System.nanoTime() - start;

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

            return gesamt;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        } finally {
            pool.shutdown();
        }
    }


    private static long copyBoardConcurrentPerft(Board board, int depth, int ply, int[][] localMoveLists) {
        if (depth == 0) return 1;
        int[] moves = localMoveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        long count = 0;
        for (int i = 0; i < n; i++) {
            Board copy = board.copy();
            copy.makeMove(moves[i]);
            count += copyBoardConcurrentPerft(copy, depth - 1, ply + 1, localMoveLists);
        }
        return count;
    }

    /**copy Moves*/
    public static long copyMovesPerftStarter(Board board, int depth) {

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

                futures.add(pool.submit(() -> {
                    long start = System.nanoTime();

                    long result = copyMovesConcurrentPerft(boards[ii], depth-1);

                    long end = System.nanoTime() - start;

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

            return gesamt;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        } finally {
            pool.shutdown();
        }
    }


    private static long copyMovesConcurrentPerft(Board board, int depth) {
        if (depth == 0) return 1;
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        long count = 0;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            count += copyMovesConcurrentPerft(board, depth - 1);
            board.undoMove();
        }
        return count;
    }
}
