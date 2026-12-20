package vns.chess;

import java.util.Arrays;

/** Erzeugt alle legalen Züge einer Stellung und prüft, ob ein Feld angegriffen wird. */
public final class MoveGenerator {
    /** Mehr Züge hat keine Stellung (das Maximum liegt bei 218). */
    public static final int MAX_MOVES = 256;
    /** Größte Suchtiefe. */
    public static final int MAX_PLY = 64;

    private static final int[][] KNIGHT_STEPS = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] KING_STEPS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    /** Richtungen 0–3 gerade (Turm), 4–7 diagonal (Läufer). */
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    // Zielfelder für Springer und König, Strahlen für Läufer, Turm und Dame.
    private static final int[][] KNIGHT_TARGETS = new int[64][];
    private static final int[][] KING_TARGETS = new int[64][];
    /** RAYS[sq][d]: die Felder von sq aus in Richtung d, nach Entfernung sortiert. */
    private static final int[][][] RAYS = new int[64][8][];

    static {
        for (int sq = 0; sq < 64; sq++) {
            KNIGHT_TARGETS[sq] = steps(sq, KNIGHT_STEPS, false);
            KING_TARGETS[sq] = steps(sq, KING_STEPS, false);
            for (int d = 0; d < 8; d++) RAYS[sq][d] = steps(sq, new int[][] {DIRECTIONS[d]}, true);
        }
    }

    private static int[] steps(int sq, int[][] steps, boolean repeat) {
        int[] result = new int[8];
        int n = 0;
        for (int[] step : steps) {
            int file = sq & 7, rank = sq >> 3;
            do {
                file += step[0];
                rank += step[1];
                if (file < 0 || file > 7 || rank < 0 || rank > 7) break;
                result[n++] = rank * 8 + file;
            } while (repeat);
        }
        return Arrays.copyOf(result, n);
    }

    private MoveGenerator() {}

    /**
     * Schreibt alle legalen Züge der Stellung in moves (ab Index 0) und gibt ihre Anzahl zurück.
     * moves muss Platz für MAX_MOVES Züge haben.
     */
    public static int generateLegal(Board board, int[] moves) {
        int n = generatePseudoLegal(board, moves);
        int us = board.side;
        int legal = 0;
        for (int i = 0; i < n; i++) {
            board.makeMove(moves[i]);
            if (!isAttacked(board, board.kingSquare[us], us ^ 1)) moves[legal++] = moves[i];
            board.undoMove();
        }
        return legal;
    }

    /** Steht der König des Spielers am Zug im Schach? */
    public static boolean inCheck(Board board) {
        return isAttacked(board, board.kingSquare[board.side], board.side ^ 1);
    }

    /** Alle Züge nach den Zugregeln, auch solche, die den eigenen König im Schach lassen. */
    private static int generatePseudoLegal(Board board, int[] moves) {
        int[] squares = board.squares;
        int us = board.side;
        int n = 0;
        for (int from = 0; from < 64; from++) {
            int piece = squares[from];
            if (piece == Piece.EMPTY || Piece.color(piece) != us) continue;
            switch (Piece.type(piece)) {
                case Piece.PAWN -> n = pawnMoves(board, moves, n, from);
                case Piece.KNIGHT -> n = stepMoves(squares, moves, n, from, KNIGHT_TARGETS[from], us);
                case Piece.BISHOP -> n = slidingMoves(squares, moves, n, from, 4, 8, us);
                case Piece.ROOK -> n = slidingMoves(squares, moves, n, from, 0, 4, us);
                case Piece.QUEEN -> n = slidingMoves(squares, moves, n, from, 0, 8, us);
                case Piece.KING -> {
                    n = stepMoves(squares, moves, n, from, KING_TARGETS[from], us);
                    n = castlingMoves(board, moves, n);
                }
                default -> throw new IllegalStateException();
            }
        }
        return n;
    }

    private static int pawnMoves(Board board, int[] moves, int n, int from) {
        int[] squares = board.squares;
        int us = board.side;
        int forward = us == Piece.WHITE ? 8 : -8;
        int rank = from >> 3, file = from & 7;
        boolean promotes = rank == (us == Piece.WHITE ? 6 : 1);

        int to = from + forward;
        if (squares[to] == Piece.EMPTY) {
            if (promotes) {
                n = promotions(moves, n, from, to);
            } else {
                moves[n++] = Move.of(from, to, Move.NORMAL);
                if (rank == (us == Piece.WHITE ? 1 : 6) && squares[to + forward] == Piece.EMPTY)
                    moves[n++] = Move.of(from, to + forward, Move.DOUBLE_PUSH);
            }
        }
        for (int df = -1; df <= 1; df += 2) {
            if (file + df < 0 || file + df > 7) continue;
            to = from + forward + df;
            int target = squares[to];
            if (target != Piece.EMPTY && Piece.color(target) != us) {
                if (promotes) n = promotions(moves, n, from, to);
                else moves[n++] = Move.of(from, to, Move.NORMAL);
            } else if (to == board.epSquare) {
                moves[n++] = Move.of(from, to, Move.EN_PASSANT);
            }
        }
        return n;
    }

    private static int promotions(int[] moves, int n, int from, int to) {
        for (int type = Piece.QUEEN; type >= Piece.KNIGHT; type--)
            moves[n++] = Move.of(from, to, Move.PROMOTION + type - Piece.KNIGHT);
        return n;
    }

    private static int stepMoves(int[] squares, int[] moves, int n, int from, int[] targets, int us) {
        for (int to : targets) {
            int target = squares[to];
            if (target == Piece.EMPTY || Piece.color(target) != us) moves[n++] = Move.of(from, to, Move.NORMAL);
        }
        return n;
    }

    private static int slidingMoves(int[] squares, int[] moves, int n, int from, int firstDir, int endDir, int us) {
        for (int d = firstDir; d < endDir; d++) {
            for (int to : RAYS[from][d]) {
                int target = squares[to];
                if (target == Piece.EMPTY) {
                    moves[n++] = Move.of(from, to, Move.NORMAL);
                } else {
                    if (Piece.color(target) != us) moves[n++] = Move.of(from, to, Move.NORMAL);
                    break;
                }
            }
        }
        return n;
    }

    /** Der König darf nicht im Schach stehen und nicht über ein angegriffenes Feld ziehen. */
    private static int castlingMoves(Board board, int[] moves, int n) {
        int[] s = board.squares;
        int them = board.side ^ 1;
        int base = board.side == Piece.WHITE ? 0 : 56;
        int kingside = board.side == Piece.WHITE ? Board.WHITE_KINGSIDE : Board.BLACK_KINGSIDE;
        int queenside = board.side == Piece.WHITE ? Board.WHITE_QUEENSIDE : Board.BLACK_QUEENSIDE;
        if ((board.castling & (kingside | queenside)) == 0 || isAttacked(board, base + 4, them)) return n;
        if ((board.castling & kingside) != 0 && s[base + 5] == Piece.EMPTY && s[base + 6] == Piece.EMPTY
                && !isAttacked(board, base + 5, them))
            moves[n++] = Move.of(base + 4, base + 6, Move.CASTLING);
        if ((board.castling & queenside) != 0 && s[base + 3] == Piece.EMPTY && s[base + 2] == Piece.EMPTY
                && s[base + 1] == Piece.EMPTY && !isAttacked(board, base + 3, them))
            moves[n++] = Move.of(base + 4, base + 2, Move.CASTLING);
        return n;
    }

    /** Greift eine Figur der Farbe by das Feld sq an? */
    public static boolean isAttacked(Board board, int sq, int by) {
        int[] s = board.squares;
        int file = sq & 7;
        if (by == Piece.WHITE) {
            int pawn = Piece.of(Piece.WHITE, Piece.PAWN);
            if (file > 0 && sq >= 9 && s[sq - 9] == pawn) return true;
            if (file < 7 && sq >= 7 && s[sq - 7] == pawn) return true;
        } else {
            int pawn = Piece.of(Piece.BLACK, Piece.PAWN);
            if (file > 0 && sq + 7 < 64 && s[sq + 7] == pawn) return true;
            if (file < 7 && sq + 9 < 64 && s[sq + 9] == pawn) return true;
        }
        int knight = Piece.of(by, Piece.KNIGHT);
        for (int t : KNIGHT_TARGETS[sq]) if (s[t] == knight) return true;
        int king = Piece.of(by, Piece.KING);
        for (int t : KING_TARGETS[sq]) if (s[t] == king) return true;

        int queen = Piece.of(by, Piece.QUEEN);
        int rook = Piece.of(by, Piece.ROOK), bishop = Piece.of(by, Piece.BISHOP);
        for (int d = 0; d < 8; d++) {
            int slider = d < 4 ? rook : bishop;
            for (int t : RAYS[sq][d]) {
                int p = s[t];
                if (p == Piece.EMPTY) continue;
                if (p == slider || p == queen) return true;
                break;
            }
        }
        return false;
    }
}
