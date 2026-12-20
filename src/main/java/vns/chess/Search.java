package vns.chess;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Alpha-Beta-Suche bis zu einer festen Tiefe.
 * Ein Aufruf alphaBeta(board, depth, alpha, beta) liefert den Wert der Stellung, wenn er im
 * Fenster (alpha, beta) liegt, sonst nur eine Schranke (alpha oder beta).
 * Teilbäume, die das Ergebnis nicht mehr ändern können, werden übersprungen.
 */
public final class Search {
    public static final int INFINITY = 1_000_000;
    /** Wert einer Stellung, in der der Spieler am Zug matt ist (abzüglich der Tiefe). */
    public static final int MATE = 100_000;

    /** Bester Zug und sein Wert aus Sicht des Spielers am Zug. */
    public record Result(int move, int score) {
        @Override
        public String toString() {
            return Move.toUci(move) + " (" + score + ")";
        }
    }

    /** Anzahl der besuchten Stellungen, wird bei jedem Aufruf von alphaBeta erhöht. */
    public static long nodes;

    /** Eine Zugliste pro Tiefe, damit bei der Suche kein Speicher angelegt wird. */
    private static final int[][] moveLists = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];

    private Search() {}

    /** Bewertet die Züge der Stellung nacheinander und gibt den besten zurück; depth ≥ 1. */
    public static Result bestMove(Board board, int depth) {
        if (depth < 1 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        if (n == 0) return new Result(0, MoveGenerator.inCheck(board) ? -MATE : 0);
        orderMoves(board, moves, n);

        int bestMove = 0;
        int alpha = -INFINITY;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            int score = -alphaBeta(board, depth - 1, -INFINITY, -alpha);
            board.undoMove();
            if (score > alpha) {
                alpha = score;
                bestMove = moves[i];
            }
        }
        return new Result(bestMove, alpha);
    }

    public static int alphaBeta(Board board, int depth, int alpha, int beta) {
        return alphaBeta(board, depth, alpha, beta, 0);
    }

    private static int alphaBeta(Board board, int depth, int alpha, int beta, int ply) {
        nodes++;
        if (depth == 0) return Evaluation.evaluate(board);
        int[] moves = moveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        if (n == 0) return MoveGenerator.inCheck(board) ? -MATE + ply : 0;
        orderMoves(board, moves, n);

        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            int score = -alphaBeta(board, depth - 1, -beta, -alpha, ply + 1);
            board.undoMove();
            if (score >= beta) return beta;
            if (score > alpha) alpha = score;
        }
        return alpha;
    }

    /**
     * Sortiert Schlagzüge und Umwandlungen nach vorne, wertvolle geschlagene Figuren zuerst.
     * Gute Züge zuerst machen das Fenster früh eng, dann wird mehr übersprungen.
     */
    public static void orderMoves(Board board, int[] moves, int n) {
        // Der Schlüssel steht in den oberen 16 Bits, die Züge brauchen nur die unteren.
        for (int i = 0; i < n; i++) moves[i] |= orderKey(board, moves[i]) << 16;
        for (int i = 1; i < n; i++) {
            int m = moves[i], j = i - 1;
            while (j >= 0 && (moves[j] >>> 16) < (m >>> 16)) {
                moves[j + 1] = moves[j];
                j--;
            }
            moves[j + 1] = m;
        }
        for (int i = 0; i < n; i++) moves[i] &= 0xFFFF;
    }

    private static int orderKey(Board board, int move) {
        int key = 0;
        int victim = Move.flag(move) == Move.EN_PASSANT ? Piece.PAWN : Piece.type(board.squares[Move.to(move)]);
        if (victim != Piece.EMPTY) key += 16 + 8 * victim - Piece.type(board.squares[Move.from(move)]);
        if (Move.isPromotion(move)) key += 8 * Move.promotionType(move);
        return key;
    }

    /** Result of evaluating a single root move in a worker task, including its local node count. */
    private record TaskResult(int move, int score, long nodes) {}

    /**
     * Version 1 (2f): Evaluates all root moves concurrently without any alpha bound (alpha = -INFINITY).
     * Maximizes parallelism from the start, but loses cross-move pruning at the root, so it visits more nodes.
     */
    public static Result bestMoveParallelNoBound(Board board, int depth) {
        if (depth < 1 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        if (n == 0) {
            nodes = 0;
            return new Result(0, MoveGenerator.inCheck(board) ? -MATE : 0);
        }
        // Sort captures/promotions first
        orderMoves(board, moves, n);

        // Board is mutable (makeMove/undoMove)
        // pre copy before spawning tasks to avoid data races on the shared root board
        Board[] boards = new Board[n];
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            boards[i] = board.copy();
            board.undoMove();
        }

        int threads = Runtime.getRuntime().availableProcessors();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<TaskResult>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                int move = moves[i];
                Board copy = boards[i];
                futures.add(pool.submit(() -> {
                    // Thread-local moveLists and node counter avoid races on the static Search fields.
                    int[][] localMoves = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];
                    long[] localNodes = new long[1];
                    // Full window (-INFINITY, INFINITY): no bound from sibling root moves, so we get
                    // the exact score of this move, negated back to the root player's perspective (Negamax).
                    int score = -alphaBetaLocal(copy, depth - 1, -INFINITY, INFINITY, 0, localMoves, localNodes);
                    return new TaskResult(move, score, localNodes[0]);
                }));
            }

            // Collect scores from all tasks and sum node counts
            int bestMove = 0;
            int bestScore = -INFINITY;
            long totalNodes = 0;
            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                totalNodes += r.nodes();
                if (r.score() > bestScore) {
                    bestScore = r.score();
                    bestMove = r.move();
                }
            }
            nodes = totalNodes;
            return new Result(bestMove, bestScore);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        }
    }

    /**
     * Variant 2: Searches the first root move sequentially to establish a bound (alpha0),
     * then searches all remaining root moves in parallel using -alpha0 as their beta cutoff.
     * Trades a small sequential bottleneck (move 0) for much better pruning across moves 1..n-1.
     */
    public static Result bestMoveParallelFirstMove(Board board, int depth) {
        if (depth < 1 || depth > MoveGenerator.MAX_PLY) throw new IllegalArgumentException("Tiefe " + depth);
        int[] moves = new int[MoveGenerator.MAX_MOVES];
        int n = MoveGenerator.generateLegal(board, moves);
        if (n == 0) {
            nodes = 0;
            return new Result(0, MoveGenerator.inCheck(board) ? -MATE : 0);
        }

        orderMoves(board, moves, n);

        // Pre-copy one independent board per root move so worker threads never share a board
        Board[] boards = new Board[n];
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            boards[i] = board.copy();
            board.undoMove();
        }

        // step 1search the first move to obtain its exact score (alpha0)
        int[][] firstMoves = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];
        long[] firstNodes = new long[1];
        int bestMove = moves[0];
        int bestScore = -alphaBetaLocal(boards[0], depth - 1, -INFINITY, INFINITY, 0, firstMoves, firstNodes);
        long totalNodes = firstNodes[0];

        if (n == 1) {
            nodes = totalNodes;
            return new Result(bestMove, bestScore);
        }

        // step 2 search all remaining moves in parallel using alpha0 as the lower bound
        int alpha0 = bestScore;
        int threads = Runtime.getRuntime().availableProcessors();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<TaskResult>> futures = new ArrayList<>();
            for (int i = 1; i < n; i++) {
                int move = moves[i];
                Board copy = boards[i];
                futures.add(pool.submit(() -> {
                    int[][] localMoves = new int[MoveGenerator.MAX_PLY][MoveGenerator.MAX_MOVES];
                    long[] localNodes = new long[1];
                    int score = -alphaBetaLocal(copy, depth - 1, -INFINITY, -alpha0, 0, localMoves, localNodes);
                    return new TaskResult(move, score, localNodes[0]);
                }));
            }

            for (Future<TaskResult> f : futures) {
                TaskResult r = f.get();
                totalNodes += r.nodes();
                if (r.score() > bestScore) {
                    bestScore = r.score();
                    bestMove = r.move();
                }
            }
            nodes = totalNodes;
            return new Result(bestMove, bestScore);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        } catch (ExecutionException e) {
            throw new RuntimeException(e.getCause());
        }
    }

    /**
     * Thread-safe Negamax alpha-beta search using caller-provided per-thread move lists and node counter
     * instead of the shared static fields {@link #moveLists} and {@link #nodes}.
     */
    private static int alphaBetaLocal(Board board, int depth, int alpha, int beta, int ply,
                                      int[][] localMoveLists, long[] localNodes) {
        localNodes[0]++;
        if (depth == 0) return Evaluation.evaluate(board);
        int[] moves = localMoveLists[ply];
        int n = MoveGenerator.generateLegal(board, moves);
        // No legal moves: checkmate (prefer faster mates via +ply) or stalemate (0).
        if (n == 0) return MoveGenerator.inCheck(board) ? -MATE + ply : 0;
        orderMoves(board, moves, n);

        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            // Flip perspective and swap/negate bounds for the opponent
            int score = -alphaBetaLocal(board, depth - 1, -beta, -alpha, ply + 1, localMoveLists, localNodes);
            board.undoMove();
            // opponent already has a better option earlier in the tree, so skip remaining moves
            if (score >= beta) return beta;
            if (score > alpha) alpha = score;
        }
        return alpha;
    }
}
