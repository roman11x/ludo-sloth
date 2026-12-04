package Model.game;

import Model.Difficulty;
import Model.board.Board;
import Model.board.PlayerRoute;
import Model.board.PlayerRouteFactory;
import Model.board.Position;
import Model.board.Square;
import Model.board.SquareColor;
import Model.board.SquareStatus;
import Model.board.SquareType;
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
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.function.Consumer;

/**
 * An initialized Easy or Medium game: board occupancy, participants, fixed routes and turns.
 * Uses the participants' existing pieces; it does not create another set of pieces.
 * Coordinates rolling, legal move selection, captures and turn transitions.
 * Connecting the UI is a separate implementation step.
 */
public final class Game {
    private final Difficulty difficulty;
    private final Board board;
    private final List<Player> players;
    private final Map<PlayerColor, PlayerRoute> routes;
    private final TurnManager turnManager;
    private final MoveGenerator moveGenerator;
    private final Die standardDie;
    private final MoveRules moveRules = new MoveRules();
    private List<MoveCandidate> legalMoves = List.of();
    private final List<Player> ranking = new ArrayList<>();
    private final LocalDateTime startTime;
    private final LongSupplier nanoTime;
    private final long startedAtNanos;
    private Duration finalDuration;
    private final List<GameListener> listeners = new ArrayList<>();
    private PendingSquareEffect pendingSquareEffect;
    private Question pendingQuestion;
    private PendingSurpriseEffect pendingSurpriseEffect;
    private Integer pendingOpponentCancellation;
    private final SurpriseEventSelector surpriseEventSelector;
    private PendingOpponentMove pendingOpponentMove;
    private long nextEffectId;
    private final Deque<NotificationBatch> notificationQueue = new ArrayDeque<>();
    private boolean notifying;
    private final QuestionPicker questionPicker;
    /** Bank for games created without one (Easy games, tests, previews): no questions, nothing readable in the JAR. */
    private static final QuestionBank NO_QUESTIONS = () -> List.of();

    private record NotificationBatch(List<Consumer<GameListener>> events, List<GameListener> recipients) { }


    public Game(List<Player> players) {
        this(players, Difficulty.EASY);
    }

    /**
     * Whether this difficulty is implemented. Easy and Medium are supported; Hard is not yet.
     * Medium additionally requires a question bank containing every question difficulty.
     */
    public static boolean isSupported(Difficulty difficulty) {
        Objects.requireNonNull(difficulty, "difficulty");
        return difficulty == Difficulty.EASY || difficulty == Difficulty.MEDIUM;
    }

    /**
     * Creates an Easy game without a question bank.
     * @throws IllegalArgumentException if Medium is requested without a bank, or Hard is requested
     * @see #Game(List, Difficulty, QuestionBank)
     */
    public Game(List<Player> players, Difficulty difficulty) {
        this(players, difficulty, new StandardDie(), new Random(), new Random());
    }

    /**
     * Creates a game whose questions come from the supplied bank; each game gets its own picker.
     * @throws NullPointerException if the bank is null
     * @throws IllegalArgumentException if a Medium bank lacks any question difficulty
     */
    public Game(List<Player> players, Difficulty difficulty, QuestionBank questionBank) {
        this(players, difficulty, new StandardDie(), new Random(), new Random(),
                Clock.systemDefaultZone(), System::nanoTime, questionBank);
    }

    /** Separate random sources allow reproducible layouts and first-player tests. */
    public Game(List<Player> players, Die standardDie,
                Random boardRandom, Random firstPlayerRandom) {
        this(players, Difficulty.EASY, standardDie, boardRandom, firstPlayerRandom);
    }

    /**
     * Creates an Easy game with controlled Standard dice and random sources.
     * @throws IllegalArgumentException if a difficulty requiring a bank is requested
     */
    public Game(List<Player> players, Difficulty difficulty, Die standardDie,
                Random boardRandom, Random firstPlayerRandom) {
        this(players, difficulty, standardDie, boardRandom, firstPlayerRandom,
                Clock.systemDefaultZone(), System::nanoTime);
    }

    /** Package-visible clock injection for tests; elapsed time must be monotonic. */
    Game(List<Player> players, Die standardDie, Random boardRandom,
         Random firstPlayerRandom, Clock clock, LongSupplier nanoTime) {
        this(players, Difficulty.EASY, standardDie, boardRandom, firstPlayerRandom, clock, nanoTime);
    }

