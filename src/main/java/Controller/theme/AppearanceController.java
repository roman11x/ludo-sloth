package Controller.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

import Controller.DisplayNames;
import Model.theme.BuiltInPalette;
import Model.theme.ThemeSettings;
import View.menu.AppearanceView;
import javafx.scene.Parent;

/** Connects the Appearance screen to the {@link ThemeController}: every choice applies at once. */
public class AppearanceController {

    private static final List<BuiltInPalette> PALETTES = List.of(BuiltInPalette.values());
    /** Where the desktop stands among the screen's choices; the palettes follow it. */
    private static final int DESKTOP = 0;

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
        Objects.requireNonNull(onBack, "onBack");
        List<String> names = new ArrayList<>(List.of("My desktop"));
        PALETTES.forEach(palette -> names.add(DisplayNames.of(palette)));
        view = new AppearanceView(names);
        view.setOnBack(() -> {
            theme.setOnDesktopChecked(null);
            onBack.run();
        });
        view.setOnPaletteChosen(index -> change(now ->
                index == DESKTOP ? now.withDesktop() : now.withPalette(PALETTES.get(index - 1))));
        view.setOnDarkChanged(dark -> change(now -> now.withDark(dark)));
        theme.setOnDesktopChecked(this::showSettings);
        showSettings();
    }

    /** Shows the Appearance screen. */
    public void show() {
        showScreen.accept(view.getRoot());
    }

    private void change(UnaryOperator<ThemeSettings> choice) {
        view.setSaveFailed(!theme.change(choice));
        showSettings();
    }

    private void showSettings() {
        ThemeSettings settings = theme.settings();
        // The samples follow the light or dark choice, so they show what a click would give
        List<Map<String, String>> samples = new ArrayList<>();
        samples.add(settings.desktopColor().isPresent()
                ? settings.withDesktop().colors().asHex() : Map.of());
        PALETTES.forEach(palette -> samples.add(palette.colors(settings.dark()).asHex()));
        int chosen = settings.matchDesktop() ? DESKTOP : 1 + PALETTES.indexOf(settings.palette());
        view.showSettings(chosen, settings.dark(), samples);
        view.showDesktopMessage(theme.isDesktopUnreadable() ? message(settings) : null);
    }

    private static String message(ThemeSettings settings) {
        return "Your wallpaper could not be read. Using " + (settings.desktopColor().isPresent()
                ? "the last colours found." : DisplayNames.of(settings.palette()) + " instead.");
    }
}
