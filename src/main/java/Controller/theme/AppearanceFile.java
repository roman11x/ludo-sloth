package Controller.theme;

import java.nio.file.Path;

/**
 * The one location of the player's appearance settings, next to the game history
 * ({@link Controller.history.HistoryFile}).
 */
public final class AppearanceFile {

    private AppearanceFile() {
    }

    /**
     * Returns {@code <user home>/Ludo Sloth/appearance.properties}. The file is created when the
     * player first changes a setting.
     */
    public static Path path() {
        return Path.of(System.getProperty("user.home"), "Ludo Sloth", "appearance.properties");
    }
}
