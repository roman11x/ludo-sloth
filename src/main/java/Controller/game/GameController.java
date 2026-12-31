package Controller.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import Controller.DisplayNames;
import Model.Difficulty;
import Model.board.Position;
import Model.game.Game;
import Model.game.GameListener;
import Model.game.MoveCandidate;
import Model.game.PendingOpponentMove;
import Model.game.PendingSquareEffect;
import Model.game.TurnPhase;
import Model.game.TurnRoll;
import Model.player.Piece;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.question.Question;
import View.game.BoardView;
import View.game.DiceView;
import View.sound.SoundEffect;
import View.sound.SoundPlayer;
import javafx.scene.Parent;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.util.Duration;

/**
 * Handles rolling, piece selection and board updates during play.
 * <p>
 * Plays one game of any difficulty on a board screen. This class changes the game only through
 * {@link Game#roll()} and {@link Game#play(Piece)}; {@link SquareEffectController} resolves question
 * and surprise squares. The screen is updated from the game's {@link GameListener} notifications.
 */
public class GameController implements GameListener {

    private static final String[] PLACES = {"1st", "2nd", "3rd", "4th"};

    private final Game game;
    private final BoardView boardView;
    private final BoardSquares boardSquares;
    private final DiceView diceView;
    private final Timeline clock;
    private final SquareEffectController effects;
    private final SoundPlayer sounds;
    private final MoveStepQueue moveQueue = new MoveStepQueue();
    private boolean pieceMoving;
    private boolean effectResolving;
    private DiceView.Mode diceMode; // null until the first configureDiceMode
    // How long the board shows its final message before the game end is reported
    private final PauseTransition resultsDelay = new PauseTransition(Duration.seconds(3));
    private Consumer<Game> onGameOver;
    private boolean gameOverReported;
    private Consumer<Game> onResultsReady;
    private boolean resultsScheduled;
    private boolean stopped;
    private Player choosingPlayer;
    private List<MoveCandidate> choosingMoves = List.of();
    // The turn being shown: who rolled what, and the message built from its notifications
    private Player roller;
    private TurnRoll roll;
    private TurnRoll previousRoll; // the same player's roll before this one, or null
    private List<MoveCandidate> rolledMoves = List.of();
    private final StringBuilder turnText = new StringBuilder();
    // Set while the die animates: the turn already passed to this player
    private Player nextAfterRoll;
    private boolean diceRolling;

    /**
     * Developer previews only: starts an Easy game where {@code names.get(i)} plays
     * {@code colours.get(i)} ("Red", "Green", "Yellow" or "Blue", any case). The app creates its
     * games in {@code SetupController}.
     *
     * @throws IllegalArgumentException if the players are not a valid Easy setup
     */
    public GameController(BoardView boardView, List<String> names, List<String> colours) {
        this(boardView, new Game(players(names, colours), Difficulty.EASY, List::of));
    }

    /** Shows the given game on the board screen without sounds. */
    public GameController(BoardView boardView, Game game) {
        this(boardView, game, SoundPlayer.SILENT);
    }

    /**
     * Shows the given game on the board screen and lets the players play it there.
     *
     * @param sounds plays the sounds of the game, each at the moment the player sees what it is about
     */
    public GameController(BoardView boardView, Game game, SoundPlayer sounds) {
        this.boardView = Objects.requireNonNull(boardView, "boardView");
        this.game = Objects.requireNonNull(game, "game");
        this.sounds = Objects.requireNonNull(sounds, "sounds");
        this.boardSquares = BoardSquares.of(game.board(), game.routes());
        this.diceView = boardView.getDiceView();
        diceView.setOnRoll(this::roll);
        boardView.setOnPieceChosen(this::pieceChosen);

        List<String> colours = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Player player : game.players()) {
            colours.add(DisplayNames.of(player.color()));
            names.add(player.name());
        }
        boardSquares.showOn(boardView);
        boardView.showPlayers(colours, names);
        showPieces();

