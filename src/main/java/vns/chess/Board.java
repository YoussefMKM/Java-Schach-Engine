package vns.chess;

import java.util.Arrays;

/**
 * Eine Stellung: Figuren auf 64 Feldern (0 = a1, 1 = b1, …, 63 = h8), Spieler am Zug,
 * Rochaderechte und En-passant-Feld.
 * {@link #makeMove} führt einen Zug aus, {@link #undoMove} nimmt den letzten Zug zurück.
 */
public final class Board {
    /** Höchstens so viele Züge können zurückgenommen werden. */
    public static final int MAX_HISTORY = 64;

    static final int WHITE_KINGSIDE = 1, WHITE_QUEENSIDE = 2, BLACK_KINGSIDE = 4, BLACK_QUEENSIDE = 8;

    /** Rochaderechte bleiben nur erhalten, wenn weder Start- noch Zielfeld ein König- oder Turmfeld ist. */
    private static final int[] CASTLING_MASK = new int[64];

    static {
        Arrays.fill(CASTLING_MASK, 15);
        CASTLING_MASK[0] = ~WHITE_QUEENSIDE & 15;
        CASTLING_MASK[4] = ~(WHITE_KINGSIDE | WHITE_QUEENSIDE) & 15;
        CASTLING_MASK[7] = ~WHITE_KINGSIDE & 15;
        CASTLING_MASK[56] = ~BLACK_QUEENSIDE & 15;
        CASTLING_MASK[60] = ~(BLACK_KINGSIDE | BLACK_QUEENSIDE) & 15;
        CASTLING_MASK[63] = ~BLACK_KINGSIDE & 15;
    }

    final int[] squares;
    final int[] kingSquare;
    int side;
    int castling;
    int epSquare = -1;

    /** Je gemachtem Zug: Zug, geschlagene Figur, alte Rochaderechte und altes En-passant-Feld. */
    private final int[] history;
    private int ply;

    private Board() {
        squares = new int[64];
        kingSquare = new int[2];
        history = new int[MAX_HISTORY];
    }

    private Board(Board other) {
        squares = other.squares.clone();
        kingSquare = other.kingSquare.clone();
        history = other.history.clone();
        side = other.side;
        castling = other.castling;
        epSquare = other.epSquare;
        ply = other.ply;
    }

    /** Eine unabhängige Kopie dieser Stellung. */
    public Board copy() {
        return new Board(this);
    }

    public int sideToMove() {
        return side;
    }

    public int pieceAt(int sq) {
        return squares[sq];
    }

    /** Anzahl der Züge, die mit undoMove zurückgenommen werden können. */
    public int ply() {
        return ply;
    }

    public void makeMove(int move) {
        int from = Move.from(move), to = Move.to(move), flag = Move.flag(move);
        int piece = squares[from];
        int captured = squares[to];
        history[ply++] = move | captured << 16 | castling << 20 | (epSquare + 1) << 24;

        squares[to] = piece;
        squares[from] = Piece.EMPTY;
        epSquare = -1;
        switch (flag) {
            case Move.DOUBLE_PUSH -> epSquare = (from + to) / 2;
            case Move.EN_PASSANT -> squares[side == Piece.WHITE ? to - 8 : to + 8] = Piece.EMPTY;
            case Move.CASTLING -> moveRook(to, true);
            case Move.NORMAL -> {}
            default -> squares[to] = Piece.of(side, Move.promotionType(move));
        }
        if (Piece.type(piece) == Piece.KING) kingSquare[side] = to;
        castling &= CASTLING_MASK[from] & CASTLING_MASK[to];
        side ^= 1;
    }

    public void undoMove() {
        int entry = history[--ply];
        int move = entry & 0xFFFF;
        int captured = entry >> 16 & 15;
        castling = entry >> 20 & 15;
        epSquare = (entry >> 24) - 1;
        side ^= 1;

        int from = Move.from(move), to = Move.to(move), flag = Move.flag(move);
        int piece = flag >= Move.PROMOTION ? Piece.of(side, Piece.PAWN) : squares[to];
        squares[from] = piece;
        squares[to] = captured;
        if (flag == Move.EN_PASSANT) squares[side == Piece.WHITE ? to - 8 : to + 8] = Piece.of(side ^ 1, Piece.PAWN);
        if (flag == Move.CASTLING) moveRook(to, false);
        if (Piece.type(piece) == Piece.KING) kingSquare[side] = from;
    }

    /** Bei der Rochade steht der König schon auf kingTo; der Turm zieht hin (forward) oder zurück. */
    private void moveRook(int kingTo, boolean forward) {
        int rookFrom, rookTo;
        switch (kingTo) {
            case 6 -> { rookFrom = 7; rookTo = 5; }     // g1: h1 → f1
            case 2 -> { rookFrom = 0; rookTo = 3; }     // c1: a1 → d1
            case 62 -> { rookFrom = 63; rookTo = 61; }  // g8: h8 → f8
            case 58 -> { rookFrom = 56; rookTo = 59; }  // c8: a8 → d8
            default -> throw new IllegalStateException("Keine Rochade nach " + Move.square(kingTo));
        }
        if (!forward) { int t = rookFrom; rookFrom = rookTo; rookTo = t; }
        squares[rookTo] = squares[rookFrom];
        squares[rookFrom] = Piece.EMPTY;
    }

