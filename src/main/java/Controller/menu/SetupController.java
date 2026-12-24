package Controller.menu;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

import Controller.game.GameController;
import Controller.game.ResultsController;
import Model.Difficulty;
import Model.game.Game;
import Model.player.Player;
import Model.player.PlayerColor;
import Model.player.PlayerSetup;
import Model.player.SetupValidator;
import Model.question.QuestionBank;
import View.game.BoardView;
import View.menu.SetupView;
import javafx.scene.Parent;

/** Validates setup input and opens a new Easy, Medium or Hard game with its results flow. */
public class SetupController {
    private final Consumer<Parent> showScreen;
    private final Runnable onBack;
    private final SetupView view = new SetupView();
    private boolean gameStarted;
    private final QuestionBank bank;
    // The messages currently in the "Please fix" panel, and the board-availability warning among them
    private List<String> shownMessages = List.of();
    private String availabilityWarning;

    /**
     * @param showScreen puts a screen's root node into the application window
     * @param onBack what "Back to Main Menu" does
     * @param bank the question bank, loaded once at startup, that each new game asks from
     */
    public SetupController(Consumer<Parent> showScreen, Runnable onBack, QuestionBank bank) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.onBack = Objects.requireNonNull(onBack, "onBack");
        this.bank = bank;
        view.setOnBack(onBack);
        view.setOnStartGame(this::startGame);
        view.setOnDifficultyChanged(this::difficultyChanged);
    }

    /** Shows the setup screen. */
    public void show() {
        showScreen.accept(view.getRoot());
    }

    private void startGame() {
        if (gameStarted) return;
        Difficulty difficulty = parseDifficulty(view.getDifficulty());
        Validation input = parseAndValidateSetup(view.getPlayerNames(), view.getPlayerColours(), difficulty);
        if (!input.errors().isEmpty()) {
            showMessages(input.errors(), null);
            return;
        }
        Game game = createGame(input.players(), difficulty, bank);
        if (game == null) {
            String warning = boardNotAvailableMessage(difficulty);
            showMessages(List.of(warning), warning);
            return;
        }
        showMessages(List.of(), null);
        BoardView board = new BoardView();
        GameController controller = new GameController(board, game);
        Runnable mainMenu = () -> {
            controller.stop();
            onBack.run();
        };
        Runnable newGame = () -> {
            controller.stop();
            new SetupController(showScreen, onBack, bank).show();
        };
        controller.setOnMainMenu(mainMenu);
        ResultsController results = new ResultsController(showScreen, mainMenu, newGame);
        results.showWhenOver(controller);
        gameStarted = true;
        showScreen.accept(board.getRoot());
    }

    private void showMessages(List<String> messages, String warning) {
        shownMessages = List.copyOf(messages);
        availabilityWarning = warning;
        if (messages.isEmpty()) {
            view.clearValidationMessages();
        } else {
            view.showValidationMessages(messages);
        }
    }

    /** A board-availability warning belongs to the difficulty it was shown for; other messages stay. */
    private void difficultyChanged() {
        if (availabilityWarning == null) return;
        showMessages(withoutWarning(shownMessages, availabilityWarning), null);
    }

    /** The shown messages without the board-availability warning, in their order. */
    static List<String> withoutWarning(List<String> shown, String warning) {
        return shown.stream().filter(message -> !message.equals(warning)).toList();
    }

    /** "Easy", "Medium" or "Hard" (any case) as the screen shows it; {@code null} for anything else. */
    static Difficulty parseDifficulty(String name) {
        if (name == null) return null;
        return switch (name.strip().toUpperCase(Locale.ROOT)) {
            case "EASY" -> Difficulty.EASY;
            case "MEDIUM" -> Difficulty.MEDIUM;
            case "HARD" -> Difficulty.HARD;
            default -> null;
        };
    }

    /**
     * Creates a game for validated players whose questions come from {@code bank}, or returns
     * {@code null} if the game does not support this difficulty yet. Any other failure to create
     * the game is not caught.
     */
    static Game createGame(List<PlayerSetup> players, Difficulty difficulty, QuestionBank bank) {
        if (!Game.isSupported(difficulty)) {
            return null;
        }
        return new Game(players.stream().map(Player::new).toList(), difficulty, bank);
    }

    /**
     * @param difficulty a difficulty that {@code Game.isSupported} rejects (reserved for future unimplemented levels)
     * @return the message shown on the setup screen instead of starting a game
     */
    static String boardNotAvailableMessage(Difficulty difficulty) {
        String name = difficulty.name();
        return "The " + name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT) + " board is not available yet";
    }

    /** Parse raw form values and delegate setup rules to SetupValidator without changing the input. */
    static Validation parseAndValidateSetup(List<String> names, List<String> colours) {
        return parseAndValidateSetup(names, colours, Difficulty.EASY);
    }

    /**
     * Parses the form values and validates them in two stages (FR-001, FR-002, FR-004, FR-005).
     * First each row is checked on its own (name, colour). Only if every row is valid does the
     * second stage run the checks across players ({@code SetupValidator}: player count, unique
     * names and colours, difficulty). So a blank name and a missing difficulty show only the name
     * error at first. Lists of different lengths are rejected before either stage.
     *
     * @param names the names typed in, one per player
     * @param colours the colours chosen, in the same order as {@code names}
     * @param difficulty the chosen difficulty, or null if none is chosen
     * @return the error messages, and the parsed name and colour of each player; the player list
     *         is empty whenever there is an error
     */
    static Validation parseAndValidateSetup(List<String> names, List<String> colours, Difficulty difficulty) {
        Objects.requireNonNull(names, "names");
        Objects.requireNonNull(colours, "colours");
        if (names.size() != colours.size()) {
            return new Validation(List.of(), List.of("Each player needs exactly one color"));
        }
        List<PlayerSetup> players = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            try {
                String colour = colours.get(i);
                if (colour == null) throw new IllegalArgumentException("Please select a color");
                PlayerColor color;
                try {
                    color = PlayerColor.valueOf(colour.trim().toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException invalidColor) {
                    throw new IllegalArgumentException("Please select Red, Green, Yellow or Blue");
                }
                players.add(new PlayerSetup(names.get(i), color));
            } catch (IllegalArgumentException invalidInput) {
                errors.add("Player " + (i + 1) + ": " + invalidInput.getMessage());
            }
        }
        if (errors.isEmpty()) errors.addAll(SetupValidator.validate(players, difficulty));
        return new Validation(errors.isEmpty() ? players : List.of(), errors);
    }

    /** Only a fully valid input can supply participants for a new game. */
    record Validation(List<PlayerSetup> players, List<String> errors) {
        Validation {
            players = List.copyOf(players);
            errors = List.copyOf(errors);
        }
    }
}
