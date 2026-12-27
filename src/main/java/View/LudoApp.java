package View;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ObjIntConsumer;

import View.admin.ChangePasswordView;
import View.admin.QuestionFormView;
import View.admin.QuestionListView;
import View.game.BoardView;
import View.game.DiceView;
import View.game.QuestionView;
import View.game.SurpriseView;
import View.history.HistoryView;
import View.menu.SetupView;
import Controller.game.BoardSquares;
import Controller.game.GameController;
import Controller.history.HistoryController;
import Controller.menu.MainMenuController;
import Controller.game.ResultsController;
import Controller.menu.SetupController;
import Controller.game.WindowCloseGuard;
import Controller.admin.BankController;
import Controller.admin.BankFile;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * The JavaFX application: creates the primary window and shows the first scene.
 */
public class LudoApp extends Application {

    @Override
    public void start(Stage stage) {
        // Load the question bank through the Controller; the View only shows the outcome
        BankController bankController = new BankController(BankFile.bankPath());
        if (bankController.loadingFailed()) {
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("Error");
            alert.setHeaderText("Failed to load question bank");
            alert.setContentText("Check that the folder containing " + BankFile.bankPath() + " can be read" +
                    " and can be written to." );
            alert.showAndWait();
            Platform.exit();
            return;
        }
        // Set the window title
        stage.setTitle("Ludo – Team Sloth");
        // Create an 800x600 scene; its root is replaced by whichever screen is shown
        Scene scene = new Scene(new Region(), 800, 600);
        // Apply the shared look (white background, chunky square buttons)
        scene.getStylesheets().add(getClass().getResource("/View/ludo.css").toExternalForm());
        // Screens switch by replacing the scene's root, so the window keeps its size and maximised state
        Consumer<Parent> showScreen = scene::setRoot;
        // Show the first screen: a screen picked for development, or the Main Menu
        MainMenuController mainMenu = new MainMenuController(showScreen, bankController);
        if (!showDevScreen(getParameters().getRaw(), showScreen, mainMenu)) {
            mainMenu.show();
        }
        // Attach the scene to the window
        stage.setScene(scene);
        stage.setOnCloseRequest(event -> {
            if (!WindowCloseGuard.canClose(scene.getRoot())) event.consume();
        });
        // Never let the window shrink below the size the menu needs, so nothing is cut off
        stage.setMinWidth(500);
        stage.setMinHeight(480);
        // Show the window
        stage.show();
        if (bankController.wasRestored()) {
            // Show an alert message if the bank was tampered with
            // And notify the user that the factory bank was restored
            new Alert(Alert.AlertType.INFORMATION, "The question bank was tampered with," +
                    " as a result, the factory bank was restored").showAndWait();
        }
    }

