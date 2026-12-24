package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRoute;
import Model.dice.BoostDie;
import Model.dice.Die;
import Model.dice.StandardDie;
import Model.dice.UltraBoostDie;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.QuestionBank;
import Model.question.QuestionPicker;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.LongSupplier;

/**
 * Builds a {@link Game} for tests. A test sets only the parts it controls; the rest are the real
 * dice, clock and random sources. The board, routes and question bank are prepared by the same
 * {@link Game} methods that the app's constructor uses, unless a test replaces them with
 * {@link #board} or {@link #questions}.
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
    private QuestionBank questionBank;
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

    /** Checks and reads the bank as the app does. Without a bank or a picker, the game has no questions. */
    public GameBuilder questionBank(QuestionBank bank) {
        questionBank = bank;
        return this;
    }

    /** Uses this picker as it is, without the app's bank checks; for tests that fix the question order. */
    public GameBuilder questions(QuestionPicker questions) {
        this.questions = questions;
        return this;
    }

    public GameBuilder surpriseEvents(SurpriseEventSelector surpriseEvents) {
        this.surpriseEvents = surpriseEvents;
        return this;
    }

    public Game build() {
        return new Game(players, difficulty, standardDie, boostDie, ultraBoostDie, firstPlayerRandom,
                board != null ? board : Game.createBoard(difficulty, boardRandom),
                routes != null ? routes : Game.createRoutes(difficulty), clock, nanoTime,
                questionBank != null ? Game.pickerForGame(difficulty, questionBank) : questions, surpriseEvents);
    }
}