    Game(List<Player> players, Difficulty difficulty, Die standardDie, Random boardRandom,
         Random firstPlayerRandom, Clock clock, LongSupplier nanoTime) {
        this(players, difficulty, standardDie, boardRandom, firstPlayerRandom, clock, nanoTime,
                bankForQuestionlessGame(difficulty));
    }

    /** Builds the difficulty's own board and routes; questions come from {@code questionBank}. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Random boardRandom,
         Random firstPlayerRandom, Clock clock, LongSupplier nanoTime, QuestionBank questionBank) {
        this(players, difficulty, standardDie, new BoostDie(), boardRandom, firstPlayerRandom,
                clock, nanoTime, questionBank);
    }

    /** Same bank/board construction as Setup, with controlled dice and randomness for tests. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Die boostDie, Random boardRandom,
         Random firstPlayerRandom, Clock clock, LongSupplier nanoTime, QuestionBank questionBank) {
        this(players, difficulty, standardDie, boostDie, firstPlayerRandom,
                initialBoard(difficulty, boardRandom), initialRoutes(difficulty), clock, nanoTime,
                new UltraBoostStrategy(standardDie, new UltraBoostDie()), pickerForGame(difficulty, questionBank));
    }

    /** Injected layout for effect tests; normal setup builds the difficulty's own board and routes. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime) {
        this(players, difficulty, standardDie, firstPlayerRandom, board, routes, clock, nanoTime,
                new QuestionPicker(NO_QUESTIONS));
    }

    /** Reproducible special turns, with default Boost for ordinary Medium turns. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime,
         DiceStrategy ultraBoostStrategy) {
        this(players, difficulty, standardDie, new BoostDie(), firstPlayerRandom,
                board, routes, clock, nanoTime, ultraBoostStrategy);
    }

    /** Controlled Boost for ordinary turns; special turns still use Standard and UltraBoost. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Die boostDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime) {
        this(players, difficulty, standardDie, boostDie, firstPlayerRandom, board, routes, clock, nanoTime,
                new UltraBoostStrategy(standardDie, new UltraBoostDie()));
    }

    /** Game selects the ordinary strategy by difficulty; the special strategy never replaces it. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Die boostDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime,
         DiceStrategy ultraBoostStrategy) {
        this(players, difficulty, standardDie, boostDie, firstPlayerRandom, board, routes, clock, nanoTime,
                ultraBoostStrategy, new QuestionPicker(NO_QUESTIONS));
    }

    /** Keeps the question-logic branch's injectable picker constructor compatible. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime,
         QuestionPicker questionPicker) {
        this(players, difficulty, standardDie, new BoostDie(), firstPlayerRandom, board, routes, clock, nanoTime,
                new UltraBoostStrategy(standardDie, new UltraBoostDie()), questionPicker);
    }

    Game(List<Player> players, Difficulty difficulty, Die standardDie, Die boostDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime,
         DiceStrategy ultraBoostStrategy, QuestionPicker questionPicker) {
        this(players, difficulty, standardDie, boostDie, firstPlayerRandom, board, routes, clock, nanoTime,
                ultraBoostStrategy, questionPicker, new SurpriseEventSelector());
    }

    /** Controlled event selection for complete Model/Controller integration tests. */
    Game(List<Player> players, Difficulty difficulty, Die standardDie, Die boostDie, Random firstPlayerRandom,
         Board board, Map<PlayerColor, PlayerRoute> routes, Clock clock, LongSupplier nanoTime,
         DiceStrategy ultraBoostStrategy, QuestionPicker questionPicker, SurpriseEventSelector surpriseEventSelector) {
        this.surpriseEventSelector = Objects.requireNonNull(surpriseEventSelector, "surpriseEventSelector");
        this.difficulty = Objects.requireNonNull(difficulty, "difficulty");
        Objects.requireNonNull(clock, "clock");
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        List<Player> participants = List.copyOf(players);
        this.standardDie = Objects.requireNonNull(standardDie, "standardDie");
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
        DiceStrategy ordinaryStrategy = ordinaryDiceFor(difficulty, standardDie, boostDie);
        this.turnManager = new TurnManager(participants, ordinaryStrategy, firstPlayerRandom, ultraBoostStrategy);
        this.players = turnManager.players();
        placeInitialPieces();
        // Start only when setup, piece placement and first-player selection are complete.
        this.startTime = LocalDateTime.now(clock);
        this.startedAtNanos = this.nanoTime.getAsLong();
        this.questionPicker = Objects.requireNonNull(questionPicker, "questionPicker");
    }

