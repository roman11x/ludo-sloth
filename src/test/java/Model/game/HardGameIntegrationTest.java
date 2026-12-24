package Model.game;

import Model.Difficulty;
import Model.board.*;
import Model.dice.*;
import Model.history.GameRecord;
import Model.history.HistoryReader;
import Model.history.HistoryWriter;
import Model.player.*;
import Model.question.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.Files;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class HardGameIntegrationTest {
    static final List<Question> QUESTIONS = Arrays.stream(QuestionDifficulty.values())
            .map(level -> new Question("Hard game bank: " + level, List.of("A", "B", "C", "D"), 0, level))
            .toList();
    static final QuestionBank BANK = () -> QUESTIONS;
    static final List<Player> PLAYERS = List.of(new Player("Green", PlayerColor.GREEN), new Player("Red", PlayerColor.RED));
    static final Piece GREEN = PLAYERS.getFirst().pieces().getFirst();

    static Random firstPlayer() {
        return new Random() { @Override public int nextInt(int bound) { return 0; } };
    }

    static Die sequence(int... faces) {
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int face : faces) queue.add(face);
        return () -> { assertFalse(queue.isEmpty(), "Unexpected extra die roll"); return queue.removeFirst(); };
    }

    static Game realBoard(long seed, Die standard, Die ultra, QuestionBank bank) {
        return new GameBuilder(PLAYERS).difficulty(Difficulty.HARD).standardDie(standard)
                .boostDie(() -> { throw new AssertionError("Hard must never roll Boost"); }).ultraBoostDie(ultra)
                .boardRandom(new Random(seed)).firstPlayerRandom(firstPlayer()).nanoTime(() -> 0L)
                .questions(new QuestionPicker(bank)).build();
    }

    static Game controlledBoard(Map<Integer, SquareType> tiles, int[] standardFaces, int[] ultraFaces,
                                AtomicLong nanos, int... eventDraws) {
        var routes = PlayerRouteFactory.createHard();
        Board board = new CopiedLayout(new HardLayout()) {
            @Override protected void placeSpecialSquares(Square[][] squares, Random random) {
                tiles.forEach((index, type) -> {
                    Position p = routes.get(PlayerColor.GREEN).positions().get(index);
                    assertEquals(SquareType.NORMAL, squares[p.row()][p.column()].type());
                    defineSquare(squares, p.row(), p.column(), type, SquareColor.NEUTRAL, SquareStatus.ACTIVE,
                            type == SquareType.QUESTION ? QuestionDifficulty.HARD : null);
                });
            }
        }.build(new Random(42));
        Die standard = sequence(standardFaces), ultra = sequence(ultraFaces);
        ArrayDeque<Integer> events = new ArrayDeque<>();
        for (int draw : eventDraws) events.add(draw);
        SurpriseEventSelector selector = new SurpriseEventSelector(new Random() {
            @Override public int nextInt(int bound) {
                assertEquals(100, bound); assertFalse(events.isEmpty(), "Unexpected surprise selection");
                return events.removeFirst();
            }
        });
        return new GameBuilder(PLAYERS).difficulty(Difficulty.HARD).standardDie(standard)
                .boostDie(() -> { throw new AssertionError("Hard must not use Boost"); }).ultraBoostDie(ultra)
                .firstPlayerRandom(firstPlayer()).board(board, routes).nanoTime(nanos::get)
                .questions(new QuestionPicker(BANK, new Random(42))).surpriseEvents(selector).build();
    }

    static Position at(Game game, int index) { return game.routes().get(PlayerColor.GREEN).positions().get(index); }
    static Position location(Game game, Piece piece) {
        return game.board().occupancy().entrySet().stream().filter(e -> e.getValue().contains(piece))
                .map(Map.Entry::getKey).findFirst().orElseThrow();
    }
    static void move(Game game, Piece piece, Position to) { game.board().movePiece(piece, location(game, piece), to); }
    private static long count(Board board, SquareType type) {
        long result = 0;
        for (int r = 0; r < Board.STORAGE_SIZE; r++) for (int c = 0; c < Board.STORAGE_SIZE; c++) {
            if (board.squareAt(new Position(r, c)).type() == type) result++;
        }
        return result;
    }
    private record Landing(long seed, int index) { }
    private static Landing findQuestion(QuestionDifficulty level) {
        var route = PlayerRouteFactory.createHard().get(PlayerColor.GREEN).positions();
        for (int seed = 0; seed < 100; seed++) {
            Board board = Board.createHard(new Random(seed));
            for (int i = 3; i < 182; i++) {
                if (board.squareAt(route.get(i)).questionDifficulty() == level) return new Landing(seed, i);
            }
        }
        throw new AssertionError("Missing reachable Hard question of level " + level);
    }

    @Test
    void realConstructionUsesHardGeometryRoutesAndOwnCastlesForEveryParticipantCombination() {
        var colors = List.of(PlayerColor.GREEN, PlayerColor.YELLOW, PlayerColor.BLUE, PlayerColor.RED);
        for (int mask = 0; mask < 16; mask++) {
            if (Integer.bitCount(mask) < 2) continue;
            List<Player> players = new ArrayList<>();
            for (int i = 0; i < colors.size(); i++) if ((mask & (1 << i)) != 0) {
                players.add(new Player(colors.get(i).name(), colors.get(i)));
            }
            Game game = new Game(players, Difficulty.HARD, BANK);
            players.clear();
            assertEquals(Difficulty.HARD, game.difficulty());
            assertEquals(Integer.bitCount(mask), game.players().size());
            assertEquals(12, count(game.board(), SquareType.PROTECTED));
            assertEquals(9, count(game.board(), SquareType.QUESTION));
            assertEquals(3, count(game.board(), SquareType.SURPRISE));
            for (PlayerColor color : PlayerColor.values()) {
                assertEquals(PlayerRouteFactory.createHard().get(color).positions(), game.routes().get(color).positions());
            }
            for (Player player : game.players()) for (Piece piece : player.pieces()) {
                Square square = game.board().squareAt(location(game, piece));
                assertEquals(SquareType.CASTLE, square.type());
                assertEquals(SquareColor.fromPlayerColor(player.color()), square.associatedColor());
            }
            assertEquals(Integer.bitCount(mask) * 4, game.board().occupancy().values().stream().mapToInt(List::size).sum());
            assertThrows(UnsupportedOperationException.class, () -> game.players().clear());
        }
    }

    @Test
    void hardRequiresABankWithAllLevelsBeforeAPlayableGameCanBeReturned() {
        assertThrows(NullPointerException.class, () -> new Game(PLAYERS, Difficulty.HARD, null));
        assertThrows(IllegalArgumentException.class, () -> new Game(PLAYERS, Difficulty.HARD, () -> List.of()));
        for (QuestionDifficulty missing : QuestionDifficulty.values()) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> new Game(PLAYERS, Difficulty.HARD,
                            () -> QUESTIONS.stream().filter(q -> q.difficulty() != missing).toList()));
            assertTrue(error.getMessage().contains(missing.name()));
        }
    }

    @Test
    void ordinaryHardRollsUseAllThirtySixStandardUltraCombinationsWithoutBeingSurpriseTurns() {
        for (int standardFace = 1; standardFace <= 6; standardFace++) for (int ultraFace = 1; ultraFace <= 6; ultraFace++) {
            int s = standardFace, u = ultraFace;
            Game game = realBoard(42, () -> s, () -> u, BANK);
            TurnRoll roll = game.roll();
            assertEquals(new DiceRoll(s, u, s * (u - 1)), roll.dice());
            assertFalse(roll.ultraBoost(), "Ordinary Hard dice must still count normal sixes");
            if (s == 6) assertEquals(4, game.legalMoves().size());
            else assertTrue(game.legalMoves().isEmpty(), "Distance alone cannot allow Castle exit");
        }
    }

    @Test
    void zeroDistanceDoesNotReactivateSurpriseButStandardSixStillAllowsCastleExitAndAnotherRoll() {
        Game game = controlledBoard(Map.of(6, SquareType.SURPRISE), new int[]{6, 2}, new int[]{1, 1}, new AtomicLong());
        move(game, GREEN, at(game, 6));
        AtomicInteger effects = new AtomicInteger();
        game.addListener(new GameListener() {
            @Override public void squareEffectRequired(PendingSquareEffect effect) { effects.incrementAndGet(); }
        });
        assertEquals(0, game.roll().dice().distance());
        assertEquals(3, game.legalMoves().size());
        assertTrue(game.legalMoves().stream().noneMatch(m -> m.piece().equals(GREEN)));
        Piece second = PLAYERS.getFirst().pieces().get(1);
        game.play(second);
        assertEquals(at(game, 0), location(game, second));
        assertEquals(PlayerColor.GREEN, game.turnManager().currentPlayer().color());
        assertEquals(0, effects.get());
        game.roll();
        assertTrue(game.legalMoves().isEmpty());
        assertEquals(PlayerColor.RED, game.turnManager().currentPlayer().color());
    }

    @Test
    void thirdOrdinarySixIsCancelledBeforeMovementEvenWhenUltraIsOne() {
        Game game = controlledBoard(Map.of(), new int[]{6, 6, 6}, new int[]{1, 1, 1}, new AtomicLong());
        game.roll(); game.play(PLAYERS.getFirst().pieces().get(0));
        game.roll(); game.play(PLAYERS.getFirst().pieces().get(1));
        var before = game.board().occupancy();
        assertTrue(game.roll().cancelled());
        assertEquals(before, game.board().occupancy());
        assertTrue(game.legalMoves().isEmpty());
        assertEquals(PlayerColor.RED, game.turnManager().currentPlayer().color());
    }

    @Test
    void realHardQuestionSquaresPickMatchingBankQuestionsAndMoveInBothDirections() {
        for (QuestionDifficulty level : QuestionDifficulty.values()) for (boolean correct : List.of(false, true)) {
            Landing landing = findQuestion(level);
            Game game = realBoard(landing.seed(), () -> 2, () -> 2, BANK);
            List<Question> asked = new ArrayList<>();
            game.addListener(new GameListener() {
                @Override public void questionRequired(long id, Player player, Piece piece, Question question) { asked.add(question); }
            });
            move(game, GREEN, at(game, landing.index() - 2));
            game.roll(); game.play(GREEN);
            assertEquals(TurnPhase.WAITING_FOR_EFFECT, game.turnManager().phase());
            assertEquals(List.of(QUESTIONS.get(level.ordinal())), asked);
            long id = game.pendingSquareEffect().orElseThrow().id();
            assertThrows(IllegalStateException.class, game::roll);
            assertEquals(correct, game.answerQuestion(id, correct ? 0 : 1));
            assertEquals(at(game, landing.index() + (correct ? level.steps() : -level.steps())), location(game, GREEN));
        }
    }

    @Test
    void realConstructionSnapshotsTheValidatedBankOnce() {
        Landing landing = findQuestion(QuestionDifficulty.HARD);
        List<Question> live = new ArrayList<>(QUESTIONS);
        AtomicInteger reads = new AtomicInteger();
        Game game = realBoard(landing.seed(), () -> 2, () -> 2, () -> { reads.incrementAndGet(); return live; });
        live.clear();
        move(game, GREEN, at(game, landing.index() - 2));
        game.roll(); game.play(GREEN);
        assertEquals(1, reads.get());
        assertEquals(QuestionDifficulty.HARD, game.pendingQuestion().orElseThrow().difficulty());
    }

    @Test
    void hardSurpriseQuestionSurpriseChainPausesOneTurnUntilEveryEffectIsResolved() {
        Game game = controlledBoard(Map.of(6, SquareType.SURPRISE, 3, SquareType.QUESTION),
                new int[]{2}, new int[]{2}, new AtomicLong(), 30, 20);
        move(game, GREEN, at(game, 4));
        game.roll(); game.play(GREEN);
        long first = game.pendingSquareEffect().orElseThrow().id();
        assertEquals(SurpriseEvent.MOVE_BACK_THREE, game.prepareSurpriseEffect(first).event());
        game.confirmSurpriseEffect(first);
        assertEquals(at(game, 3), location(game, GREEN));
        long question = game.pendingSquareEffect().orElseThrow().id();
        assertNotEquals(first, question);
        assertEquals(QuestionDifficulty.HARD, game.pendingQuestion().orElseThrow().difficulty());
        assertEquals(PlayerColor.GREEN, game.turnManager().currentPlayer().color());
        game.answerQuestion(question, 0);
        long last = game.pendingSquareEffect().orElseThrow().id();
        assertEquals(at(game, 6), location(game, GREEN));
        assertNotEquals(question, last);
        assertEquals(SurpriseEvent.RETURN_TO_CASTLE, game.prepareSurpriseEffect(last).event());
        game.confirmSurpriseEffect(last);
        assertEquals(SquareType.CASTLE, game.board().squareAt(location(game, GREEN)).type());
        assertTrue(game.pendingSquareEffect().isEmpty());
        assertEquals(PlayerColor.RED, game.turnManager().currentPlayer().color());
    }

    @Test
    void temporaryUltraTurnDoesNotCountOrResetOrdinaryHardSixesAndRestoresOrdinaryHardMode() {
        Game game = controlledBoard(Map.of(6, SquareType.SURPRISE),
                new int[]{6, 6, 6, 6}, new int[]{2, 1, 6, 1}, new AtomicLong(), 99);
        move(game, GREEN, at(game, 0));
        assertFalse(game.roll().ultraBoost()); game.play(GREEN);
        long id = game.pendingSquareEffect().orElseThrow().id();
        assertEquals(SurpriseEvent.EXTRA_ULTRA_TURN, game.prepareSurpriseEffect(id).event());
        game.confirmSurpriseEffect(id);
        assertTrue(game.turnManager().isUltraBoostTurn());
        assertTrue(game.roll().ultraBoost()); game.play(PLAYERS.getFirst().pieces().get(1));
        assertFalse(game.turnManager().isUltraBoostTurn());
        TurnRoll ordinary = game.roll();
        assertFalse(ordinary.ultraBoost());
        assertFalse(ordinary.cancelled());
        assertEquals(30, ordinary.dice().distance());
        game.play(GREEN);
        var before = game.board().occupancy();
        assertTrue(game.roll().cancelled());
        assertEquals(before, game.board().occupancy());
    }

    @Test
    void questionCaptureOccursBeforeTheQuestionAndIsNotUndoneByAWrongAnswer() {
        Game game = controlledBoard(Map.of(6, SquareType.QUESTION),
                new int[]{2}, new int[]{2}, new AtomicLong());
        Piece red = PLAYERS.get(1).pieces().getFirst();
        move(game, GREEN, at(game, 4)); move(game, red, at(game, 6));
        game.roll(); game.play(GREEN);
        assertEquals(SquareType.CASTLE, game.board().squareAt(location(game, red)).type());
        game.answerQuestion(game.pendingSquareEffect().orElseThrow().id(), 1);
        assertEquals(at(game, 3), location(game, GREEN));
        assertEquals(SquareType.CASTLE, game.board().squareAt(location(game, red)).type());
    }

    @Test
    void hardCompletionKeepsRankingDurationAndDifficultyInTheSavedHistory(@TempDir Path temp) throws Exception {
        AtomicLong nanos = new AtomicLong();
        Game game = controlledBoard(Map.of(), new int[]{3}, new int[]{6}, nanos);
        List<Piece> pieces = PLAYERS.getFirst().pieces();
        for (int i = 1; i < 4; i++) move(game, pieces.get(i), at(game, 187));
        move(game, GREEN, at(game, 184));
        nanos.set(61_000_000_000L);
        game.roll(); game.play(GREEN);
        assertTrue(game.isFinished());
        assertEquals(PLAYERS, game.ranking());
        assertEquals(Duration.ofSeconds(61), game.duration());
        GameRecord record = new GameRecord(game.difficulty(), game.startTime(),
                game.ranking().stream().map(Player::name).toList(), game.duration());
        Path history = temp.resolve("history.csv"); new HistoryWriter(history).saveRecord(record);
        assertTrue(Files.readAllLines(history).get(1).startsWith("1,hard,"));
        GameRecord stored = new HistoryReader(history).readAll().getFirst();
        assertEquals(Difficulty.HARD, stored.difficulty());
        assertEquals(record.rankedNames(), stored.rankedNames());
        assertEquals(record.duration(), stored.duration());
    }
}