    /**
     * Development only: --dev-setup, --dev-setup-errors, --dev-board, --dev-medium-board,
     * --dev-hard-board, --dev-dice,
     * --dev-question, --dev-surprise, --dev-results,
     * --dev-results-save-error, --dev-history, --dev-history-empty, --dev-history-error,
     * --dev-admin-login, --dev-admin-list (the question list with made-up questions),
     * --dev-admin-form or --dev-admin-password opens that screen directly instead of the Main Menu.
     * Returns {@code false} for a normal launch.
     */
    private static boolean showDevScreen(List<String> launchArgs, Consumer<Parent> showScreen,
                                         MainMenuController mainMenu) {
        List<String> sampleNames = List.of("Maya", "Daniel", "Noa", "Omer");
        List<String> sampleColours = List.of("Red", "Green", "Yellow", "Blue");
        Runnable newGame = mainMenu::openSetup;
        if (launchArgs.contains("--dev-history-error")) {
            HistoryView history = new HistoryView();
            history.showLoadError("Line 4 of the history file cannot be read: "
                    + "the difficulty \"expert\" is not Easy, Medium or Hard.");
            showScreen.accept(history.getRoot());
        } else if (launchArgs.contains("--dev-setup-errors")) {
            SetupView setup = new SetupView();
            setup.showValidationMessages(List.of(
                    "Please use unique player names: \"Maya\" is used twice.",
                    "Please enter a name for Player 2."));
            showScreen.accept(setup.getRoot());
        } else if (launchArgs.contains("--dev-history-empty")) {
            HistoryView history = new HistoryView();
            history.showNoGames();
            showScreen.accept(history.getRoot());
        } else if (launchArgs.contains("--dev-history")) {
            // The real history file, read through HistoryController
            new HistoryController(showScreen, mainMenu::show).show();
        } else if (launchArgs.contains("--dev-results-save-error")) {
            // A random game played to the end at once; the "history file" is a folder, so saving fails
            new ResultsController(showScreen, mainMenu::show, newGame,
                    Path.of(System.getProperty("java.io.tmpdir")))
                    .showRandomGame(sampleNames, sampleColours);
        } else if (launchArgs.contains("--dev-results")) {
            // A random game played to the end at once and saved to a preview file in the temp folder,
            // never to the real history file
            new ResultsController(showScreen, mainMenu::show, newGame,
                    Path.of(System.getProperty("java.io.tmpdir"), "Ludo Sloth preview", "history.csv"))
                    .showRandomGame(sampleNames, sampleColours);
        } else if (launchArgs.contains("--dev-board")) {
            // A real Easy game with four sample players; Results open at the end
            BoardView board = new BoardView();
            GameController game = new GameController(board, sampleNames, sampleColours);
            game.setOnMainMenu(mainMenu::show);
            new ResultsController(showScreen, mainMenu::show, newGame).showWhenOver(game);
            showScreen.accept(board.getRoot());
        } else if (launchArgs.contains("--dev-question")) {
            // A real Easy board with the question dialog over it, once the window is showing
            BoardView board = new BoardView();
            GameController game = new GameController(board, sampleNames, sampleColours);
            game.setOnMainMenu(mainMenu::show);
            showScreen.accept(board.getRoot());
            Platform.runLater(() -> devQuestionPreview(board));
        } else if (launchArgs.contains("--dev-surprise")) {
            // A real Easy board with the surprise screens over it, once the window is showing
            BoardView board = new BoardView();
            GameController game = new GameController(board, sampleNames, sampleColours);
            game.setOnMainMenu(mainMenu::show);
            showScreen.accept(board.getRoot());
            Platform.runLater(() -> devSurprisePreview(board));
        } else if (launchArgs.contains("--dev-medium-board")) {
            // The real Medium board from the Model, special squares included; no game is played
            BoardView board = new BoardView();
            devMediumBoardPreview(board, sampleNames, sampleColours);
            showScreen.accept(board.getRoot());
        } else if (launchArgs.contains("--dev-hard-board")) {
            // The real Hard board from the Model, special squares included; no game is played
            BoardView board = new BoardView();
            devHardBoardPreview(board, sampleNames, sampleColours);
            showScreen.accept(board.getRoot());
        } else if (launchArgs.contains("--dev-dice")) {
            showScreen.accept(devDicePreview());
        } else if (launchArgs.contains("--dev-setup")) {
            showScreen.accept(new SetupView().getRoot());
        } else if (launchArgs.contains("--dev-admin-login")) {
            mainMenu.openAdministration();
        } else if (launchArgs.contains("--dev-admin-list")) {
            // Made-up questions only; the real bank is reachable only through the login
            showScreen.accept(devQuestionListPreview(showScreen, mainMenu::show));
        } else if (launchArgs.contains("--dev-admin-form")) {
            // Made-up question only; never opens or changes the real question bank
            showScreen.accept(devQuestionFormPreview(mainMenu::show));
        } else if (launchArgs.contains("--dev-admin-password")) {
            // Made-up password check only; never opens or changes the real question bank
            showScreen.accept(devPasswordPreview(mainMenu::show));
        } else {
            return false;
        }
        return true;
    }

