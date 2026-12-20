package vns.chess;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Vergleicht die sequentielle Perft-Funktion mit den bekannten Werten aus positions.txt. */
class PerftTest {
    /** Nur Tiefen mit höchstens so vielen Zugfolgen, damit die Tests schnell bleiben. */
    static final long LIMIT = 5_000_000;

    static final Map<String, BiFunction<Board, Integer, Long>> testFunctions = Map.of(
            "sequentiell", Perft::perft,
            "staticConcurrent", Perft::staticConcurrentPerftStarter,
            "dynamicConcurrent", Perft::dynamicConcurrentPerftStarter,
            //"unsynchronizedKai", KaiPerft::KaiPerftStarter,   //BITTE KOMMENTIERT LASSEN WENN DU BUILDEN MÖCHTEST!!!!!!!!!!
            "synchronizedKai", KaiPerft::synchronisedKaiPerftStarter,
            "arrayPaula", PaulaPerft::perftStarter,
            "array16Paula", PaulaPerft::perftStarter16,
            "copyBoardMem", MemPerft::copyBoardPerftStarter,
            "copyMoveMem", MemPerft::copyMovesPerftStarter
    );

    static Stream<Arguments> knownValues() {
        return Positions.all().stream().flatMap(p -> {
            Stream.Builder<Arguments> cases = Stream.builder();
            for (int d = 1; d <= p.perft().length && p.perft()[d - 1] <= LIMIT; d++) {
                for (var entry : testFunctions.entrySet()) {
                    cases.add(Arguments.of(p.name(), d, p.perft()[d - 1], entry.getKey(),entry.getValue()));
                }
            }
            return cases.build();
        });
    }

    @ParameterizedTest(name = "{0}, Tiefe {1}, Variante: {3}")
    @MethodSource("knownValues")
    void perftMatchesKnownValue(String position, int depth, long expected, String variant, BiFunction<Board, Integer, Long> perft) {
        Board board = Positions.board(position);
        String before = board.toFen();
        //assertEquals(expected, Perft.perft(board, depth));
        assertEquals(expected, perft.apply(board, depth));
        assertEquals(before, board.toFen(), "undoMove hat die Stellung nicht wiederhergestellt");
    }

}
