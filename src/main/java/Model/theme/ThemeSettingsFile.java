package Model.theme;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Properties;

/**
 * Reads and writes the appearance settings, as lines such as {@code palette=mermaid}.
 * <p>
 * The look of the game is never worth an error message at startup: whatever cannot be read, from a
 * missing file to one unknown value, quietly gets its default.
 */
public final class ThemeSettingsFile {

    private static final String PALETTE = "palette";
    private static final String THEME = "theme";
    private static final String DARK = "dark";
    private static final String LIGHT = "light";

    private final Path path;

    /** @param path the file; it does not have to exist */
    public ThemeSettingsFile(Path path) {
        this.path = Objects.requireNonNull(path, "path");
    }

    /** Reads the settings, with the default for each one that is missing or not understood. */
    public ThemeSettings load() {
        Properties lines = new Properties();
        try (Reader reader = Files.newBufferedReader(path)) {
            lines.load(reader);
        } catch (IOException | IllegalArgumentException unreadable) {
            // Missing, not accessible, or not a text file of this kind
            return ThemeSettings.DEFAULT;
        }
        return new ThemeSettings(palette(lines.getProperty(PALETTE)), isDark(lines.getProperty(THEME)));
    }

    private static BuiltInPalette palette(String name) {
        for (BuiltInPalette palette : BuiltInPalette.values()) {
            if (name != null && palette.name().equalsIgnoreCase(name.strip())) {
                return palette;
            }
        }
        return ThemeSettings.DEFAULT.palette();
    }

    private static boolean isDark(String theme) {
        String name = theme == null ? "" : theme.strip();
        return DARK.equalsIgnoreCase(name) || (!LIGHT.equalsIgnoreCase(name) && ThemeSettings.DEFAULT.dark());
    }

    /**
     * Saves the settings, creating the file and its folder if needed. The old file is replaced only
     * once the new one is complete.
     *
     * @throws IOException if they cannot be written; the old file is then unchanged
     */
    public void save(ThemeSettings settings) throws IOException {
        Path folder = path.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path complete = Files.createTempFile(folder, "appearance", ".tmp");
        try {
            Files.write(complete, List.of(
                    PALETTE + "=" + settings.palette().name().toLowerCase(Locale.ROOT),
                    THEME + "=" + (settings.dark() ? DARK : LIGHT)));
            Files.move(complete, path, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(complete);
        }
    }
}
