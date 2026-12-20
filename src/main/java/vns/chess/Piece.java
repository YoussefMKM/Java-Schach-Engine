package vns.chess;

/**
 * Figuren als int: Bit 3 ist die Farbe, Bits 0–2 der Typ.
 * 0 ist ein leeres Feld.
 */
public final class Piece {
    public static final int WHITE = 0, BLACK = 1;
    public static final int EMPTY = 0, PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;

    private static final String SYMBOLS = ".PNBRQK..pnbrqk";

    private Piece() {}

    public static int of(int color, int type) {
        return color << 3 | type;
    }

    public static int type(int piece) {
        return piece & 7;
    }

    /** Nur für nicht leere Felder sinnvoll. */
    public static int color(int piece) {
        return piece >> 3;
    }

    /** Buchstabe wie in der FEN: Großbuchstaben für Weiß, Kleinbuchstaben für Schwarz. */
    public static char symbol(int piece) {
        return SYMBOLS.charAt(piece);
    }

    public static int fromSymbol(char c) {
        int i = SYMBOLS.indexOf(c);
        if (i <= 0 || c == '.') throw new IllegalArgumentException("Keine Figur: " + c);
        return i;
    }
}