    /**
     * Development only: the six surprise events in turn, each after Continue, then "Opponent moves
     * back" twice more: with three opponents and four eligible pieces (the screen scrolls), and with
     * no opponent that qualifies. In the first one the first opponent has no piece that can move
     * back, and one piece stops at its Start Square; "Back 3 squares" also stops there. The preview,
     * not the screen, supplies the eligibility, roll and distances; what the screen reports back is
     * shown in the board's message line.
     */
    private static void devSurprisePreview(BoardView board) {
        Parent screen = board.getRoot();
        DiceView dice = board.getDiceView();
        SurpriseView surprise = new SurpriseView();
        List<String> opponents = List.of("Daniel", "Noa", "Omer");
        List<String> colours = List.of("Green", "Yellow", "Blue");
        BiFunction<Runnable, String, ObjIntConsumer<String>> reportPick = (next, preview) -> (name, piece) -> {
            board.showMessage("Preview (" + preview + "): the surprise screen reported " + name + "'s piece " + piece + ".");
            next.run();
        };
        Function<Runnable, Runnable> reportCancel = next -> () -> {
            board.showMessage("Preview: the surprise screen reported that the event was cancelled.");
            next.run();
        };
        List<Consumer<Runnable>> events = List.of(
                next -> surprise.showStraightToFinish(screen, "Maya", "Red", 2, next),
                next -> surprise.showOpponentMovesBack(screen, "Maya", opponents, colours,
                        List.of(false, true, false), List.of(Map.of(), Map.of(1, 3, 3, 2), Map.of()), 5,
                        reportPick.apply(next, "one opponent eligible"), reportCancel.apply(next)),
                next -> surprise.showBackToCastle(screen, "Maya", "Red", 4, next),
                next -> surprise.showBackThreeSquares(screen, "Maya", "Red", 1, 2, next),
                next -> surprise.showLoseNextTurn(screen, "Maya", next),
                next -> surprise.showExtraTurnWithUltraBoost(screen, "Maya", next),
                next -> surprise.showOpponentMovesBack(screen, "Maya", opponents, colours,
                        List.of(true, true, true),
                        List.of(Map.of(1, 3, 2, 3, 3, 1, 4, 2), Map.of(2, 3), Map.of(4, 1)), 6,
                        reportPick.apply(next, "three opponents, four pieces"), reportCancel.apply(next)),
                next -> surprise.showOpponentMovesBack(screen, "Maya", opponents, colours,
                        List.of(false, false, false), List.of(Map.of(), Map.of(), Map.of()), 2,
                        reportPick.apply(next, "no opponent eligible"), reportCancel.apply(next)));
        int[] current = {0};
        Runnable[] showNext = new Runnable[1];
        showNext[0] = () -> {
            if (current[0] < events.size()) {
                events.get(current[0]++).accept(showNext[0]);
            } else {
                board.showMessage("Surprise preview finished: all six events and the extra cases of event 2 were shown.");
                dice.setRollEnabled(true);
            }
        };
        dice.setRollEnabled(false);
        showNext[0].run();
    }