    private static QuestionBank bankForQuestionlessGame(Difficulty difficulty) {
        requireSupported(difficulty);
        if (difficulty == Difficulty.MEDIUM) {
            throw new IllegalArgumentException("Medium games require a question bank");
        }
        return NO_QUESTIONS;
    }

    private static QuestionPicker pickerForGame(Difficulty difficulty, QuestionBank bank) {
        // Snapshot once: validate exactly the questions that this game's picker will use.
        List<Question> questions = List.copyOf(Objects.requireNonNull(bank, "questionBank").allQuestions());
        if (difficulty == Difficulty.MEDIUM) {
            for (QuestionDifficulty level : QuestionDifficulty.values()) {
                if (questions.stream().noneMatch(question -> question.difficulty() == level)) {
                    throw new IllegalArgumentException("Medium question bank has no questions for " + level);
                }
            }
        }
        return new QuestionPicker(() -> questions);
    }

    private static DiceStrategy ordinaryDiceFor(Difficulty difficulty, Die standardDie, Die boostDie) {
        return switch (difficulty) {
            case EASY -> new EasyStrategy(standardDie);
            case MEDIUM -> new MediumStrategy(standardDie, boostDie);
            case HARD -> throw new IllegalArgumentException("Unsupported game difficulty: " + difficulty);
        };
    }

    private static Board initialBoard(Difficulty difficulty, Random random) {
        Objects.requireNonNull(random, "boardRandom");
        requireSupported(difficulty);
        return difficulty == Difficulty.MEDIUM ? Board.createMedium(random) : Board.createEasy(random);
    }

    private static Map<PlayerColor, PlayerRoute> initialRoutes(Difficulty difficulty) {
        requireSupported(difficulty);
        return difficulty == Difficulty.MEDIUM ? PlayerRouteFactory.createMedium() : PlayerRouteFactory.createEasy();
    }

    private static void requireSupported(Difficulty difficulty) {
        if (!isSupported(difficulty)) {
            throw new IllegalArgumentException("Unsupported game difficulty: " + difficulty
                    + "; currently only EASY and MEDIUM are supported");
        }
    }

    private void placeInitialPieces() {
        for (Player player : players) {
            List<Position> slots = activeCastleSlots(player.color());
            if (slots.size() != player.pieces().size()) {
                throw new IllegalStateException("Castle must have one active slot per piece");
            }
            for (int i = 0; i < player.pieces().size(); i++) {
                board.placePiece(player.pieces().get(i), slots.get(i));
            }
        }
    }

    /** Derives starting locations from square definitions, in row/column order. */
    private List<Position> activeCastleSlots(PlayerColor color) {
        List<Position> slots = new ArrayList<>();
        SquareColor castleColor = SquareColor.fromPlayerColor(color);
        for (int row = 0; row < Board.STORAGE_SIZE; row++) {
            for (int column = 0; column < Board.STORAGE_SIZE; column++) {
                Square square = board.squareAt(new Position(row, column));
                if (square.type() == SquareType.CASTLE
                        && square.status() == SquareStatus.ACTIVE
                        && square.associatedColor() == castleColor) {
                    slots.add(square.position());
                }
            }
        }
        return slots;
    }

    /**
     * Rolls for the current player on the shared computer, then computes and
     * stores legal moves for that roll. No piece is moved here. A cancelled
     * third six must not generate moves. If no legal move exists, the roll is
     * resolved immediately using the normal turn/extra-turn rules.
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
        notifyListeners(events);
        return result;
    }

    /**
     * Executes this piece's stored legal move for the current roll. The caller
     * chooses a piece, never an arbitrary destination or path. Invalid choices
     * leave occupancy, pending moves and the turn unchanged.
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
        applyMove(activePlayer, move, events);
        legalMoves = List.of();
        continueAfterLanding(piece, events);
        notifyListeners(events);
        return move;
    }

    /** Request one effect at a time; continuing with a new landing imposes no chain-length cap. */
    private void continueAfterLanding(Piece piece, List<Consumer<GameListener>> events) {
        Position position = piecePosition(piece);
        Square destination = board.squareAt(position);
        if (destination.type() == SquareType.QUESTION || destination.type() == SquareType.SURPRISE) {
            pendingSquareEffect = new PendingSquareEffect(++nextEffectId,
                    turnManager.currentPlayer(), piece, destination);
            turnManager.pauseForEffect();
            PendingSquareEffect request = pendingSquareEffect;
            if (destination.type() == SquareType.QUESTION) {
                Question question = questionPicker.pickQuestion(destination.questionDifficulty());
                pendingQuestion = question;
                events.add(listener -> listener.questionRequired(request.id(), request.player(), piece, question));
            } else {
                events.add(listener -> listener.squareEffectRequired(request));
            }
        } else {
            finishTurn(events);
        }
    }