        clock = new Timeline(new KeyFrame(Duration.millis(250), event -> showElapsedTime()));
        clock.setCycleCount(Animation.INDEFINITE);
        showElapsedTime();
        if (game.isFinished()) {
            showGameOver("");
        } else {
            showTurn();
            boardView.showMessage(currentPlayer().name() + ", roll the die to start your turn.");
            diceView.setRollEnabled(true);
            clock.play();
            game.addListener(this);
        }
        configureDiceMode(game.turnManager().isUltraBoostTurn(), game.difficulty() != Difficulty.EASY);
        effects = new SquareEffectController(game, new SquareEffectDialogs(boardView.getRoot(), sounds),
                this::lockForEffect, this::unlockAfterEffect, false);
        WindowCloseGuard.register(boardView.getRoot(), this::requestLeaveGame);
    }

    /**
     * Stops the live elapsed-time display, e.g. when the board screen is left.
     */
    public void stop() {
        if (stopped) return;
        stopped = true;
        pieceMoving = false;
        moveQueue.stop();
        game.removeListener(this);
        effects.stop();
        clock.stop();
        resultsDelay.stop();
        diceView.stopAnimation();
        boardView.stopAnimation();
        diceView.setRollEnabled(false);
        diceView.setOnRoll(null);
        boardView.clearSelectablePieces();
        boardView.setOnPieceChosen(null);
        boardView.setOnMainMenu(null);
        choosingPlayer = null;
        choosingMoves = List.of();
    }

    /** Leaving a running game abandons it; only completed games reach ResultsController. */
    public void setOnMainMenu(Runnable action) {
        Objects.requireNonNull(action, "action");
        if (stopped || game.isFinished()) return;
        boardView.setOnMainMenu(() -> {
            if (stopped || game.isFinished() || !requestLeaveGame()) return;
            action.run();
        });
    }

    /** One confirmation for window close and Main Menu; abandoning a game never reports completion. */
    private boolean requestLeaveGame() {
        if (stopped || game.isFinished()) return true;
        // A modal confirmation runs a nested JavaFX event loop. Do not let a pending dice
        // callback or piece animation advance the turn while the player decides whether to leave.
        boolean resumeDice = diceView.pauseAnimation();
        boolean resumeMove = boardView.pauseAnimation();
        boolean resumeQueue = moveQueue.pause();
        try {
            if (!boardView.confirmLeaveGame()) return false;
            stop();
            return true;
        } finally {
            if (!stopped) {
                if (resumeQueue) moveQueue.resume();
                if (resumeDice) diceView.resumeAnimation();
                if (resumeMove) boardView.resumeAnimation();
            }
        }
    }

    /**
     * Receives the finished game immediately, so persistence does not wait for the results screen.
     * Runs once per game, including when attached to a game that has already ended.
     */
    public void setOnGameOver(Consumer<Game> action) {
        onGameOver = action;
        if (game.isFinished()) reportGameOver();
    }

    /** Receives the game after the board has shown its final message for three seconds. */
    public void setOnResultsReady(Consumer<Game> action) {
        onResultsReady = action;
        if (game.isFinished()) reportGameOver();
    }

    /** Screen that remains visible between completion and the results presentation. */
    Parent gameScreen() {
        return boardView.getRoot();
    }

    /** Results own unsaved-result decisions once finished; an active-game guard still applies before then. */
    void setOnFinishedClose(BooleanSupplier guard) {
        Objects.requireNonNull(guard, "guard");
        WindowCloseGuard.registerWhen(boardView.getRoot(), game::isFinished, () -> confirmFinishedClose(
                guard,
                () -> stopped,
                this::stop,
                boardView::pauseAnimation,
                boardView::resumeAnimation,
                moveQueue,
                () -> {
                    boolean running = resultsDelay.getStatus() == Animation.Status.RUNNING;
                    resultsDelay.pause();
                    return running;
                },
                resultsDelay::play));
    }

    /**
     * Runs the finished-game close confirmation while pausing any still-running final move
     * animation, queued post-move steps (including {@code showGameOver}) and the 3-second results
     * delay so the Results screen never opens underneath the dialog.
     */
    static boolean confirmFinishedClose(BooleanSupplier guard, BooleanSupplier isStopped, Runnable stopGame,
                                        BooleanSupplier pauseMove, Runnable resumeMove, MoveStepQueue moveQueue,
                                        BooleanSupplier pauseDelay, Runnable resumeDelay) {
        if (isStopped.getAsBoolean()) return true;
        boolean movePaused = pauseMove.getAsBoolean();
        boolean queuePaused = moveQueue.pause();
        boolean delayPaused = pauseDelay.getAsBoolean();
        try {
            if (!guard.getAsBoolean()) return false;
            stopGame.run();
            return true;
        } finally {
            if (!isStopped.getAsBoolean()) {
                if (queuePaused) moveQueue.resume();
                if (movePaused) resumeMove.run();
                if (delayPaused) resumeDelay.run();
            }
        }
    }

    private void reportGameOver() {
        if (stopped) return;
        if (onGameOver != null && !gameOverReported) {
            gameOverReported = true;
            onGameOver.accept(game);
        }
        if (!stopped && onResultsReady != null && !resultsScheduled) {
            resultsScheduled = true;
            resultsDelay.setOnFinished(event -> onResultsReady.accept(game));
            resultsDelay.playFromStart();
        }
    }

    /**
     * Turns the setup screen's plain values into players.
     *
     * @param names player names; {@code names.get(i)} plays {@code colours.get(i)}
     * @param colours "Red", "Green", "Yellow" or "Blue", any case
     * @return the players, in the given order
     * @throws IllegalArgumentException if the lists differ in length, a colour is unknown or a name
     *         is invalid
     */
    static List<Player> players(List<String> names, List<String> colours) {
        Objects.requireNonNull(names, "names");
        Objects.requireNonNull(colours, "colours");
        if (names.size() != colours.size()) {
            throw new IllegalArgumentException("Each player needs exactly one colour");
        }
        List<Player> players = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            PlayerColor color = PlayerColor.valueOf(colours.get(i).trim().toUpperCase(Locale.ROOT));
            players.add(new Player(names.get(i), color));
        }
        return players;
    }

    /**
     * One press of Roll: the game rolls for the active player. Its notifications start the dice
     * animation; the outcome is shown once the animation has finished.
     */
    private void roll() {
        if (stopped || pieceMoving || moveQueue.isRunning() || effectResolving
                || game.isFinished() || game.turnManager().phase() != TurnPhase.WAITING_FOR_ROLL) {
            return;
        }
        boardView.setMainMenuEnabled(false);
        boardView.closeFact();
        game.roll();
    }

    @Override
    public void rolled(Player player, TurnRoll roll) {
        if (stopped) return;
        previousRoll = player == roller ? this.roll : null;
        roller = player;
        this.roll = roll;
        rolledMoves = game.legalMoves();
        nextAfterRoll = null;
        turnText.setLength(0);
        turnText.append(player.name()).append(" rolled ").append(roll.value()).append('.');
        diceRolling = true;
        sounds.play(SoundEffect.DICE_ROLL);
        configureDiceMode(roll.ultraBoost(), roll.dice().hasSpecialDie());
        if (roll.dice().hasSpecialDie()) {
            diceView.showMediumResult(roll.value(), roll.dice().specialRoll(), roll.dice().distance(), this::afterRoll);
        } else diceView.showResult(roll.value(), this::afterRoll);
    }

    private void afterRoll() {
        diceRolling = false;
        if (stopped) return;
        boardView.setMainMenuEnabled(canUseMainMenu());
        GameSounds.forRoll(roll, previousRoll, !rolledMoves.isEmpty()).ifPresent(sounds::play);
        if (roll.cancelled()) {
            turnText.append(" That is a third 6 in a row, so it is cancelled.");
            showNextTurn(nextAfterRoll);
        } else if (rolledMoves.isEmpty()) {
            turnText.append(" No piece can move.");
            showNextTurn(nextAfterRoll);
        } else if (rolledMoves.size() == 1) {
            diceView.setRollEnabled(false);
            game.play(rolledMoves.getFirst().piece());
        } else {
            choosingPlayer = roller;
            choosingMoves = rolledMoves;
            List<Integer> numbers = rolledMoves.stream().map(move -> move.piece().number()).toList();
            diceView.setRollEnabled(false);
            boardView.setSelectablePieces(DisplayNames.of(roller.color()), numbers);
            boardView.showMessage(turnText + " Choose a piece to move: " + joinNumbers(numbers) + ".");
        }
    }

    private void pieceChosen(String colour, int number) {
        if (stopped || pieceMoving || moveQueue.isRunning() || effectResolving
                || choosingPlayer == null || !DisplayNames.of(choosingPlayer.color()).equalsIgnoreCase(colour)) {
            return;
        }
        MoveCandidate chosen = choosingMoves.stream()
                .filter(move -> move.piece().number() == number)
                .findFirst().orElse(null);
        if (chosen == null) {
            return;
        }
        choosingPlayer = null;
        choosingMoves = List.of();
        boardView.clearSelectablePieces();
        diceView.setRollEnabled(false);
        game.play(chosen.piece());
    }

    @Override
    public void pieceMoved(Player player, MoveCandidate move) {
        if (stopped) return;
        enqueuePieceAnimation(move.piece(), gridPath(boardSquares, move.path()),
                " " + player.name() + " moved piece " + move.piece().number() + ".", GameSounds.forMove(game, move));
    }

    @Override
    public void pieceCaptured(Player owner, Piece piece, Position castleSlot) {
        if (stopped) return;
        enqueuePieceAnimation(piece, relocationPath(boardSquares, castleSlot),
                " It captured " + owner.name() + "'s piece " + piece.number() + ", which goes back to the Castle.",
                GameSounds.Move.TO_CASTLE);
    }

    /**
     * Queues the piece's animation along {@code path}. While it runs, pieces can't be chosen and
     * Roll is disabled; when it ends, {@code sentence} is added to the turn's message and the next
     * queued step starts.
     */
    private void enqueuePieceAnimation(Piece piece, List<BoardView.GridStep> path, String sentence,
                                       GameSounds.Move sound) {
        String colour = DisplayNames.of(piece.color());
        int number = piece.number();
        moveQueue.enqueue(next -> {
            if (stopped) return;
            pieceMoving = true;
            boardView.clearSelectablePieces();
            diceView.setRollEnabled(false);
            boardView.setMainMenuEnabled(canUseMainMenu());
            boolean started = false;
            if (sound.start() != null) sounds.play(sound.start());
            try {
                boardView.animatePiece(colour, number, path, step -> playStep(sound, step, path.size()), () -> {
                    pieceMoving = false;
                    if (stopped) return;
                    turnText.append(sentence);
                    boardView.showMessage(turnText.toString().stripLeading());
                    next.run();
                });
                started = true;
            } finally {
                if (!started) {
                    pieceMoving = false;
                }
            }
        });
    }

    private void playStep(GameSounds.Move sound, int step, int steps) {
        if (step == steps - 1 && sound.landing() != null) {
            sounds.play(sound.landing());
        } else if (sound.step() != null) {
            sounds.play(sound.step(), GameSounds.note(step, sound.backward()), GameSounds.gain(step));
        }
    }

    @Override
    public void playerFinished(Player player, int place) {
        if (stopped) return;
        String finishedSentence = " " + player.name() + " has all four pieces home: "
                + PLACES[place - 1] + " place!";
        moveQueue.enqueue(next -> {
            if (stopped) return;
            turnText.append(finishedSentence);
            next.run();
        });
    }

    @Override
    public void questionRequired(long effectId, Player player, Piece piece, Question question) {
        if (stopped) return;
        moveQueue.enqueue(next -> {
            if (stopped) return;
            effects.questionRequired(effectId, player, piece, question);
            next.run();
        });
    }

    @Override
    public void squareEffectRequired(PendingSquareEffect effect) {
        if (stopped) return;
        moveQueue.enqueue(next -> {
            if (stopped) return;
            effects.squareEffectRequired(effect);
            next.run();
        });
    }

    @Override
    public void opponentMoveRequired(PendingOpponentMove choice) {
        if (stopped) return;
        moveQueue.enqueue(next -> {
            if (stopped) return;
            effects.opponentMoveRequired(choice);
            next.run();
        });
    }

    @Override
    public void opponentMoveCancelled(PendingSquareEffect effect, int roll) {
        if (stopped) return;
        moveQueue.enqueue(next -> {
            if (stopped) return;
            effects.opponentMoveCancelled(effect, roll);
            next.run();
        });
    }

    @Override
    public void turnPassed(Player next) {
        if (stopped) return;
        if (diceRolling && !moveQueue.isRunning()) {
            // Safe not to forward to effects: rolling only starts in WAITING_FOR_ROLL when no
            // square effect is pending or active, and this branch only runs when the roll ends
            // the turn immediately without moving a piece (a third 6 or no legal moves). Shown
            // once the die animation has finished.
            nextAfterRoll = next;
            return;
        }
        moveQueue.enqueue(done -> {
            if (stopped) return;
            effects.turnPassed(next);
            boardView.setMainMenuEnabled(canUseMainMenu());
            showNextTurn(next);
            done.run();
        });
    }

    @Override
    public void gameOver(List<Player> ranking) {
        if (stopped) return;
        if (onGameOver != null && !gameOverReported) {
            gameOverReported = true;
            onGameOver.accept(game);
        }
        moveQueue.enqueue(done -> {
            if (stopped) return;
            effects.gameOver(ranking);
            sounds.play(SoundEffect.WIN);
            showGameOver(turnText.toString());
            done.run();
        });
    }

    /**
     * After the game has resolved the turn: say who plays next (the same player after a 6),
     * update the turn display and make Roll available again.
     */
    private void showNextTurn(Player next) {
        configureDiceMode(game.turnManager().isUltraBoostTurn(), game.difficulty() != Difficulty.EASY);
        String nextText = game.turnManager().isUltraBoostTurn()
                ? " " + next.name() + " gets a temporary Standard + UltraBoost turn."
                : next == roller && roll != null && roll.value() == 6
                ? " Rolled a 6: " + roller.name() + " rolls again."
                : " Now it's " + next.name() + "'s turn.";
        boardView.showTurn(next.name(), DisplayNames.of(next.color()));
        boardView.showMessage(turnText + nextText);
        diceView.setRollEnabled(true);
    }

    /** Shows the dice of the coming turn; keeps the last result on screen if the dice stay the same. */
    private void configureDiceMode(boolean ultraBoostTurn, boolean twoDice) {
        DiceView.Mode mode;
        if (ultraBoostTurn) mode = DiceView.Mode.ULTRABOOST;
        else if (game.difficulty() == Difficulty.HARD) mode = DiceView.Mode.HARD;
        else if (twoDice) mode = DiceView.Mode.MEDIUM;
        else mode = DiceView.Mode.EASY;
        if (mode == diceMode) return;
        diceView.setMode(mode);
        diceMode = mode;
    }

    private void lockForEffect() {
        effectResolving = true;
        choosingPlayer = null;
        choosingMoves = List.of();
        boardView.clearSelectablePieces();
        boardView.setMainMenuEnabled(false);
        diceView.setEffectResolving(true);
        diceView.setRollEnabled(false);
    }

    private void unlockAfterEffect() {
        effectResolving = false;
        if (stopped) return;
        diceView.setEffectResolving(false);
        boardView.setMainMenuEnabled(canUseMainMenu());
        diceView.setRollEnabled(!game.isFinished() && !pieceMoving && !moveQueue.isRunning()
                && game.turnManager().phase() == TurnPhase.WAITING_FOR_ROLL);
    }

    private boolean canUseMainMenu() {
        return canUseMainMenu(game, effectResolving);
    }

    /** Main Menu is enabled on the board only while the game is still running and no square effect is resolving. */
    static boolean canUseMainMenu(Game game, boolean effectResolving) {
        return !game.isFinished() && !effectResolving;
    }

    private void showGameOver(String text) {
        boardView.setMainMenuEnabled(false);
        diceView.setRollEnabled(false);
        clock.stop();
        showElapsedTime();
        List<Player> ranking = game.ranking();
        Player winner = ranking.getFirst();
        boardView.showWinner(winner.name(), DisplayNames.of(winner.color()));
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < ranking.size(); i++) {
            order.append(i == 0 ? "" : ", ").append(PLACES[i]).append(' ').append(ranking.get(i).name());
        }
        boardView.showMessage((text.isEmpty() ? "" : text + " ") + "Game over: " + winner.name()
                + " wins! Final order: " + order + "."
                + (onGameOver != null ? " The results open in a moment." : ""));
        reportGameOver();
    }

    private void showTurn() {
        Player player = currentPlayer();
        boardView.showTurn(player.name(), DisplayNames.of(player.color()));
    }

    private void showElapsedTime() {
        boardView.showElapsedTime(game.duration().toSeconds());
    }

    private void showPieces() {
        Map<Piece, Position> positions = piecePositions();
        for (Player player : game.players()) {
            for (Piece piece : player.pieces()) {
                showPiece(piece, positions.get(piece));
            }
        }
    }

    private void showPiece(Piece piece, Position position) {
        boardView.showPiece(DisplayNames.of(piece.color()), piece.number(),
                boardSquares.gridRow(position), boardSquares.gridColumn(position));
    }

    /**
     * Converts a Model move path into plain board-grid steps in the exact order visited (forward,
     * backward or single-square relocation), so the View never touches Model types (PER-003).
     */
    static List<BoardView.GridStep> gridPath(BoardSquares boardSquares, List<Position> path) {
        Objects.requireNonNull(boardSquares, "boardSquares");
        Objects.requireNonNull(path, "path");
        if (path.isEmpty()) {
            throw new IllegalArgumentException("Move path must contain at least one square");
        }
        List<BoardView.GridStep> steps = new ArrayList<>(path.size());
        for (Position position : path) {
            steps.add(new BoardView.GridStep(
                    boardSquares.gridRow(position),
                    boardSquares.gridColumn(position)));
        }
        return List.copyOf(steps);
    }

    /**
     * Single-square relocation path (e.g. a captured piece returning to its Castle slot), without
     * inventing intermediate squares (PER-003).
     */
    static List<BoardView.GridStep> relocationPath(BoardSquares boardSquares, Position destination) {
        Objects.requireNonNull(destination, "destination");
        return gridPath(boardSquares, List.of(destination));
    }

    private Map<Piece, Position> piecePositions() {
        Map<Piece, Position> positions = new HashMap<>();
        for (Map.Entry<Position, List<Piece>> entry : game.board().occupancy().entrySet()) {
            for (Piece piece : entry.getValue()) {
                positions.put(piece, entry.getKey());
            }
        }
        return positions;
    }

    private Player currentPlayer() {
        return game.turnManager().currentPlayer();
    }

    private static String joinNumbers(List<Integer> numbers) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < numbers.size(); i++) {
            if (i > 0) {
                text.append(i == numbers.size() - 1 ? " or " : ", ");
            }
            text.append(numbers.get(i));
        }
        return text.toString();
    }
}
