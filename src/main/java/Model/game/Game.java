package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.Square;
import Model.dice.BoostDie;
import Model.dice.DiceStrategy;
import Model.dice.Die;
import Model.dice.EasyStrategy;
import Model.dice.MediumStrategy;
import Model.dice.StandardDie;
import Model.dice.UltraBoostDie;
import Model.dice.UltraBoostStrategy;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.player.PlayerSetup;
import Model.player.SetupValidator;
import Model.question.Question;
import Model.question.QuestionBank;
import Model.question.QuestionDifficulty;
import Model.question.QuestionPicker;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.function.LongSupplier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.function.Consumer;

/**
 * An initialized Easy, Medium or Hard game: board occupancy, participants, fixed routes and turns.
 * Uses the participants' existing pieces; it does not create another set of pieces.
 * Coordinates rolling, legal move selection, captures and turn transitions.
 *
 * <h2>How one turn flows</h2>
 * <ol>
 *   <li><b>Roll.</b> The UI calls {@link #roll()}. {@link TurnManager} rolls with the difficulty's
 *       dice and applies the sixes rule (FR-016); Game stores the legal moves for that roll
 *       ({@link #legalMoves()}). If there is none, the turn is completed straight away.</li>
 *   <li><b>Move.</b> The UI calls {@link #play(Piece)} with one of those pieces. Game moves it
 *       along its route and captures a lone opponent on an unprotected square (FR-041, FR-043).</li>
 *   <li><b>Landing effect.</b> If the piece lands on a question or surprise square, the turn
 *       pauses ({@link TurnPhase#WAITING_FOR_EFFECT}) and {@link SquareEffects} creates a
 *       {@link PendingSquareEffect} with an id. A question square announces
 *       {@link GameListener#questionRequired}; a surprise square announces
 *       {@link GameListener#squareEffectRequired}. The UI resolves it with that id:
 *       {@link #checkQuestionAnswer} to show feedback, then {@link #answerQuestion} (QST-005);
 *       or {@link #prepareSurpriseEffect} to see the event, then {@link #confirmSurpriseEffect}
 *       (SPC-001). If the effect moves the piece onto another special square, a new effect starts
 *       with a new id, with no limit on the chain (FR-064, SPC-008).</li>
 *   <li><b>Finish the turn.</b> Once no effect is pending, Game records a player whose four
 *       pieces finished (CMP-002), and TurnManager gives an extra turn after a six or passes the
 *       turn on. When all but one player have finished, the game ends and the last player is
 *       ranked last (CMP-003).</li>
 * </ol>
 *
 * <p>The events in {@link GameListener} (rolls, moves, captures, landing effects, finished
 * players, turn changes, game over) are announced to the listeners (Observer pattern) after the
 * board and turn state are updated. Not every call produces an event: for example,
 * {@link #prepareSurpriseEffect} only returns the selected event, so the caller reads it from the
 * return value. If a listener calls back into Game while it is being notified, the new
 * announcements are queued and delivered after the current ones.
 *
 * <h2>Which constructor to use</h2>
 * The app uses {@link #Game(List, Difficulty, QuestionBank)}. The package-private constructor takes
 * every part of the game, so tests can fix the dice, random sources, clock, board, questions and
 * surprise events; they use it through {@code GameBuilder} in the test folder, which prepares the
 * board, routes and question bank with the same methods as the app's constructor.
 */
public final class Game {
    private final Difficulty difficulty;
    private final Board board;
    private final List<Player> players;
    private final Map<PlayerColor, PlayerRoute> routes;
    private final TurnManager turnManager;
    private final MoveGenerator moveGenerator;
    private final MoveRules moveRules = new MoveRules();
    private final PieceMover pieceMover;
    private List<MoveCandidate> legalMoves = List.of();
    private final List<Player> ranking = new ArrayList<>();
    private final GameClock gameClock;
    private final GameEvents gameEvents = new GameEvents();
    private final SquareEffects squareEffects;

