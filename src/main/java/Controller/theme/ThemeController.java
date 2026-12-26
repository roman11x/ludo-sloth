package Controller.theme;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import Model.theme.ThemeSettings;
import Model.theme.ThemeSettingsFile;

/**
 * Keeps the look of the whole application in step with the player's settings: reads them at startup,
 * and applies and saves every change at once. There is one for as long as the application runs.
 */
public class ThemeController {

    private final ThemeSettingsFile file;
    private final Consumer<Map<String, String>> showColors;
    private ThemeSettings settings;

    /**
     * Reads the settings. Nothing is shown until {@link #apply()}.
     *
     * @param settingsFile where the settings are kept, normally {@link AppearanceFile#path()}
     * @param showColors   gives the application's window new colours, by role name
     */
    public ThemeController(Path settingsFile, Consumer<Map<String, String>> showColors) {
        this.file = new ThemeSettingsFile(settingsFile);
        this.showColors = Objects.requireNonNull(showColors, "showColors");
        this.settings = file.load();
    }

    /** The settings in use. */
    public ThemeSettings settings() {
        return settings;
    }

    /** Shows the application in the colours of the current settings. */
    public void apply() {
        showColors.accept(settings.palette().colors(settings.dark()).asHex());
    }

    /** Uses other settings until the application closes, without saving them. */
    public void preview(ThemeSettings newSettings) {
        settings = Objects.requireNonNull(newSettings, "newSettings");
        apply();
    }

    /**
     * Uses other settings from now on.
     *
     * @return whether they were saved; if not, they still apply until the application closes
     */
    public boolean change(ThemeSettings newSettings) {
        preview(newSettings);
        try {
            file.save(newSettings);
            return true;
        } catch (IOException notSaved) {
            return false;
        }
    }
}