    /**
     * Development only: the question list with made-up questions, one of them long enough to wrap.
     * Nothing is read from or written to the real question bank. All buttons work on the in-memory
     * preview list.
     */
    private static Parent devQuestionListPreview(Consumer<Parent> showScreen, Runnable onBack) {
        record SampleQuestion(String text, List<String> choices, int correctIndex, String difficulty) { }
        List<SampleQuestion> samples = new ArrayList<>(List.of(
                new SampleQuestion("Preview question: which colour is the sky on a clear day?",
                        List.of("Green", "Blue", "Red", "Yellow"), 1, "Easy"),
                new SampleQuestion("Preview question: how many sides does a square have?",
                        List.of("Two", "Three", "Five", "Four"), 3, "Easy"),
                new SampleQuestion("Preview question: this long made-up question checks that the text wraps inside its "
                        + "column instead of being cut off. It goes on for a while, describing nothing in "
                        + "particular, so that the row has to grow to two or three lines at the default "
                        + "window size and stays readable when the window is made narrower.",
                        List.of("A made-up answer that is also long enough to wrap onto a second line in its column",
                                "Short choice B", "Short choice C", "Short choice D"), 0, "Hard"),
                new SampleQuestion("Preview question: which planet is closest to the Sun?",
                        List.of("Venus", "Mars", "Mercury", "Jupiter"), 2, "Medium"),
                new SampleQuestion("Preview question: what is 7 times 8?",
                        List.of("56", "48", "64", "54"), 0, "Medium")));
        QuestionListView list = new QuestionListView();
        Runnable refresh = () -> {
            List<String> texts = samples.stream().map(SampleQuestion::text).toList();
            List<String> difficulties = samples.stream().map(SampleQuestion::difficulty).toList();
            List<String> correctAnswers = samples.stream()
                    .map(q -> (q.correctIndex() + 1) + ". " + q.choices().get(q.correctIndex()))
                    .toList();
            list.showQuestions(texts, difficulties, correctAnswers);
            list.showCounts(texts.size(), Collections.frequency(difficulties, "Easy"),
                    Collections.frequency(difficulties, "Medium"), Collections.frequency(difficulties, "Hard"));
        };
        QuestionFormView form = new QuestionFormView();
        int[] editingIndex = {-1};
        form.setOnCancel(() -> showScreen.accept(list.getRoot()));
        form.setOnSave((text, choices, correctIndex, difficulty) -> {
            if (text == null || text.isBlank() || choices.stream().anyMatch(c -> c == null || c.isBlank())
                    || correctIndex < 0 || difficulty == null) {
                form.showError("Preview: fill in the question text, all four choices, the correct answer and difficulty.");
                return;
            }
            SampleQuestion updated = new SampleQuestion(text.strip(),
                    choices.stream().map(String::strip).toList(), correctIndex, difficulty);
            if (editingIndex[0] >= 0) {
                samples.set(editingIndex[0], updated);
                list.showStatus("Preview: question updated.", false);
            } else {
                samples.add(updated);
                list.showStatus("Preview: question added.", false);
            }
            refresh.run();
            showScreen.accept(list.getRoot());
        });
        ChangePasswordView password = new ChangePasswordView();
        password.setOnCancel(() -> {
            password.clearPasswords();
            showScreen.accept(list.getRoot());
        });
        password.setOnSave((first, second) -> {
            if (first == null || first.isBlank() || second == null || second.isBlank()) {
                password.showError("The password cannot be empty.");
                return;
            }
            if (!first.equals(second)) {
                password.showError("The new password entries don't match.");
                return;
            }
            password.clearPasswords();
            list.showStatus("Preview: administrator password changed.", false);
            showScreen.accept(list.getRoot());
        });
        list.setOnAdd(() -> {
            list.clearStatus();
            editingIndex[0] = -1;
            form.showAdd();
            showScreen.accept(form.getRoot());
        });
        list.setOnEdit(() -> {
            int idx = list.selectedQuestionIndex();
            if (idx < 0 || idx >= samples.size()) {
                return;
            }
            list.clearStatus();
            editingIndex[0] = idx;
            SampleQuestion chosen = samples.get(idx);
            form.showEdit(chosen.text(), chosen.choices(), chosen.correctIndex(), chosen.difficulty());
            showScreen.accept(form.getRoot());
        });
        list.setOnDelete(() -> {
            int idx = list.selectedQuestionIndex();
            if (idx < 0 || idx >= samples.size()) {
                return;
            }
            if (!list.confirmDelete(samples.get(idx).text())) {
                return;
            }
            samples.remove(idx);
            refresh.run();
            list.showStatus("Preview: question deleted.", false);
        });
        list.setOnChangePassword(() -> {
            list.clearStatus();
            password.reset();
            showScreen.accept(password.getRoot());
            password.focusNewPassword();
        });
        list.setOnBack(onBack);
        refresh.run();
        return list.getRoot();
    }