    /**
     * Liest eine Stellung in Forsyth-Edwards-Notation; Halbzug- und Zugzähler werden ignoriert.
     * Wirft IllegalArgumentException, wenn die FEN keine erlaubte Stellung beschreibt.
     */
    public static Board fromFen(String fen) {
        String[] fields = fen.trim().split("\\s+");
        if (fields.length < 2) throw invalid(fen, "zu wenige Felder");
        Board b = new Board();
        String[] ranks = fields[0].split("/", -1);
        if (ranks.length != 8) throw invalid(fen, "nicht 8 Reihen");
        int[] kings = new int[2];
        for (int rank = 7; rank >= 0; rank--) {
            int file = 0;
            for (char c : ranks[7 - rank].toCharArray()) {
                if (c >= '1' && c <= '8') {
                    file += c - '0';
                    continue;
                }
                if (file > 7) throw invalid(fen, "Reihe " + (rank + 1) + " zu lang");
                int sq = rank * 8 + file++;
                int piece = Piece.fromSymbol(c);
                if (Piece.type(piece) == Piece.PAWN && (rank == 0 || rank == 7)) throw invalid(fen, "Bauer auf Reihe 1 oder 8");
                if (Piece.type(piece) == Piece.KING) {
                    kings[Piece.color(piece)]++;
                    b.kingSquare[Piece.color(piece)] = sq;
                }
                b.squares[sq] = piece;
            }
            if (file != 8) throw invalid(fen, "Reihe " + (rank + 1) + " hat nicht 8 Felder");
        }
        if (kings[0] != 1 || kings[1] != 1) throw invalid(fen, "nicht genau ein König pro Farbe");

        switch (fields[1]) {
            case "w" -> b.side = Piece.WHITE;
            case "b" -> b.side = Piece.BLACK;
            default -> throw invalid(fen, "Spieler am Zug muss w oder b sein");
        }
        if (fields.length > 2 && !fields[2].equals("-")) {
            for (char c : fields[2].toCharArray()) {
                int right = switch (c) {
                    case 'K' -> WHITE_KINGSIDE;
                    case 'Q' -> WHITE_QUEENSIDE;
                    case 'k' -> BLACK_KINGSIDE;
                    case 'q' -> BLACK_QUEENSIDE;
                    default -> throw invalid(fen, "Rochaderecht " + c);
                };
                b.castling |= right;
            }
        }
        // Rochaderechte nur, wenn König und Turm auf ihren Ausgangsfeldern stehen.
        int[][] castlingPieces = {{WHITE_KINGSIDE, 4, 7}, {WHITE_QUEENSIDE, 4, 0}, {BLACK_KINGSIDE, 60, 63}, {BLACK_QUEENSIDE, 60, 56}};
        for (int[] c : castlingPieces) {
            int color = c[1] == 4 ? Piece.WHITE : Piece.BLACK;
            if ((b.castling & c[0]) != 0
                    && (b.squares[c[1]] != Piece.of(color, Piece.KING) || b.squares[c[2]] != Piece.of(color, Piece.ROOK)))
                throw invalid(fen, "Rochaderecht ohne König und Turm auf den Ausgangsfeldern");
        }
        if (fields.length > 3 && !fields[3].equals("-")) {
            b.epSquare = Move.parseSquare(fields[3]);
            if (b.epSquare >> 3 != (b.side == Piece.WHITE ? 5 : 2)) throw invalid(fen, "En-passant-Feld auf falscher Reihe");
        }
        if (MoveGenerator.isAttacked(b, b.kingSquare[b.side ^ 1], b.side))
            throw invalid(fen, "der Spieler, der nicht am Zug ist, steht im Schach");
        return b;
    }

    private static IllegalArgumentException invalid(String fen, String reason) {
        return new IllegalArgumentException("Ungültige FEN (" + reason + "): " + fen);
    }

    /** Die Stellung als FEN (Halbzug- und Zugzähler immer "0 1"). */
    public String toFen() {
        StringBuilder sb = new StringBuilder();
        for (int rank = 7; rank >= 0; rank--) {
            int empty = 0;
            for (int file = 0; file < 8; file++) {
                int piece = squares[rank * 8 + file];
                if (piece == Piece.EMPTY) {
                    empty++;
                } else {
                    if (empty > 0) sb.append(empty);
                    empty = 0;
                    sb.append(Piece.symbol(piece));
                }
            }
            if (empty > 0) sb.append(empty);
            if (rank > 0) sb.append('/');
        }
        sb.append(side == Piece.WHITE ? " w " : " b ");
        if (castling == 0) sb.append('-');
        if ((castling & WHITE_KINGSIDE) != 0) sb.append('K');
        if ((castling & WHITE_QUEENSIDE) != 0) sb.append('Q');
        if ((castling & BLACK_KINGSIDE) != 0) sb.append('k');
        if ((castling & BLACK_QUEENSIDE) != 0) sb.append('q');
        sb.append(' ').append(epSquare < 0 ? "-" : Move.square(epSquare)).append(" 0 1");
        return sb.toString();
    }

    @Override
    public String toString() {
        return toFen();
    }
}
