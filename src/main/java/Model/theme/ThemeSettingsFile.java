package Model.theme;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Properties;
import java.util.regex.Pattern;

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
    private static final String MATCH_DESKTOP = "match-desktop";
    private static final String DESKTOP_COLOR = "desktop-color";
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    private final Path path;

    /** @param path the file; it does not have to exist */
    public ThemeSettingsFile(Path path) {
        this.path = Objects.requireNonNull(path, "path");
    }

    /**
     * Reads the settings, with the default for each one that is missing or not understood. A file from
     * before the game could match the desktop therefore keeps its palette.
     *
     * @param firstLook the settings to use if there is no file that can be read
     */
    public ThemeSettings load(ThemeSettings firstLook) {
        Properties lines = new Properties();
        try (Reader reader = Files.newBufferedReader(path)) {
            lines.load(reader);
        } catch (IOException | IllegalArgumentException unreadable) {
            // Missing, not accessible, or not a text file of this kind
            return firstLook;
        }
        return new ThemeSettings("true".equalsIgnoreCase(lines.getProperty(MATCH_DESKTOP, "").strip()),
                color(lines.getProperty(DESKTOP_COLOR, "").strip()),
                palette(lines.getProperty(PALETTE)), isDark(lines.getProperty(THEME)));
    }

    private static OptionalInt color(String hex) {
        return COLOR.matcher(hex).matches()
                ? OptionalInt.of(Integer.parseInt(hex.substring(1), 16)) : OptionalInt.empty();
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
     * Saves the settings, creating the file and its folder if needed. They are written to a temporary
     * file first, which then takes the place of the old one: in a single step where the file system
     * can do that, so that there is always a complete file.
     *
     * @throws IOException if the settings cannot be saved. The old file is then unchanged, unless the
     *                     file system has no single-step replacement and the replacement itself failed
     */
    public void save(ThemeSettings settings) throws IOException {
        Path folder = path.toAbsolutePath().getParent();
        Files.createDirectories(folder);
        Path complete = Files.createTempFile(folder, "appearance", ".tmp");
        try {
            List<String> lines = new ArrayList<>(List.of(
                    MATCH_DESKTOP + "=" + settings.matchDesktop(),
                    PALETTE + "=" + settings.palette().name().toLowerCase(Locale.ROOT),
                    THEME + "=" + (settings.dark() ? DARK : LIGHT)));
            settings.desktopColor().ifPresent(color ->
                    lines.add(DESKTOP_COLOR + "=" + String.format("#%06x", color)));
            Files.write(complete, lines);
            replace(complete);
        } finally {
            Files.deleteIfExists(complete);
        }
    }

    private void replace(Path complete) throws IOException {
        try {
            Files.move(complete, path, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException | FileAlreadyExistsException notSupported) {
            // Java leaves it to the file system whether a single step may replace an existing file
            Files.move(complete, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
