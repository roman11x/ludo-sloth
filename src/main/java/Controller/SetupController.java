package Controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

import Model.Difficulty;
import Model.Game;
import Model.Player;
import Model.PlayerColor;
import Model.PlayerSetup;
import Model.QuestionBank;
import Model.SetupValidator;
import View.BoardView;
import View.SetupView;
import javafx.scene.Parent;

/** Validates setup input and opens a new Easy game with its results flow. */
public class SetupController {
    private final Consumer<Parent> showScreen;
    private final Runnable onBack;
    private final SetupView view = new SetupView();
    private boolean gameStarted;
    private final QuestionBank bank;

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
    }

    public void show() {
        showScreen.accept(view.getRoot());
    }

    private void startGame() {
        if (gameStarted) return;
        Difficulty difficulty = view.getDifficulty();
        Validation input = parseAndValidateSetup(view.getPlayerNames(), view.getPlayerColours(), difficulty);
        if (!input.errors().isEmpty()) {
            view.showValidationMessages(input.errors());
            return;
        }
        view.clearValidationMessages();
        Game game = new Game(input.players().stream().map(Player::new).toList(), difficulty, bank);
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

    /** Parse raw form values and delegate setup rules to SetupValidator without changing the input. */
    static Validation parseAndValidateSetup(List<String> names, List<String> colours) {
        return parseAndValidateSetup(names, colours, Difficulty.EASY);
    }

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