    /**
     * Development only: the Add / Edit Question form filled with a made-up question.
     * Nothing is read from or written to the real question bank.
     */
    private static Parent devQuestionFormPreview(Runnable onBack) {
        QuestionFormView form = new QuestionFormView();
        form.showEdit(
                "Preview question: which colour is the sky on a clear day?",
                List.of("Green", "Blue", "Red", "Yellow"),
                1,
                "Easy");
        form.setOnSave((text, choices, correctIndex, difficulty) -> {
            if (text == null || text.isBlank()) {
                form.showError("Please enter the question text.");
            } else if (choices.stream().anyMatch(c -> c == null || c.isBlank())) {
                form.showError("Please enter all four answer choices.");
            } else if (correctIndex < 0) {
                form.showError("Please select the correct answer.");
            } else if (difficulty == null) {
                form.showError("Please select a difficulty (Easy, Medium or Hard).");
            } else {
                form.clearError();
                onBack.run();
            }
        });
        form.setOnCancel(onBack);
        return form.getRoot();
    }

    /**
     * Development only: the Change Password screen with made-up validation only.
     * Nothing is read from or written to the real question bank.
     */
    private static Parent devPasswordPreview(Runnable onBack) {
        ChangePasswordView view = new ChangePasswordView();
        view.setOnSave((first, second) -> {
            if (first == null || first.isBlank() || second == null || second.isBlank()) {
                view.showError("The password cannot be empty.");
                return;
            }
            if (!first.equals(second)) {
                view.showError("The new password entries don't match.");
                return;
            }
            view.clearPasswords();
            onBack.run();
        });
        view.setOnCancel(() -> {
            view.clearPasswords();
            onBack.run();
        });
        view.focusNewPassword();
        return view.getRoot();
    }

    /**
     * Development only: the dice area on its own, stepping through one case per Roll press with
     * fixed values (no game is played).
     */
    private static Parent devDicePreview() {
        DiceView dice = new DiceView();
        Label caption = new Label("Press Roll for case 1 of 6: Easy, 4.");
        caption.getStyleClass().add("ludo-message");
        caption.setWrapText(true);
        List<String> captions = List.of(
                "Case 1 of 6: Easy, 4.",
                "Case 2 of 6: Medium, 6 and 3, 12 steps on the shared path.",
                "Case 3 of 6: Medium, 5 and 1, 0 steps on the shared path.",
                "Case 4 of 6: Medium, 6 and 1, 0 steps on the shared path; the 6 still counts for leaving the Castle.",
                "Case 5 of 6: UltraBoost surprise turn, 4 and 6, 20 steps on the shared path.",
                "Case 6 of 6: Medium again, 2 and 2, 2 steps on the shared path. End of preview.");
        List<Runnable> cases = List.of(
                () -> dice.showResult(4),
                () -> { dice.setMediumMode(); dice.showMediumResult(6, 3, 12); },
                () -> dice.showMediumResult(5, 1, 0),
                () -> dice.showMediumResult(6, 1, 0),
                () -> { dice.setUltraBoostTurn(); dice.showMediumResult(4, 6, 20); },
                () -> { dice.setMediumMode(); dice.showMediumResult(2, 2, 2, () -> dice.setRollEnabled(false)); });
        int[] next = {0};
        dice.setOnRoll(() -> {
            if (next[0] >= cases.size()) return;
            caption.setText(captions.get(next[0]));
            cases.get(next[0]++).run();
        });
        VBox side = new VBox(16, dice.getRoot(), caption);
        side.setMaxWidth(250);
        StackPane page = new StackPane(side);
        StackPane.setAlignment(side, Pos.TOP_CENTER);
        page.getStyleClass().add("ludo-board-screen");
        return page;
    }

