package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.dice.BoostDie;
import Model.dice.Die;
import Model.dice.StandardDie;
import Model.dice.UltraBoostDie;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.QuestionPicker;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.LongSupplier;

/**
 * Builds a {@link Game} for tests. A test sets only the parts it controls; the rest are the real
 * dice, board, clock and random sources. Without {@link #questions}, the game has no questions, so
 * it must not land on a question square.
 */
public final class GameBuilder {
    private final List<Player> players;
    private Difficulty difficulty = Difficulty.EASY;
    private Die standardDie = new StandardDie();
    private Die boostDie = new BoostDie();
    private Die ultraBoostDie = new UltraBoostDie();
    private Random boardRandom = new Random();
    private Random firstPlayerRandom = new Random();
    private Board board;
    private Map<PlayerColor, PlayerRoute> routes;
    private Clock clock = Clock.systemDefaultZone();
    private LongSupplier nanoTime = System::nanoTime;
    private QuestionPicker questions = new QuestionPicker(List::of);
    private SurpriseEventSelector surpriseEvents = new SurpriseEventSelector();

    public GameBuilder(List<Player> players) {
        this.players = players;
    }

    /** Easy unless set. */
    public GameBuilder difficulty(Difficulty difficulty) {
        this.difficulty = difficulty;
        return this;
    }

    public GameBuilder standardDie(Die die) {
        standardDie = die;
        return this;
    }

    public GameBuilder boostDie(Die die) {
        boostDie = die;
        return this;
    }

    public GameBuilder ultraBoostDie(Die die) {
        ultraBoostDie = die;
        return this;
    }

    /** Places the special squares; ignored when {@link #board} is set. */
    public GameBuilder boardRandom(Random random) {
        boardRandom = random;
        return this;
    }

    public GameBuilder firstPlayerRandom(Random random) {
        firstPlayerRandom = random;
        return this;
    }

    /** Makes the first player in clockwise order (green, yellow, blue, red) start. */
    public GameBuilder firstPlayerStarts() {
        return firstPlayerRandom(new Random() {
            @Override public int nextInt(int bound) { return 0; }
        });
    }

    /** Uses this board and these routes instead of the difficulty's own. */
    public GameBuilder board(Board board, Map<PlayerColor, PlayerRoute> routes) {
        this.board = board;
        this.routes = routes;
        return this;
    }

    public GameBuilder clock(Clock clock) {
        this.clock = clock;
        return this;
    }

    public GameBuilder nanoTime(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
        return this;
    }

    public GameBuilder questions(QuestionPicker questions) {
        this.questions = questions;
        return this;
    }

    public GameBuilder surpriseEvents(SurpriseEventSelector surpriseEvents) {
        this.surpriseEvents = surpriseEvents;
        return this;
    }

    public Game build() {
        Board gameBoard = board != null ? board : switch (difficulty) {
            case EASY -> Board.createEasy(boardRandom);
            case MEDIUM -> Board.createMedium(boardRandom);
            case HARD -> Board.createHard(boardRandom);
        };
        Map<PlayerColor, PlayerRoute> gameRoutes = routes != null ? routes : switch (difficulty) {
            case EASY -> PlayerRouteFactory.createEasy();
            case MEDIUM -> PlayerRouteFactory.createMedium();
            case HARD -> PlayerRouteFactory.createHard();
        };
        return new Game(players, difficulty, standardDie, boostDie, ultraBoostDie, firstPlayerRandom,
                gameBoard, gameRoutes, clock, nanoTime, questions, surpriseEvents);
    }
}
