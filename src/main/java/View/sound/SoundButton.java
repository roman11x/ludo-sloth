package View.sound;

import java.util.Map;

import View.material.MaterialSwitch;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.SplitMenuButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.shape.Arc;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Shape;
import javafx.stage.PopupWindow;

/** A loudspeaker that mutes the sound effects. Its arrow opens a small window to choose which ones to hear. */
public final class SoundButton extends SplitMenuButton {

    /**
     * @param on     whether effects are heard at all; pressing the loudspeaker changes it
     * @param groups whether each kind of effect is heard, in the order shown
     */
    public SoundButton(BooleanProperty on, Map<SoundGroup, BooleanProperty> groups) {
        getStyleClass().add("sound-button");
        setGraphic(loudspeaker(on));
        setOnAction(event -> on.set(!on.get()));
        accessibleTextProperty().bind(Bindings.when(on).then("Mute sound effects").otherwise("Unmute sound effects"));
        Tooltip tooltip = new Tooltip();
        tooltip.textProperty().bind(accessibleTextProperty());
        setTooltip(tooltip);
        groups.forEach((group, heard) -> {
            CustomMenuItem item = new CustomMenuItem(row(group.text(), heard), false);
            item.setOnAction(event -> heard.set(!heard.get()));
            item.disableProperty().bind(on.not());
            getItems().add(item);
        });
        setOnShown(event -> alignRight(getItems().getFirst().getParentPopup()));
    }

    /** The button is at the right edge of its screen, so its window opens to the left. */
    private void alignRight(ContextMenu window) {
        window.setAnchorLocation(PopupWindow.AnchorLocation.CONTENT_TOP_RIGHT);
        window.setAnchorX(localToScreen(getLayoutBounds()).getMaxX());
    }

    private static HBox row(String text, BooleanProperty heard) {
        MaterialSwitch control = new MaterialSwitch(text);
        control.selectedProperty().bind(heard);
        // The whole row is pressed, by mouse or keyboard, so the switch must not answer as well
        control.setMouseTransparent(true);
        control.setFocusTraversable(false);
        Label label = new Label(text);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        HBox row = new HBox(24, label, control);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("sound-row");
        return row;
    }

    /** Sound waves while the effects are on, a cross while they are muted. */
    private static Group loudspeaker(BooleanProperty on) {
        Polygon horn = new Polygon(0, 10, 7, 10, 16, 2, 16, 30, 7, 22, 0, 22);
        horn.getStyleClass().add("sound-horn");
        Group waves = lines(new Arc(16, 16, 7, 7, -50, 100), new Arc(16, 16, 14, 14, -50, 100));
        waves.visibleProperty().bind(on);
        Group cross = lines(new Line(21, 11, 30, 21), new Line(21, 21, 30, 11));
        cross.visibleProperty().bind(on.not());
        return new Group(horn, waves, cross);
    }

    private static Group lines(Shape... shapes) {
        for (Shape shape : shapes) {
            shape.getStyleClass().add("sound-line");
        }
        return new Group(shapes);
    }
}