    /**
     * Development only: a Medium sample question, then a Hard one, then a very long Easy one, each
     * after Continue. The preview,
     * not the dialog, decides right and wrong; Roll is unavailable while a question is open.
     */
    private static void devQuestionPreview(BoardView board) {
        record Sample(String player, String level, String text, List<String> answers, int correct, int squares) { }
        List<Sample> samples = List.of(
                new Sample("Maya", "Medium",
                        "Which design pattern lets an object notify its dependents when its state changes?",
                        List.of("Singleton", "Factory Method", "Observer", "Adapter"), 3, 2),
                new Sample("Daniel", "Hard",
                        "Which UML diagram shows the order of messages between objects over time?",
                        List.of("Class diagram", "Sequence diagram", "Use case diagram", "Component diagram"), 2, 3),
                new Sample("Noa", "Easy",
                        "A team is building a desktop board game with a strict Model-View-Controller split. The "
                                + "game rules, the board and the dice live in the Model; the screens live in the View; "
                                + "and the Controller connects them. During a review, a teammate notices that one of "
                                + "the screens has started reading the board directly so that it can redraw the pieces "
                                + "faster, and another screen now decides on its own whether a move is legal before "
                                + "asking anyone. The team agrees that both shortcuts break the design they documented, "
                                + "even though the game still plays correctly today. Which change brings both screens "
                                + "back in line with the documented design while keeping the behaviour the players see "
                                + "exactly the same as it is now?",
                        List.of("Let the Model notify the Controller of every change, and have the Controller tell "
                                        + "each screen what to draw and which moves it may offer, using plain values only.",
                                "Copy the move rules into every screen that needs them, so that each screen can check "
                                        + "a move by itself without waiting for the Controller or the Model to answer.",
                                "Give every screen a direct reference to the Model, but promise in a code comment that "
                                        + "the screens will only ever read from it and never change anything there.",
                                "Merge the Controller into the Model, so that there is one place less to update and "
                                        + "the screens can talk to the rules and the board through a single class."),
                        1, 1));
        DiceView dice = board.getDiceView();
        QuestionView dialog = new QuestionView();
        int[] current = {0};
        Runnable open = () -> {
            Sample sample = samples.get(current[0]);
            dice.setEffectResolving(true);
            dialog.show(board.getRoot(), sample.player(), sample.level(), sample.text(), sample.answers());
        };
        dialog.setOnAnswerChosen(number -> {
            Sample sample = samples.get(current[0]);
            boolean correct = number == sample.correct();
            dialog.showFeedback(correct, sample.correct(),
                    (correct ? "Move forward " : "Move back ") + sample.squares()
                            + (sample.squares() == 1 ? " square" : " squares"));
        });
        dialog.setOnContinue(() -> {
            dice.setEffectResolving(false);
            if (++current[0] < samples.size()) {
                open.run();
            }
        });
        open.run();
    }

    /**
     * Development only: a real Medium board exactly as the Model builds it, special squares
     * included, with the sample players' names in their Castles. No game is played; Roll is
     * unavailable.
     */
    private static void devMediumBoardPreview(BoardView board, List<String> names, List<String> colours) {
        BoardSquares.medium().showOn(board);
        board.showPlayers(colours, names);
        board.getDiceView().setRollEnabled(false);
        board.showMessage("Medium board preview: the board as the Model builds it.");
    }

    /**
     * Development only: a real Hard board exactly as the Model builds it, special squares
     * included, with the sample players' names in their Castles. No game is played; Roll is
     * unavailable.
     */
    private static void devHardBoardPreview(BoardView board, List<String> names, List<String> colours) {
        BoardSquares.hard().showOn(board);
        board.showPlayers(colours, names);
        board.getDiceView().setRollEnabled(false);
        board.showMessage("Hard board preview: the board as the Model builds it.");
    }

    /**
     * Starts JavaFX, which then calls {@code start}. The JAR starts through {@link Main} instead.
     *
     * @param args command-line arguments; a developer-preview screen name opens that screen
     */
    public static void main(String[] args) {
        // Launch the JavaFX runtime, which calls start()
        launch(args);
    }
}
