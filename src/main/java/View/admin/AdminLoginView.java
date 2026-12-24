package View.admin;

import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Displays the administrator login screen: a masked password field, Log In and Back to Main Menu.
 */
public class AdminLoginView {

    private static final double FIELD_WIDTH = 340;

    private final ScrollPane root;
    private final PasswordField passwordField = new PasswordField();
    private final Button logInButton;
    private final Button backButton;
    private final Label messageText = new Label();
    private final VBox messageBox;
    private Consumer<String> onLogIn;

    /** Builds the login screen with an empty password field and no message. */
    public AdminLoginView() {
        Label title = new Label("Question Administration");
        title.getStyleClass().add("ludo-screen-title");
        title.setWrapText(true);
        Label hint = new Label("Enter the administrator password to manage the question bank.");
        hint.getStyleClass().add("ludo-hint");
        hint.setWrapText(true);

        Label fieldLabel = new Label("Password");
        fieldLabel.getStyleClass().add("ludo-section-label");
        fieldLabel.setLabelFor(passwordField);
        passwordField.getStyleClass().add("ludo-text-field");
        passwordField.setPrefWidth(FIELD_WIDTH);
        passwordField.setMaxWidth(FIELD_WIDTH);
        passwordField.setAccessibleText("Administrator password");
        // Enter in the field submits, like Log In
        passwordField.setOnAction(event -> submit());
        VBox field = new VBox(6, fieldLabel, passwordField);
        field.setMaxWidth(FIELD_WIDTH);

        // Failure message, hidden until a login attempt fails
        messageText.getStyleClass().add("setup-message-text");
        messageText.setWrapText(true);
        messageText.setMinHeight(Region.USE_PREF_SIZE);
        messageBox = new VBox(messageText);
        messageBox.getStyleClass().add("setup-messages");
        messageBox.setMaxWidth(FIELD_WIDTH);
        messageBox.setMinHeight(Region.USE_PREF_SIZE);
        messageBox.setAccessibleRole(AccessibleRole.TEXT);
        messageBox.setVisible(false);
        messageBox.setManaged(false);

        logInButton = new Button("Log In");
        logInButton.getStyleClass().addAll("ludo-button", "ludo-button-primary");
        logInButton.setOnAction(event -> submit());
        backButton = new Button("Back to Main Menu");
        backButton.getStyleClass().addAll("ludo-button", "ludo-button-secondary");
        VBox buttons = new VBox(24, logInButton, backButton);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(20, title, hint, field, messageBox, buttons);
        content.setAlignment(Pos.CENTER);
        content.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        content.getStyleClass().add("ludo-root");
        root = new ScrollPane(new StackPane(content));
        root.setFitToWidth(true);
        root.setFitToHeight(true);
        root.setFocusTraversable(false);
        root.getStyleClass().addAll("ludo-setup", "ludo-setup-scroll");
    }

    /**
     * Returns the root node of this screen, ready to be placed in a scene.
     */
    public Parent getRoot() {
        return root;
    }

    /**
     * Sets what happens when Log In is pressed or Enter is pressed in the password field.
     * {@code action} receives the entered password. {@code null} means nothing happens.
     */
    public void setOnLogIn(Consumer<String> action) {
        onLogIn = action;
    }

    /**
     * Sets what happens when "Back to Main Menu" is pressed. {@code null} means nothing happens.
     */
    public void setOnBack(Runnable action) {
        backButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Puts the keyboard focus in the password field once the screen is showing.
     */
    public void focusPassword() {
        Platform.runLater(passwordField::requestFocus);
    }

    /**
     * Shows that the login failed: clears the password field, shows {@code message} and puts the
     * focus back in the field so the administrator can retry.
     */
    public void showLoginFailed(String message) {
        passwordField.clear();
        messageText.setText(message == null ? "" : message);
        messageBox.setAccessibleText(messageText.getText());
        messageBox.setVisible(true);
        messageBox.setManaged(true);
        passwordField.requestFocus();
    }

    /**
     * Empties the password field and hides any failure message.
     */
    public void clearPassword() {
        passwordField.clear();
        messageBox.setVisible(false);
        messageBox.setManaged(false);
    }

    private void submit() {
        if (onLogIn != null) {
            onLogIn.accept(passwordField.getText());
        }
    }
}
