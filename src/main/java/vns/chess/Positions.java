package vns.chess;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Die Stellungen aus positions.txt mit ihren bekannten Perft-Werten. */
public final class Positions {
    /** perft[d − 1] ist der bekannte Wert für Tiefe d. */
    public record Position(String name, String fen, long[] perft) {}

    private Positions() {}

    public static List<Position> all() {
        var in = Positions.class.getResourceAsStream("/positions.txt");
        if (in == null) throw new IllegalStateException("positions.txt nicht gefunden");
        List<Position> result = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.split("\\|");
                long[] perft = parts.length < 3 || parts[2].isBlank() ? new long[0]
                        : Arrays.stream(parts[2].trim().split("\\s+")).mapToLong(Long::parseLong).toArray();
                result.add(new Position(parts[0].trim(), parts[1].trim(), perft));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return result;
    }

    /** Stellung zu einem Namen aus positions.txt oder zu einer FEN. */
    public static Board board(String nameOrFen) {
        for (Position p : all()) if (p.name().equals(nameOrFen)) return Board.fromFen(p.fen());
        if (nameOrFen.contains("/")) return Board.fromFen(nameOrFen);
        throw new IllegalArgumentException("Unbekannte Stellung: " + nameOrFen);
    }
}
