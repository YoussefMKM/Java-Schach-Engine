package vns.chess;

import java.util.Arrays;

/** Kommandozeile, siehe {@link #USAGE}. */
public final class Main {
    private static final String USAGE = """
            Aufruf: java -jar a1.jar <Befehl> <Stellung> <Tiefe>
              perft   zählt die Zugfolgen der Länge <Tiefe>
              divide  wie perft, aber einzeln für jeden Zug der Ausgangsstellung
              search  sucht den besten Zug mit Alpha-Beta-Suche
            <Stellung> ist ein Name aus positions.txt (z. B. start, kiwipete) oder eine FEN in Anführungszeichen.
            <Tiefe> liegt zwischen 1 und""" + " " + MoveGenerator.MAX_PLY + "." + """

            Messen: java -jar a1.jar jmh [JMH-Optionen], z. B. jmh -l (Liste) oder jmh -h (Hilfe)
            """;

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("jmh")) {
            // Alle weiteren Argumente gehen an JMH, siehe Benchmarks.java.
            org.openjdk.jmh.Main.main(Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("cpus")) { //add cpu argument
            // überprüft wie viele CPU kerne verfügbar sind
            System.out.println(Runtime.getRuntime().availableProcessors());
            return;
        }
        if (args.length != 3) usage(null);
        Board board = null;
        int depth = 0;
        try {
            board = Positions.board(args[1]);
            depth = Integer.parseInt(args[2]);
        } catch (IllegalArgumentException e) {
            usage(e.getMessage());
        }
        if (depth < 1 || depth > MoveGenerator.MAX_PLY) usage("Tiefe " + depth + " nicht erlaubt");

        long start = System.nanoTime();
        switch (args[0]) {
            case "perft" -> {
                long count = Perft.perft(board, depth);
                System.out.printf("%d Zugfolgen in %d ms%n", count, millisSince(start));
            }
            case "divide" -> {
                long count = Perft.divide(board, depth);
                System.out.printf("%d Zugfolgen in %d ms%n", count, millisSince(start));
            }
            case "search" -> {
                Search.Result result = Search.bestMove(board, depth);
                System.out.printf("bester Zug %s, %d Stellungen in %d ms%n", result, Search.nodes, millisSince(start));
            }
            // visited node count, both runtime and number visited of
            // sequential, no-bound and first move parallel search
            case "search-nodes" -> {
                Search.nodes = 0;
                Search.Result seq = Search.bestMove(board.copy(), depth);
                System.out.printf("Sequentiell:  %s, %d Stellungen%n", seq, Search.nodes);

                Search.nodes = 0;
                Search.Result v1 = Search.bestMoveParallelNoBound(board.copy(), depth);
                System.out.printf("Ohne Grenze:  %s, %d Stellungen%n", v1, Search.nodes);

                Search.nodes = 0;
                Search.Result v2 = Search.bestMoveParallelFirstMove(board.copy(), depth);
                System.out.printf("Erster Zug:   %s, %d Stellungen%n", v2, Search.nodes);
            }
            case "perft-stats" -> {
                Perft.statistic = true;
                Perft.staticConcurrentPerftStarter(board.copy(), depth);
                Perft.dynamicConcurrentPerftStarter(board.copy(), depth);
                Perft.statistic = false;
            }
            default -> usage("Unbekannter Befehl: " + args[0]);
        }
    }

    private static void usage(String error) {
        if (error != null) System.err.println(error);
        System.err.println(USAGE);
        System.exit(1);
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
