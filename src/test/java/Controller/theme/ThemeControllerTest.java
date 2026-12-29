package Controller.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.theme.BuiltInPalette;
import Model.theme.ThemeSettings;

class ThemeControllerTest {

    private static final ThemeSettings DARK_MERMAID = new ThemeSettings(BuiltInPalette.MERMAID, true);

    @TempDir
    private Path folder;
    private final List<Map<String, String>> shown = new ArrayList<>();

    @Test
    void newInstallationStartsWithTheDefaultAndWritesNothing() {
        ThemeController theme = start("appearance.properties");
        theme.apply();
        assertEquals(List.of(colors(ThemeSettings.DEFAULT)), shown);
        assertFalse(Files.exists(folder.resolve("appearance.properties")));
    }

    @Test
    void changeIsShownAtOnceAndKeptForTheNextStart() {
        assertTrue(start("appearance.properties").change(DARK_MERMAID));
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
        assertEquals(DARK_MERMAID, start("appearance.properties").settings());
    }

    @Test
    void previewIsNotKept() {
        start("appearance.properties").preview(DARK_MERMAID);
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
        assertEquals(ThemeSettings.DEFAULT, start("appearance.properties").settings());
    }

    @Test
    void changeThatCannotBeSavedStillApplies() throws IOException {
        // The settings' folder cannot be created, because a file has its name
        Files.createFile(folder.resolve("Ludo Sloth"));
        ThemeController theme = start("Ludo Sloth/appearance.properties");
        assertFalse(theme.change(DARK_MERMAID));
        assertEquals(DARK_MERMAID, theme.settings());
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
    }

    private ThemeController start(String file) {
        return new ThemeController(folder.resolve(file), shown::add);
    }

    private static Map<String, String> colors(ThemeSettings settings) {
        return settings.palette().colors(settings.dark()).asHex();
    }
}