    /** Shared completion path, reached only after all landing effects have resolved. */
    private void finishTurn(List<Consumer<GameListener>> events) {
        Player activePlayer = turnManager.currentPlayer();
        recordPlayerCompletion(activePlayer, events);
        turnManager.completeTurn(activePlayer.color(), hasFinished(activePlayer));
        if (isFinished()) {
            finalDuration = elapsedDuration();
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

    /** Select once on presentation; retries/reopening the same pending landing return the same event. */
    public PendingSurpriseEffect prepareSurpriseEffect(long requestId) {
        PendingSquareEffect request = requirePendingEffect(requestId);
        requirePendingLanding(request);
        if (request.square().type() != SquareType.SURPRISE) {
            throw new IllegalArgumentException("The pending square is not a Surprise");
        }
        if (pendingSurpriseEffect == null) {
            SurpriseEvent event = surpriseEventSelector.select();
            int steps = event == SurpriseEvent.MOVE_BACK_THREE
                    ? moveGenerator.generateBackward(board, request.piece(), 3)
                        .flatMap(move -> moveRules.legalEventMove(board, move)).map(move -> move.path().size()).orElse(0)
                    : 0;
            pendingSurpriseEffect = new PendingSurpriseEffect(request, event, steps);
        }
        return pendingSurpriseEffect;
    }

    /** Continue confirms the cached event, never a new UI-supplied event or destination. */
    public Optional<MoveCandidate> confirmSurpriseEffect(long requestId) {
        PendingSurpriseEffect selected = requireSelectedSurprise(requestId);
        if (pendingOpponentCancellation != null) {
            return finishResolvedEffect(selected.effect().piece(), Optional.empty(), new ArrayList<>());
        }
        return resolveSurpriseEffect(requestId, selected.event());
    }

    /** Staged UI variant: an impossible opponent event remains paused until Continue acknowledges it. */
    public Optional<PendingOpponentMove> chooseSurpriseOpponent(long requestId, PlayerColor color) {
        requireSelectedOpponentEvent(requestId);
        return chooseOpponent(requestId, color, true);
    }

    public MoveCandidate playSurpriseOpponentPiece(long requestId, Piece piece) {
        requireSelectedOpponentEvent(requestId);
        return playOpponentPiece(requestId, piece);
    }

    private PendingSurpriseEffect requireSelectedSurprise(long requestId) {
        requirePendingLanding(requirePendingEffect(requestId));
        if (pendingSurpriseEffect == null || pendingSurpriseEffect.effect().id() != requestId) {
            throw new IllegalStateException("No selected Surprise for this request");
        }
        return pendingSurpriseEffect;
    }

    private void requireSelectedOpponentEvent(long requestId) {
        if (requireSelectedSurprise(requestId).event() != SurpriseEvent.MOVE_OPPONENT_BACKWARD) {
            throw new IllegalStateException("The selected event is not opponent movement");
        }
    }

    public Optional<Question> pendingQuestion() { return Optional.ofNullable(pendingQuestion); }

    public OptionalInt opponentCancellationRoll() {
        return pendingOpponentCancellation == null ? OptionalInt.empty()
                : OptionalInt.of(pendingOpponentCancellation);
    }

    /**
     * Handles an already-selected Surprise: S02 transfers/movement, S03 opponent selection,
     * or S04 one-time turn effects. Selection belongs to SurpriseEventSelector.
     * Starting S03 returns empty while waiting for input, not a completed/no-op effect.
     * Direct transfers have a destination-only path (not the intervening route), while back-three
     * uses the existing reverse-route rules, captures and chained-effect continuation.
     */
    public Optional<MoveCandidate> resolveSurpriseEffect(long requestId, SurpriseEvent event) {
        PendingSquareEffect request = requirePendingEffect(requestId);
        requireNoOpponentSelection();
        Objects.requireNonNull(event, "event");
        if (pendingSurpriseEffect != null && event != pendingSurpriseEffect.event()) {
            throw new IllegalArgumentException("Event differs from the cached selection");
        }
        if (request.square().type() != SquareType.SURPRISE) {
            throw new IllegalArgumentException("A Surprise event requires a pending Surprise square");
        }
        return switch (event) {
            case MOVE_BACK_THREE -> resolveSquareEffect(requestId, -3);
            case MOVE_TO_FINISH -> transferSurprisePiece(request, routes.get(request.piece().color()).finish());
            case RETURN_TO_CASTLE -> transferSurprisePiece(request, surpriseCastleSlot(request.piece()));
            case MOVE_OPPONENT_BACKWARD -> {
                beginOpponentBackward(requestId);
                yield Optional.empty();
            }
            case SKIP_NEXT_TURN, EXTRA_ULTRA_TURN -> {
                requirePendingLanding(request);
                if (event == SurpriseEvent.SKIP_NEXT_TURN) turnManager.skipNextTurn(request.player().color());
                else turnManager.grantUltraBoostTurn(request.player().color());
                yield finishResolvedEffect(request.piece(), Optional.empty(), new ArrayList<>());
            }
        };
    }

    /** Begin S03 without rolling: the triggering player must choose an opponent first. */
    public PendingOpponentMove beginOpponentBackward(long requestId) {
        PendingSquareEffect request = requirePendingEffect(requestId);
        requireNoOpponentSelection();
        if (pendingSurpriseEffect != null && pendingSurpriseEffect.event() != SurpriseEvent.MOVE_OPPONENT_BACKWARD) {
            throw new IllegalStateException("The selected event is not opponent movement");
        }
        if (request.square().type() != SquareType.SURPRISE) {
            throw new IllegalArgumentException("Opponent movement requires a pending Surprise");
        }
        requirePendingLanding(request);
        List<Player> opponents = players.stream()
                .filter(player -> player.color() != request.player().color() && !hasFinished(player)).toList();
        pendingOpponentMove = new PendingOpponentMove(requestId, opponents, null, 0, Map.of());
        PendingOpponentMove choice = pendingOpponentMove;
        notifyListeners(List.of(listener -> listener.opponentMoveRequired(choice)));
        return choice;
    }

    /** Read-only input state; absent after movement or cancellation, including between chained effects. */
    public Optional<PendingOpponentMove> pendingOpponentMove() {
        return Optional.ofNullable(pendingOpponentMove);
    }

    /**
     * Choose an opponent, then roll the Standard die once, outside TurnManager's normal roll path.
     * If this opponent has no move, another can be chosen with the SAME roll. If none has a move,
     * cancel and resume the original turn; an empty return signals that cancellation.
     */
    public Optional<PendingOpponentMove> chooseOpponent(long requestId, PlayerColor color) {
        return chooseOpponent(requestId, color, false);
    }

    private Optional<PendingOpponentMove> chooseOpponent(long requestId, PlayerColor color, boolean waitForContinue) {
        PendingOpponentMove choice = requireOpponentSelection(requestId);
        Objects.requireNonNull(color, "color");
        Player opponent = choice.opponents().stream().filter(player -> player.color() == color)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Choose a participating unfinished opponent"));
        if (!choice.moves().isEmpty()) {
            throw new IllegalStateException("Choose a piece of the selected opponent before continuing");
        }
        int roll = choice.roll();
        if (roll == 0) {
            // SPC-004: this draw neither grants a six bonus nor changes the normal six counter.
            roll = standardDie.roll();
            if (roll < 1 || roll > 6) throw new IllegalStateException("Standard die returned a value outside 1-6");
        }
        int steps = (roll + 1) / 2;
        Map<PlayerColor, List<MoveCandidate>> options = new EnumMap<>(PlayerColor.class);
        for (Player player : choice.opponents()) options.put(player.color(), opponentBackwardMoves(player, steps));
        if (options.values().stream().allMatch(List::isEmpty)) {
            PendingSquareEffect request = requirePendingEffect(requestId);
            int result = roll;
            List<Consumer<GameListener>> events = new ArrayList<>();
            events.add(listener -> listener.opponentMoveCancelled(request, result));
            if (waitForContinue) {
                pendingOpponentMove = new PendingOpponentMove(requestId, choice.opponents(), opponent, roll, options);
                pendingOpponentCancellation = roll;
                notifyListeners(events);
            } else {
                finishResolvedEffect(request.piece(), Optional.empty(), events);
            }
            return Optional.empty();
        }
        pendingOpponentMove = new PendingOpponentMove(requestId, choice.opponents(), opponent, roll, options);
        PendingOpponentMove updated = pendingOpponentMove;
        notifyListeners(List.of(listener -> listener.opponentMoveRequired(updated)));
        return Optional.of(updated);
    }

    /** Execute only a stored eligible choice; a stale source/path is rejected without consuming input. */
    public MoveCandidate playOpponentPiece(long requestId, Piece piece) {
        PendingOpponentMove choice = requireOpponentSelection(requestId);
        Objects.requireNonNull(piece, "piece");
        if (choice.roll() == 0) throw new IllegalStateException("Choose an opponent before choosing a piece");
        MoveCandidate stored = choice.moves().stream().filter(move -> move.piece().equals(piece)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Piece is not an eligible choice for this opponent"));
        MoveCandidate current = opponentBackwardMoves(choice.selectedOpponent(), choice.steps()).stream()
                .filter(stored::equals).findFirst().orElseThrow(() -> new IllegalStateException("The choice no longer matches the board"));
        List<Consumer<GameListener>> events = new ArrayList<>();
        applyMove(choice.selectedOpponent(), current, events);
        finishResolvedEffect(piece, Optional.of(current), events);
        return current;
    }

    private List<MoveCandidate> opponentBackwardMoves(Player opponent, int steps) {
        List<MoveCandidate> moves = new ArrayList<>();
        for (Piece piece : opponent.pieces()) {
            Square square = board.squareAt(piecePosition(piece));
            if (square.type() == SquareType.CASTLE || square.type() == SquareType.HOME_PATH
                    || square.type() == SquareType.FINISHING) continue;
            moveGenerator.generateBackward(board, piece, steps)
                    .flatMap(candidate -> moveRules.legalEventMove(board, candidate)).ifPresent(moves::add);
        }
        return List.copyOf(moves);
    }

    private PendingOpponentMove requireOpponentSelection(long requestId) {
        PendingSquareEffect request = requirePendingEffect(requestId);
        if (pendingOpponentMove == null || pendingOpponentMove.effectId() != requestId
                || pendingOpponentCancellation != null) {
            throw new IllegalStateException("No matching opponent selection");
        }
        requirePendingLanding(request);
        return pendingOpponentMove;
    }

    private void requireNoOpponentSelection() {
        if (pendingOpponentMove != null) {
            throw new IllegalStateException("Complete the pending opponent selection first");
        }
    }

    private Position surpriseCastleSlot(Piece piece) {
        Position originalSlot = activeCastleSlots(piece.color()).get(piece.number() - 1);
        // Captures use any free Castle slot, so the original numbered slot may already be occupied.
        return board.piecesAt(originalSlot).isEmpty() ? originalSlot : emptyCastleSlot(piece.color());
    }

    private Optional<MoveCandidate> transferSurprisePiece(PendingSquareEffect request, Position destination) {
        requirePendingLanding(request);
        MoveCandidate transfer = new MoveCandidate(request.piece(), request.square().position(), List.of(destination));
        List<Consumer<GameListener>> events = new ArrayList<>();
        // FR-065: a direct Finish transfer ignores intervening blocks and remaining distance.
        // Both destinations belong to the piece; this is relocation, never a capture en route.
        board.movePiece(transfer.piece(), transfer.source(), transfer.destination());
        Player owner = pieceOwner(transfer.piece());
        events.add(listener -> listener.pieceMoved(owner, transfer));
        return finishResolvedEffect(request.piece(), Optional.of(transfer), events);
    }

    /** The pending request remains stable until accepted; no timeout is imposed. */
    public Optional<PendingSquareEffect> pendingSquareEffect() {
        return Optional.ofNullable(pendingSquareEffect);
    }

    /** Resolve an effect on the landing piece. Positive steps move forward, negative backward. */
    public Optional<MoveCandidate> resolveSquareEffect(long requestId, int steps) {
        PendingSquareEffect request = requirePendingEffect(requestId);
        return resolveSquareEffect(requestId, request.piece(), steps);
    }

    /**
     * Continuation for trusted question/surprise orchestration, not raw UI answers.
     * That logic validates the answer/event and chooses the affected piece/distance.
     * Questions affect their landing piece; a Surprise can move a selected opponent backward.
     * Zero steps or no legal displacement consumes this effect without re-triggering the source.
     * Rejected or stale requests leave the pending request and board unchanged.
     */
    public Optional<MoveCandidate> resolveSquareEffect(long requestId, Piece affectedPiece, int steps) {
        PendingSquareEffect request = requirePendingEffect(requestId);
        requireNoOpponentSelection();
        Objects.requireNonNull(affectedPiece, "affectedPiece");
        if (steps == Integer.MIN_VALUE) throw new IllegalArgumentException("Effect distance is too large");
        if (request.square().type() == SquareType.QUESTION && !affectedPiece.equals(request.piece())) {
            throw new IllegalArgumentException("A Question affects its landing piece only");
        }
        if (steps > 0 && !affectedPiece.equals(request.piece())) {
            throw new IllegalArgumentException("Only the landing piece can move forward for this effect");
        }
        Player owner = pieceOwner(affectedPiece);
        requirePendingLanding(request);
        Optional<MoveCandidate> proposed = steps < 0
                ? moveGenerator.generateBackward(board, affectedPiece, -steps)
                : moveGenerator.generateForwardEffect(board, affectedPiece, steps);
        Optional<MoveCandidate> approved = proposed.flatMap(candidate -> moveRules.legalEventMove(board, candidate));
        List<Consumer<GameListener>> events = new ArrayList<>();
        approved.ifPresent(move -> applyMove(owner, move, events));
        return finishResolvedEffect(affectedPiece, approved, events);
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
        requirePendingEffect(id);
        if (pendingQuestion == null) {
            throw new IllegalStateException("No pending question");
        }
        if (answerIndex < 0 || answerIndex >= pendingQuestion.answers().size()) {
            throw new IllegalArgumentException("Got: " + answerIndex + ", valid indexes are between 0 and "
                    + (pendingQuestion.answers().size() - 1));
        }
        return answerIndex == pendingQuestion.correctIndex();
    }

    /**
     * Checks an answer to the pending question and resolves its square effect.
     * A correct answer moves the landing piece forward, while an incorrect answer
     * moves it backward. The number of squares moved is determined by the question
     * difficulty.
     *
     * @param id the identifier of the pending square effect
     * @param answerIndex the index of the selected answer
     * @return {@code true} if the selected answer is correct; {@code false} otherwise
     * @throws IllegalStateException if {@code id} does not identify the pending effect
     *                               or there is no pending question
     * @throws IllegalArgumentException if {@code answerIndex} is outside the available
     *                                  answer range
     */
    public boolean answerQuestion(long id, int answerIndex) {
        boolean correct = checkQuestionAnswer(id, answerIndex);
        var steps = pendingQuestion.difficulty().steps();
        var squares = correct ? steps : -steps;
        resolveSquareEffect(id, squares);
        return correct;
    }

    private Optional<MoveCandidate> finishResolvedEffect(Piece affectedPiece, Optional<MoveCandidate> move,
                                                        List<Consumer<GameListener>> events) {
        pendingSquareEffect = null;
        pendingOpponentMove = null;
        pendingQuestion = null;
        pendingSurpriseEffect = null;
        pendingOpponentCancellation = null;
        turnManager.resumeAfterEffect();
        recordPlayerCompletion(pieceOwner(affectedPiece), events);
        if (move.isPresent()) continueAfterLanding(affectedPiece, events);
        else finishTurn(events);
        notifyListeners(events);
        return move;
    }

    private void requirePendingLanding(PendingSquareEffect request) {
        if (!board.piecesAt(request.square().position()).contains(request.piece())) {
            throw new IllegalStateException("The pending landing no longer matches the board");
        }
    }

    private PendingSquareEffect requirePendingEffect(long requestId) {
        if (turnManager.phase() != TurnPhase.WAITING_FOR_EFFECT || pendingSquareEffect == null
                || pendingSquareEffect.id() != requestId) {
            throw new IllegalStateException("No matching pending square effect");
        }
        return pendingSquareEffect;
    }

    private Player pieceOwner(Piece piece) {
        return players.stream().filter(player -> player.pieces().contains(piece)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Piece does not belong to a participant"));
    }

    private Position piecePosition(Piece piece) {
        return board.occupancy().entrySet().stream().filter(entry -> entry.getValue().contains(piece))
                .map(Map.Entry::getKey).findFirst()
                .orElseThrow(() -> new IllegalStateException("Piece is not on this board: " + piece));
    }

    /**
     * Executes a backward movement requested by a question/surprise effect.
     * The piece may belong to any participant, including an opponent. The caller
     * selects eligible pieces and resolves any resulting square effects separately.
     * Reuses the normal movement/capture implementation and notifies listeners only
     * after the board and pending roll choices have been updated. Does not roll,
     * complete a turn, alter six counts or assign ranks. Returns empty without
     * notifications when no movement is possible.
     */
    public Optional<MoveCandidate> moveBackward(Piece piece, int steps) {
        Objects.requireNonNull(piece, "piece");
        if (isFinished()) throw new IllegalStateException("The game is over");
        if (turnManager.phase() == TurnPhase.WAITING_FOR_EFFECT) {
            throw new IllegalStateException("Resolve the pending effect through resolveSquareEffect");
        }
        Player owner = players.stream().filter(player -> player.pieces().contains(piece))
                .findFirst().orElseThrow(() -> new IllegalArgumentException(
                        "Piece does not belong to a participant"));
        Optional<MoveCandidate> move = moveGenerator.generateBackward(board, piece, steps)
                .flatMap(candidate -> moveRules.legalEventMove(board, candidate));
        if (move.isEmpty()) return Optional.empty();

        List<Consumer<GameListener>> events = new ArrayList<>();
        applyMove(owner, move.get(), events);
        if (turnManager.phase() == TurnPhase.WAITING_FOR_MOVE) {
            // An effect may move a source, remove a block or occupy a destination.
            // Refresh choices for the SAME roll, without resolving or passing the turn.
            legalMoves = moveRules.legalMoves(board, moveGenerator.generate(board,
                    turnManager.currentPlayer().color(), turnManager.pendingDiceRoll()));
        }
        notifyListeners(events);
        return move;
    }

    /** Registers {@code listener} to be notified after each accepted change; adding it twice has no effect. */
    public void addListener(GameListener listener) {
        Objects.requireNonNull(listener, "listener");
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    /** Stops notifying {@code listener}; does nothing if it is not registered. */
    public void removeListener(GameListener listener) {
        listeners.remove(listener);
    }

    /** Delivers each event to every listener in registration order, against a snapshot of the listeners. */
    private void notifyListeners(List<Consumer<GameListener>> events) {
        notificationQueue.addLast(new NotificationBatch(List.copyOf(events), List.copyOf(listeners)));
        if (notifying) return;
        notifying = true;
        try {
            // An automatic effect may resume synchronously in a listener. Queue it instead of recursing.
            while (!notificationQueue.isEmpty()) {
                NotificationBatch batch = notificationQueue.removeFirst();
                for (Consumer<GameListener> event : batch.events()) {
                    for (GameListener listener : batch.recipients()) event.accept(listener);
                }
            }
        } finally {
            notifying = false;
            notificationQueue.clear();
        }
    }

    /** FR-041/043: capture a lone opponent only on an unprotected destination. */
    private void applyMove(Player mover, MoveCandidate move, List<Consumer<GameListener>> events) {
        Square destination = board.squareAt(move.destination());
        List<Piece> opponents = destination.pieces().stream()
                .filter(piece -> piece.color() != move.piece().color()).toList();
        Piece captured = null;
        Position castleSlot = null;
        if (!moveRules.isProtectedFromCapture(destination) && !opponents.isEmpty()) {
            if (opponents.size() != 1) {
                throw new IllegalStateException("Unprotected capture requires exactly one opponent");
            }
            captured = opponents.getFirst();
            castleSlot = emptyCastleSlot(captured.color());
            board.movePiece(captured, move.destination(), castleSlot);
        }
        try {
            board.movePiece(move.piece(), move.source(), move.destination());
        } catch (RuntimeException failure) {
            if (captured != null) board.movePiece(captured, castleSlot, move.destination());
            throw failure;
        }
        events.add(listener -> listener.pieceMoved(mover, move));
        if (captured != null) {
            Piece capturedPiece = captured;
            Position capturedSlot = castleSlot;
            Player owner = players.stream().filter(participant -> participant.color() == capturedPiece.color())
                    .findFirst().orElseThrow();
            events.add(listener -> listener.pieceCaptured(owner, capturedPiece, capturedSlot));
        }
    }

    private Position emptyCastleSlot(PlayerColor color) {
        return activeCastleSlots(color).stream()
                .filter(position -> board.piecesAt(position).isEmpty())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No empty Castle slot for " + color));
    }

    /** Wall-clock timestamp for display/history; it is not used to measure elapsed time. */
    public LocalDateTime startTime() {
        return startTime;
    }

    /** Live elapsed duration while playing; a fixed value after game completion. */
    public Duration duration() {
        return finalDuration == null ? elapsedDuration() : finalDuration;
    }

    private Duration elapsedDuration() {
        // Subtract nanoTime readings: their absolute values are not timestamps.
        return Duration.ofNanos(nanoTime.getAsLong() - startedAtNanos);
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

    public TurnManager turnManager() {
        return turnManager;
    }
}