    /**
     * Creates a game with real dice, a new board and questions from the supplied bank.
     *
     * @param players two to four participants with unique names and colors
     * @param difficulty Easy, Medium or Hard
     * @param questionBank the questions; read once, so later bank changes apply from the next game.
     *                     It may be empty for Easy, which has no question squares
     * @throws NullPointerException if an argument is null
     * @throws IllegalArgumentException if the players are not a valid setup (FR-001, FR-002), or a
     *         Medium or Hard bank lacks any question difficulty
     */
    public Game(List<Player> players, Difficulty difficulty, QuestionBank questionBank) {
        this(players, difficulty, new StandardDie(), new BoostDie(), new UltraBoostDie(), new Random(),
                createBoard(difficulty, new Random()), createRoutes(difficulty), Clock.systemDefaultZone(), System::nanoTime,
                pickerForGame(difficulty, questionBank), new SurpriseEventSelector());
    }

    /**
     * Creates a game from the given parts, validates the setup (FR-005) and places all pieces in
     * their Castles (BRD-011).
     *
     * @param standardDie rolled on every turn, and for the "move an opponent back" surprise
     * @param boostDie the second die of ordinary Medium turns
     * @param ultraBoostDie the second die of Hard turns and of the surprise extra turn
     * @param firstPlayerRandom picks who starts
     * @param board an empty board
     * @param routes the board's route for each color
     * @param clock gives the start time shown in the history
     * @param nanoTime measures the elapsed time; must never go backwards
     */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Die boostDie, Die ultraBoostDie,
         Random firstPlayerRandom, Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock,
         LongSupplier nanoTime, QuestionPicker questionPicker, SurpriseEventSelector surpriseEventSelector) {
        this.difficulty = Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(clock, "clock");
        Objects.requireNonNull(nanoTime, "nanoTime");
        List<Player> participants = List.copyOf(players);
        Objects.requireNonNull(standardDie, "standardDie");
        Objects.requireNonNull(firstPlayerRandom, "firstPlayerRandom");
        List<PlayerSetup> setups = participants.stream()
                .map(player -> new PlayerSetup(player.name(), player.color())).toList();
        List<String> errors = SetupValidator.validate(setups, difficulty);
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException(String.join("; ", errors));
        }

        this.board = Objects.requireNonNull(board, "board");
        if (board.hasPieces()) throw new IllegalArgumentException("A new game requires an empty board");
        this.routes = Map.copyOf(routes);
        this.moveGenerator = new MoveGenerator(this.routes);
        DiceStrategy ultraBoostStrategy = new UltraBoostStrategy(standardDie, ultraBoostDie);
        DiceStrategy ordinaryStrategy = ordinaryDiceFor(difficulty, standardDie, boostDie, ultraBoostStrategy);
        this.turnManager = new TurnManager(participants, ordinaryStrategy, firstPlayerRandom, ultraBoostStrategy);
        this.players = turnManager.players();
        this.pieceMover = new PieceMover(board, moveRules);
        pieceMover.placeInCastles(this.players);
        this.squareEffects = new SquareEffects(board, this.routes, moveGenerator, moveRules, pieceMover,
                standardDie, questionPicker, surpriseEventSelector);
        // Start only when setup, piece placement and first-player selection are complete.
        this.gameClock = new GameClock(clock, nanoTime);
    }

    /**
     * Reads the bank once, so the questions that are checked are the ones the game asks.
     *
     * @throws IllegalArgumentException if a Medium or Hard bank lacks any question difficulty
     */
    static QuestionPicker pickerForGame(Difficulty difficulty, QuestionBank bank) {
        List<Question> questions = List.copyOf(Objects.requireNonNull(bank, "questionBank").allQuestions());
        if (difficulty != Difficulty.EASY) {
            for (QuestionDifficulty level : QuestionDifficulty.values()) {
                if (questions.stream().noneMatch(question -> question.difficulty() == level)) {
                    throw new IllegalArgumentException(difficulty + " question bank has no questions for " + level);
                }
            }
        }
        return new QuestionPicker(() -> questions);
    }

    private static DiceStrategy ordinaryDiceFor(Difficulty difficulty, Die standardDie, Die boostDie,
                                               DiceStrategy ultraBoostStrategy) {
        return switch (difficulty) {
            case EASY -> new EasyStrategy(standardDie);
            case MEDIUM -> new MediumStrategy(standardDie, boostDie);
            case HARD -> ultraBoostStrategy;
        };
    }

    /** The difficulty's own board; {@code random} places its special squares. */
    static Board createBoard(Difficulty difficulty, Random random) {
        return switch (Objects.requireNonNull(difficulty, "difficulty")) {
            case EASY -> Board.createEasy(random);
            case MEDIUM -> Board.createMedium(random);
            case HARD -> Board.createHard(random);
        };
    }

    static Map<PlayerColor, PlayerRoute> createRoutes(Difficulty difficulty) {
        return switch (difficulty) {
            case EASY -> PlayerRouteFactory.createEasy();
            case MEDIUM -> PlayerRouteFactory.createMedium();
            case HARD -> PlayerRouteFactory.createHard();
        };
    }

    /**
     * Rolls for the current player on the shared computer, then computes and
     * stores legal moves for that roll. No piece is moved here. A cancelled
     * third six must not generate moves. If no legal move exists, the roll is
     * resolved immediately using the normal turn/extra-turn rules.
     *
     * @return the roll; {@link TurnRoll#cancelled()} is true for a third six
     * @throws IllegalStateException if the turn is not waiting for a roll
     */
    public TurnRoll roll() {
        PlayerColor player = turnManager.currentPlayer().color();
        // Validate and roll before changing pending moves: a rejected second
        // roll must leave the original choices intact.
        Player roller = turnManager.currentPlayer();
        TurnRoll result = turnManager.roll(player);
        legalMoves = List.of();
        if (!result.cancelled()) {
            List<MoveCandidate> candidates = moveGenerator.generate(board, player, result.dice());
            legalMoves = moveRules.legalMoves(board, candidates);
            if (legalMoves.isEmpty()) {
                turnManager.completeTurn(player);
            }
        }

        List<Consumer<GameListener>> events = new ArrayList<>();
        events.add(listener -> listener.rolled(roller, result));
        if (turnManager.phase() == TurnPhase.WAITING_FOR_ROLL) {
            Player next = turnManager.currentPlayer();
            events.add(listener -> listener.turnPassed(next));
        }
        gameEvents.publish(events);
        return result;
    }

    /**
     * Executes this piece's stored legal move for the current roll. The caller
     * chooses a piece, never an arbitrary destination or path. Invalid choices
     * leave occupancy, pending moves and the turn unchanged.
     * After the move, the turn either pauses for a landing effect or finishes (see the class
     * description).
     *
     * @param piece one of the pieces in {@link #legalMoves()}
     * @return the move that was made
     * @throws IllegalArgumentException if the piece isn't the active player's or has no legal move
     *         for this roll
     * @throws IllegalStateException if the turn is not waiting for a move, or the board changed since
     *         the roll
     */
    public MoveCandidate play(Piece piece) {
        Objects.requireNonNull(piece, "piece");
        Player activePlayer = turnManager.currentPlayer();
        PlayerColor player = activePlayer.color();
        turnManager.requireCanMove(player, piece);
        MoveCandidate move = legalMoves.stream()
                .filter(candidate -> candidate.piece().equals(piece))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Piece has no legal move for this roll"));
        // Board is currently exposed for setup/inspection; reject a stale source
        // or a newly blocked path before changing any occupancy.
        if (!moveRules.isLegalMove(board, piece, move.source(), move.path())) {
            throw new IllegalStateException("The stored move no longer matches the board");
        }
        List<Consumer<GameListener>> events = new ArrayList<>();
        announceMove(activePlayer, move, pieceMover.move(move), events);
        legalMoves = List.of();
        continueAfterLanding(piece, events);
        gameEvents.publish(events);
        return move;
    }

    /** Request one effect at a time; continuing with a new landing imposes no chain-length cap. */
    private void continueAfterLanding(Piece piece, List<Consumer<GameListener>> events) {
        Square destination = board.squareAt(pieceMover.positionOf(piece));
        if (!SquareEffects.hasEffect(destination)) {
            finishTurn(events);
            return;
        }
        turnManager.pauseForEffect();
        PendingSquareEffect effect = squareEffects.begin(turnManager.currentPlayer(), piece, destination);
        squareEffects.question().ifPresentOrElse(
                question -> events.add(listener ->
                        listener.questionRequired(effect.id(), effect.player(), piece, question)),
                () -> events.add(listener -> listener.squareEffectRequired(effect)));
    }

    /** Shared completion path, reached only after all landing effects have resolved. */
    private void finishTurn(List<Consumer<GameListener>> events) {
        Player activePlayer = turnManager.currentPlayer();
        recordPlayerCompletion(activePlayer, events);
        turnManager.completeTurn(activePlayer.color(), hasFinished(activePlayer));
        if (isFinished()) {
            gameClock.stop();
            // The remaining participant is last, without moving their pieces
            // or claiming that all four of them reached Finish.
            Player last = players.stream().filter(participant -> !ranking.contains(participant))
                    .findFirst().orElseThrow();
            ranking.add(last);
            List<Player> finalRanking = ranking();
            events.add(listener -> listener.gameOver(finalRanking));
        } else {
            Player next = turnManager.currentPlayer();
            events.add(listener -> listener.turnPassed(next));
        }
    }

    /** A chained effect may finish an opponent's piece while the original player owns the turn. */
    private void recordPlayerCompletion(Player player, List<Consumer<GameListener>> events) {
        if (hasFinished(player) && !ranking.contains(player)) {
            turnManager.recordFinishedPlayer(player.color());
            ranking.add(player);
            int place = ranking.size();
            events.add(listener -> listener.playerFinished(player, place));
        }
    }

    /**
     * Select once on presentation; retries/reopening the same pending landing return the same event.
     * The event is drawn with the SPC-001 probabilities; for "back three", the result already
     * holds how far the piece can really go back.
     *
     * @param requestId the id of the pending surprise square
     * @return the selected event for this landing
     * @throws IllegalStateException if no effect with this id is pending
     * @throws IllegalArgumentException if the pending square is not a surprise
     */
    public PendingSurpriseEffect prepareSurpriseEffect(long requestId) {
        return squareEffects.prepareSurprise(requestId);
    }

    /**
     * Continue confirms the cached event, never a new UI-supplied event or destination.
     *
     * @param requestId the id of the pending surprise square
     * @return the move the event caused, or empty if it moved nothing or waits for an opponent choice
     * @throws IllegalStateException if {@link #prepareSurpriseEffect} wasn't called for this id
     */
    public Optional<MoveCandidate> confirmSurpriseEffect(long requestId) {
        return carryOut(squareEffects.confirmSurprise(requestId, unfinishedPlayers()));
    }

    /**
     * Staged UI variant: an impossible opponent event remains paused until Continue acknowledges it.
     *
     * @param requestId the id of the pending surprise square
     * @param color the opponent the triggering player chose (SPC-002)
     * @return the updated choice, or empty if no opponent can move back (SPC-003)
     * @throws IllegalStateException if the selected event is not "move an opponent back"
     */
    public Optional<PendingOpponentMove> chooseSurpriseOpponent(long requestId, PlayerColor color) {
        squareEffects.requireOpponentEvent(requestId);
        EffectResult result = squareEffects.chooseOpponent(requestId, color);
        carryOut(result);
        return result instanceof EffectResult.ChoiceRequired(PendingOpponentMove choice)
                ? Optional.of(choice) : Optional.empty();
    }

    /**
     * Moves the chosen opponent piece back, for the staged surprise screens (SPC-002).
     *
     * @param requestId the id of the pending surprise square
     * @param piece one of the eligible pieces of the chosen opponent
     * @return the backward move that was made
     * @throws IllegalStateException if the selected event is not "move an opponent back"
     */
    public MoveCandidate playSurpriseOpponentPiece(long requestId, Piece piece) {
        squareEffects.requireOpponentEvent(requestId);
        return carryOut(squareEffects.moveOpponentPiece(requestId, piece)).orElseThrow();
    }

    /** @return the question waiting for an answer, or empty if none is */
    public Optional<Question> pendingQuestion() {
        return squareEffects.question();
    }

    /**
     * @return the Standard roll of an opponent-backward surprise that was cancelled because no
     *         opponent could move (SPC-003), shown before Continue; empty otherwise
     */
    public OptionalInt opponentCancellationRoll() {
        return squareEffects.cancelledRoll();
    }

    /** Read-only input state; absent after movement or cancellation, including between chained effects. */
    public Optional<PendingOpponentMove> pendingOpponentMove() {
        return squareEffects.opponentChoice();
    }

    /** The pending request remains stable until accepted; no timeout is imposed. */
    public Optional<PendingSquareEffect> pendingSquareEffect() {
        return squareEffects.pending();
    }

    /**
     * Checks the selected answer without moving the piece or advancing the effect chain.
     * The UI can display feedback before Continue calls {@link #answerQuestion(long, int)}.
     * @param id the pending question effect identifier
     * @param answerIndex the selected answer, indexed from zero
     * @return whether the selected answer is correct
     * @throws IllegalStateException if no matching question is pending
     * @throws IllegalArgumentException if the answer index is out of range
     */
    public boolean checkQuestionAnswer(long id, int answerIndex) {
        return squareEffects.isCorrect(id, answerIndex);
    }

    /**
     * Checks an answer to the pending question and resolves its square effect.
     * A correct answer moves the landing piece forward, while an incorrect answer
     * moves it backward. The number of squares moved is determined by the question
     * difficulty (QST-005), and the normal movement rules apply (FR-063), so a blocked piece may
     * move less or not at all. The return value reports only whether the answer was right.
     * <p>
     * After this call the effect is resolved: a landing on another special square starts a new
     * effect, otherwise the turn finishes.
     *
     * @param id the identifier of the pending square effect
     * @param answerIndex the index of the selected answer, zero-based (the screen's choice minus 1)
     * @return {@code true} if the selected answer is correct; {@code false} otherwise
     * @throws IllegalStateException if {@code id} does not identify the pending effect
     *                               or there is no pending question
     * @throws IllegalArgumentException if {@code answerIndex} is outside the available
     *                                  answer range
     */
    public boolean answerQuestion(long id, int answerIndex) {
        boolean correct = squareEffects.isCorrect(id, answerIndex);
        carryOut(squareEffects.answer(id, answerIndex));
        return correct;
    }

    // Direct access to the effects, for tests that choose the event themselves

    Optional<MoveCandidate> resolveSurpriseEffect(long requestId, SurpriseEvent event) {
        return carryOut(squareEffects.resolveSurprise(requestId, event, unfinishedPlayers()));
    }

    PendingOpponentMove beginOpponentBackward(long requestId) {
        EffectResult.ChoiceRequired result = squareEffects.beginOpponentChoice(requestId, unfinishedPlayers());
        carryOut(result);
        return result.choice();
    }

    /** Like {@link #chooseSurpriseOpponent}, but a cancelled event ends at once, without Continue. */
    Optional<PendingOpponentMove> chooseOpponent(long requestId, PlayerColor color) {
        EffectResult result = squareEffects.chooseOpponent(requestId, color);
        if (result instanceof EffectResult.Cancelled cancelled) {
            List<Consumer<GameListener>> events = new ArrayList<>();
            events.add(listener -> listener.opponentMoveCancelled(cancelled.effect(), cancelled.roll()));
            completeEffect(squareEffects.endCancelled(requestId), events);
            return Optional.empty();
        }
        carryOut(result);
        return Optional.of(((EffectResult.ChoiceRequired) result).choice());
    }

    MoveCandidate playOpponentPiece(long requestId, Piece piece) {
        return carryOut(squareEffects.moveOpponentPiece(requestId, piece)).orElseThrow();
    }

    /** Moves the landing piece, forward for positive steps and backward for negative. */
    Optional<MoveCandidate> resolveSquareEffect(long requestId, int steps) {
        PendingSquareEffect effect = squareEffects.pending()
                .orElseThrow(() -> new IllegalStateException("No matching pending square effect"));
        return resolveSquareEffect(requestId, effect.piece(), steps);
    }

    Optional<MoveCandidate> resolveSquareEffect(long requestId, Piece affectedPiece, int steps) {
        pieceOwner(affectedPiece); // Rejects a piece of a color that isn't playing before anything moves.
        return carryOut(squareEffects.moveBySteps(requestId, affectedPiece, steps));
    }

    /**
     * Announces what an effect did. The turn continues only if the effect is over; otherwise it stays
     * paused for the player's choice or Continue.
     *
     * @return the move the effect made, if any
     */
    private Optional<MoveCandidate> carryOut(EffectResult result) {
        return switch (result) {
            case EffectResult.Completed completed -> completeEffect(completed, new ArrayList<>());
            case EffectResult.ChoiceRequired(PendingOpponentMove choice) -> {
                gameEvents.publish(List.of(listener -> listener.opponentMoveRequired(choice)));
                yield Optional.empty();
            }
            case EffectResult.Cancelled(PendingSquareEffect effect, int roll) -> {
                gameEvents.publish(List.of(listener -> listener.opponentMoveCancelled(effect, roll)));
                yield Optional.empty();
            }
        };
    }

    /**
     * Resumes the turn after an effect. The order matters: a turn effect is scheduled while the turn is
     * still paused, and a player who just finished is ranked before the next effect or turn begins.
     */
    private Optional<MoveCandidate> completeEffect(EffectResult.Completed result, List<Consumer<GameListener>> events) {
        Player owner = pieceOwner(result.piece());
        result.move().ifPresent(move -> announceMove(owner, move, result.capture(), events));
        PlayerColor activePlayer = turnManager.currentPlayer().color();
        switch (result.turnEffect()) {
            case SKIP_NEXT_TURN -> turnManager.skipNextTurn(activePlayer);
            case EXTRA_ULTRA_BOOST_TURN -> turnManager.grantUltraBoostTurn(activePlayer);
            case NONE -> { }
        }
        turnManager.resumeAfterEffect();
        recordPlayerCompletion(owner, events);
        if (result.move().isPresent()) continueAfterLanding(result.piece(), events);
        else finishTurn(events);
        gameEvents.publish(events);
        return result.move();
    }

    private List<Player> unfinishedPlayers() {
        return players.stream().filter(player -> !hasFinished(player)).toList();
    }

    private Player pieceOwner(Piece piece) {
        return players.stream().filter(player -> player.pieces().contains(piece)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Piece does not belong to a participant"));
    }

    /** Registers {@code listener} to be notified after each accepted change; adding it twice has no effect. */
    public void addListener(GameListener listener) {
        gameEvents.add(listener);
    }

    /** Stops notifying {@code listener}; does nothing if it is not registered. */
    public void removeListener(GameListener listener) {
        gameEvents.remove(listener);
    }

    /** Adds a move's events: the move first, then the capture if there was one. */
    private void announceMove(Player mover, MoveCandidate move, Optional<PieceMover.Capture> capture,
                              List<Consumer<GameListener>> events) {
        events.add(listener -> listener.pieceMoved(mover, move));
        capture.ifPresent(taken -> {
            Player owner = pieceOwner(taken.piece());
            events.add(listener -> listener.pieceCaptured(owner, taken.piece(), taken.castleSlot()));
        });
    }

    /** Wall-clock timestamp for display/history; it is not used to measure elapsed time. */
    public LocalDateTime startTime() {
        return gameClock.startTime();
    }

    /** Live elapsed duration while playing; a fixed value after game completion. */
    public Duration duration() {
        return gameClock.duration();
    }

    /** Derives completion from board occupancy rather than a second piece-state flag. */
    public boolean hasFinished(Player player) {
        Objects.requireNonNull(player, "player");
        if (!players.contains(player)) {
            throw new IllegalArgumentException("Player does not participate in this game");
        }
        Position finish = routes.get(player.color()).finish();
        return board.piecesAt(finish).containsAll(player.pieces());
    }

    /** @return true once all but one player have finished (CMP-003) */
    public boolean isFinished() {
        return turnManager.phase() == TurnPhase.GAME_OVER;
    }

    /** Finish order so far; once over, also includes the last unfinished participant. */
    public List<Player> ranking() {
        return List.copyOf(ranking);
    }

    /** Read-only choices from the most recent roll, empty initially or with no move. */
    public List<MoveCandidate> legalMoves() {
        return legalMoves;
    }

    /** The difficulty chosen when this game was created. */
    public Difficulty difficulty() {
        return difficulty;
    }

    /** @return this game's board, for reading piece positions; change it only through Game */
    public Board board() {
        return board;
    }

    /** The same participants and clockwise order used by the turn manager. */
    public List<Player> players() {
        return players;
    }

    /** Fixed routes for all four colors, including colors not participating. */
    public Map<PlayerColor, PlayerRoute> routes() {
        return routes;
    }

    /** @return the turn state: active player, phase and roll; change it only through Game */
    public TurnManager turnManager() {
        return turnManager;
    }
}
