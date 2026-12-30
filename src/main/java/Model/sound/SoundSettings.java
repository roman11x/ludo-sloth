package Model.sound;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * Which sound effects the player wants to hear, kept in a file of lines such as {@code muted=true}.
 *
 * @param muted       whether all of them are off
 * @param mutedGroups the names of the kinds that are off even when {@code muted} is not
 */
public record SoundSettings(boolean muted, List<String> mutedGroups) {

    private static final String MUTED = "muted";
    private static final String MUTED_GROUPS = "muted-groups";

    /** Reads the settings. Without a file that can be read, nothing is muted. */
    public static SoundSettings load(Path file) {
        Properties lines = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            lines.load(reader);
        } catch (IOException | IllegalArgumentException unreadable) {
            return new SoundSettings(false, List.of());
        }
        return new SoundSettings(Boolean.parseBoolean(lines.getProperty(MUTED)),
                List.of(lines.getProperty(MUTED_GROUPS, "").split(",")));
    }

    /**
     * Saves the settings, creating the file and its folder if needed.
     *
     * @throws IOException if they cannot be saved
     */
    public void save(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.write(file, List.of(MUTED + "=" + muted, MUTED_GROUPS + "=" + String.join(",", mutedGroups)));
    }
}
