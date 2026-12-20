package vns.chess;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SearchTest {
    @ParameterizedTest(name = "{0}, Tiefe {1}")
    @CsvSource({
            "start, 4",
            "start, 5",
            "kiwipete, 3",
            "kiwipete, 4"
    })
    void parallelSearchMatchesSequentialScore(String position, int depth) {
        Board board = Positions.board(position);
        String before = board.toFen();

        Search.Result seq = Search.bestMove(board.copy(), depth);
        Search.Result v1 = Search.bestMoveParallelNoBound(board, depth);
        Search.Result v2 = Search.bestMoveParallelFirstMove(board, depth);

        assertEquals(seq.score(), v1.score(), "Variante 1 liefert anderen Wert");
        assertEquals(seq.score(), v2.score(), "Variante 2 liefert anderen Wert");
        assertEquals(before, board.toFen(), "Board wurde verändert");
    }
}
