package Controller.music;

import java.nio.file.Path;

/** Application-specific locations; the Model accepts explicit paths and knows no user home. */
public final class MusicPaths {
    private MusicPaths() { }

    /** Metadata file below the current user's application folder; does not create it. */
    public static Path settingsFile() {
        return Path.of(System.getProperty("user.home"), "Ludo Sloth", "music", "settings.properties");
    }

    /** Directory containing owned MP3 copies; originals can be moved after successful import. */
    public static Path libraryDirectory() { return settingsFile().getParent().resolve("tracks"); }
}
