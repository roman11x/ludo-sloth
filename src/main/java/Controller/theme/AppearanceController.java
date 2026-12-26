package Controller.theme;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import Controller.DisplayNames;
import Model.theme.BuiltInPalette;
import Model.theme.ThemeSettings;
import View.menu.AppearanceView;
import javafx.scene.Parent;

/** Connects the Appearance screen to the {@link ThemeController}: every choice applies at once. */
public class AppearanceController {

    private final Consumer<Parent> showScreen;
    private final ThemeController theme;
    private final AppearanceView view;

    /**
     * @param showScreen puts a screen's root node into the application window
     * @param onBack     what "Back to Main Menu" does
     * @param theme      the application's theme
     */
    public AppearanceController(Consumer<Parent> showScreen, Runnable onBack, ThemeController theme) {
        this.showScreen = Objects.requireNonNull(showScreen, "showScreen");
        this.theme = Objects.requireNonNull(theme, "theme");
        view = new AppearanceView(Arrays.stream(BuiltInPalette.values()).map(DisplayNames::of).toList());
        view.setOnBack(Objects.requireNonNull(onBack, "onBack"));
        view.setOnPaletteChosen(index ->
                change(theme.settings().withPalette(BuiltInPalette.values()[index])));
        view.setOnDarkChanged(dark -> change(theme.settings().withDark(dark)));
        showSettings();
    }

    /** Shows the Appearance screen. */
    public void show() {
        showScreen.accept(view.getRoot());
    }

    private void change(ThemeSettings settings) {
        view.setSaveFailed(!theme.change(settings));
        showSettings();
    }

    private void showSettings() {
        ThemeSettings settings = theme.settings();
        // The samples follow the light or dark choice, so they show what a click would give
        view.showSettings(List.of(BuiltInPalette.values()).indexOf(settings.palette()), settings.dark(),
                Arrays.stream(BuiltInPalette.values())
                        .map(palette -> palette.colors(settings.dark()).asHex()).toList());
    }
}
