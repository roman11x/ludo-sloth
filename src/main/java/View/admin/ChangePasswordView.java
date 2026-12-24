package View.admin;

import java.util.function.BiConsumer;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Displays the Change Password screen of Question Administration (UI-039, ADM-008): two masked
 * password fields, Save and Cancel. Never displays or logs entered passwords.
 */
public class ChangePasswordView {

    private static final double FIELD_WIDTH = 340;

    private final ScrollPane root;
    private final PasswordField newPasswordField = new PasswordField();
    private final PasswordField confirmPasswordField = new PasswordField();
    private final Label errorText = new Label();
    private final HBox errorBox = new HBox(10);
    private final Button saveButton = new Button("Change Password");
    private final Button cancelButton = new Button("Cancel");
    private BiConsumer<String, String> onSave;

    /** Builds the Change Password screen with empty masked fields and no error message. */
    public ChangePasswordView() {
        Label title = new Label("Change Password");
        title.getStyleClass().add("ludo-screen-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);

        Label hint = new Label("Enter the new administrator password twice.");
        hint.getStyleClass().add("ludo-hint");
        hint.setWrapText(true);

        Label newLabel = new Label("New password");
        newLabel.getStyleClass().add("ludo-section-label");
        newLabel.setLabelFor(newPasswordField);
        newPasswordField.getStyleClass().add("ludo-text-field");
        newPasswordField.setPrefWidth(FIELD_WIDTH);
        newPasswordField.setMaxWidth(FIELD_WIDTH);
        newPasswordField.setAccessibleText("New administrator password");
        newPasswordField.setOnAction(event -> confirmPasswordField.requestFocus());
        VBox newFieldBox = new VBox(6, newLabel, newPasswordField);
        newFieldBox.setMaxWidth(FIELD_WIDTH);

        Label confirmLabel = new Label("Confirm new password");
        confirmLabel.getStyleClass().add("ludo-section-label");
        confirmLabel.setLabelFor(confirmPasswordField);
        confirmPasswordField.getStyleClass().add("ludo-text-field");
        confirmPasswordField.setPrefWidth(FIELD_WIDTH);
        confirmPasswordField.setMaxWidth(FIELD_WIDTH);
        confirmPasswordField.setAccessibleText("Confirm new administrator password");
        confirmPasswordField.setOnAction(event -> submit());
        VBox confirmFieldBox = new VBox(6, confirmLabel, confirmPasswordField);
        confirmFieldBox.setMaxWidth(FIELD_WIDTH);

        Label errorTag = new Label("Error");
        errorTag.getStyleClass().add("ludo-tag");
        errorTag.setMinWidth(Region.USE_PREF_SIZE);
        errorText.getStyleClass().add("setup-message-text");
        errorText.setWrapText(true);
        errorText.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(errorText, Priority.ALWAYS);
        errorBox.getChildren().addAll(errorTag, errorText);
        errorBox.setAlignment(Pos.TOP_LEFT);
        errorBox.getStyleClass().add("setup-messages");
        errorBox.setMaxWidth(FIELD_WIDTH);
        errorBox.setAccessibleRole(AccessibleRole.TEXT);
        errorBox.setFocusTraversable(true);
        errorBox.setVisible(false);
        errorBox.setManaged(false);

        cancelButton.getStyleClass().addAll("ludo-button", "ludo-button-secondary", "admin-action-button");
        cancelButton.setMinWidth(Region.USE_PREF_SIZE);
        saveButton.getStyleClass().addAll("ludo-button", "ludo-button-primary", "admin-action-button");
        saveButton.setMinWidth(Region.USE_PREF_SIZE);
        saveButton.setOnAction(event -> submit());
        FlowPane buttons = new FlowPane(16, 10, cancelButton, saveButton);
        buttons.setAlignment(Pos.CENTER);

        VBox content = new VBox(16, title, hint, newFieldBox, confirmFieldBox, errorBox, buttons);
        content.setAlignment(Pos.CENTER);
        content.getStyleClass().add("ludo-setup-page");
        content.setMaxWidth(440);
        content.setMaxHeight(Region.USE_PREF_SIZE);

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
     * Sets what happens when Change Password is pressed or Enter is pressed in the confirmation
     * field. {@code action} receives the first and second entries. {@code null} means nothing happens.
     */
    public void setOnSave(BiConsumer<String, String> action) {
        onSave = action;
    }

    /**
     * Sets what happens when Cancel is pressed. {@code null} means nothing happens.
     */
    public void setOnCancel(Runnable action) {
        cancelButton.setOnAction(action == null ? null : event -> action.run());
    }

    /**
     * Clears both password fields and hides any previous error message.
     */
    public void reset() {
        clearPasswords();
        clearError();
        root.setVvalue(0);
    }

    /**
     * Puts keyboard focus in the new-password field once the screen is showing.
     */
    public void focusNewPassword() {
        Platform.runLater(newPasswordField::requestFocus);
    }

    /**
     * Shows a rejection or save error message without revealing any password.
     */
    public void showError(String message) {
        errorText.setText(message == null ? "" : message);
        errorBox.setAccessibleText("Error: " + errorText.getText());
        errorBox.setVisible(true);
        errorBox.setManaged(true);
        errorBox.requestFocus();
    }

    /**
     * Hides the error message.
     */
    public void clearError() {
        errorText.setText("");
        errorBox.setAccessibleText(null);
        errorBox.setVisible(false);
        errorBox.setManaged(false);
    }

    /**
     * Empties both password fields so no password stays in memory inside the controls.
     */
    public void clearPasswords() {
        newPasswordField.clear();
        confirmPasswordField.clear();
    }

    private void submit() {
        if (onSave != null) {
            onSave.accept(newPasswordField.getText(), confirmPasswordField.getText());
        }
    }
}
