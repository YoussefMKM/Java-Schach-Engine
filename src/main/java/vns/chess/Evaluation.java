package vns.chess;

/** Einfache Bewertung: Material und ein paar Regeln zur Stellung der Figuren. */
public final class Evaluation {
    /** Wert je Figurentyp in Hundertstel Bauern. */
    public static final int[] VALUE = {0, 100, 320, 330, 500, 900, 0};

    private Evaluation() {}

    /** Bewertung aus Sicht des Spielers am Zug: positiv heißt, er steht besser. */
    public static int evaluate(Board board) {
        int score = 0;
        for (int sq = 0; sq < 64; sq++) {
            int piece = board.squares[sq];
            if (piece == Piece.EMPTY) continue;
            int color = Piece.color(piece), type = Piece.type(piece);
            int own = color == Piece.WHITE ? sq : sq ^ 56;  // Feld aus Sicht der eigenen Farbe
            int value = VALUE[type] + bonus(type, own);
            score += color == Piece.WHITE ? value : -value;
        }
        return board.side == Piece.WHITE ? score : -score;
    }

    private static int bonus(int type, int sq) {
        int file = sq & 7, rank = sq >> 3;
        int center = Math.max(Math.abs(2 * file - 7), Math.abs(2 * rank - 7)) / 2;  // 0 in der Mitte, 3 am Rand
        return switch (type) {
            case Piece.PAWN -> 8 * (rank - 1) + (file == 3 || file == 4 ? 10 : 0);
            case Piece.KNIGHT -> -8 * center;
            case Piece.BISHOP -> -4 * center;
            case Piece.ROOK -> rank == 6 ? 20 : 0;
            case Piece.QUEEN -> -2 * center;
            case Piece.KING -> rank == 0 ? 10 : -10 * rank;
            default -> 0;
        };
    }
}
