package vns.chess;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Ein- und Ausgabe von Stellungen als FEN. */
class FenTest {
    @Test
    void roundTrip() {
        for (Positions.Position p : Positions.all()) {
            String fen = Board.fromFen(p.fen()).toFen();
            assertEquals(fen, Board.fromFen(fen).toFen());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP w KQkq - 0 1",          // 7 Reihen
            "rnbqkbnr/pppppppp/9/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", // Reihe mit 9 Feldern
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQ1BNR w kq - 0 1",   // kein weißer König
            "Pnbqkbnr/pppppppp/8/8/8/8/1PPPPPPP/RNBQKBNR w KQkq - 0 1", // Bauer auf Reihe 8
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBN1 w KQkq - 0 1", // Rochaderecht ohne Turm
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR x KQkq - 0 1", // Spieler am Zug
            "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e4 0 1", // En-passant-Feld falsch
            "4k3/8/8/8/8/8/4R3/4K3 w - - 0 1",                          // Schwarz im Schach, Weiß am Zug
    })
    void rejectsInvalidPositions(String fen) {
        assertThrows(IllegalArgumentException.class, () -> Board.fromFen(fen));
    }
}
