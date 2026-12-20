package vns.chess;

/**
 * Züge als int: Bits 0–5 Startfeld, Bits 6–11 Zielfeld, Bits 12–15 Art des Zugs.
 * 0 ist kein gültiger Zug.
 */
public final class Move {
    public static final int NORMAL = 0, DOUBLE_PUSH = 1, EN_PASSANT = 2, CASTLING = 3;
    /** Umwandlung: PROMOTION + (Figur − KNIGHT), also 4 bis 7 für Springer bis Dame. */
    public static final int PROMOTION = 4;

    private Move() {}

    public static int of(int from, int to, int flag) {
        return from | to << 6 | flag << 12;
    }

    public static int from(int move) {
        return move & 63;
    }

    public static int to(int move) {
        return move >> 6 & 63;
    }

    public static int flag(int move) {
        return move >> 12 & 15;
    }

    public static boolean isPromotion(int move) {
        return flag(move) >= PROMOTION;
    }

    public static int promotionType(int move) {
        return Piece.KNIGHT + flag(move) - PROMOTION;
    }

    /** Feldname wie "e4". */
    public static String square(int sq) {
        return "" + (char) ('a' + (sq & 7)) + (char) ('1' + (sq >> 3));
    }

    public static int parseSquare(String s) {
        if (s.length() != 2) throw new IllegalArgumentException("Kein Feld: " + s);
        int file = s.charAt(0) - 'a', rank = s.charAt(1) - '1';
        if (file < 0 || file > 7 || rank < 0 || rank > 7) throw new IllegalArgumentException("Kein Feld: " + s);
        return rank * 8 + file;
    }

    /** Zug in UCI-Schreibweise, z. B. "e2e4" oder "e7e8q". */
    public static String toUci(int move) {
        if (move == 0) return "(kein Zug)";
        String s = square(from(move)) + square(to(move));
        if (isPromotion(move)) s += Character.toLowerCase(Piece.symbol(promotionType(move)));
        return s;
    }
}
