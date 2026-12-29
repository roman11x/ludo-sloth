package Model.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThemeSettingsFileTest {

    @TempDir
    private Path folder;
    private Path path;
    private ThemeSettingsFile file;

    @BeforeEach
    void chooseFile() {
        path = folder.resolve("Ludo Sloth").resolve("appearance.properties");
        file = new ThemeSettingsFile(path);
    }

    @Test
    void missingFileGivesTheDefaults() {
        assertEquals(ThemeSettings.DEFAULT, file.load(ThemeSettings.DEFAULT));
        assertEquals(ThemeSettings.DEFAULT.withDesktop(), file.load(ThemeSettings.DEFAULT.withDesktop()));
    }

    @Test
    void desktopSettingsAreReadBackAsSaved() throws IOException {
        ThemeSettings settings = new ThemeSettings(BuiltInPalette.MERMAID, true).withDesktop();
        for (ThemeSettings saved : List.of(settings, settings.withDesktopColor(0x0000FF),
                settings.withDesktopColor(0x0000FF).withPalette(BuiltInPalette.FUTURE_CITY))) {
            file.save(saved);
            assertEquals(saved, file.load(ThemeSettings.DEFAULT));
        }
    }

    @Test
    void fileFromBeforeTheDesktopSettingKeepsItsPalette() throws IOException {
        write("palette=mermaid\ntheme=dark\n");
        assertEquals(new ThemeSettings(BuiltInPalette.MERMAID, true), file.load(ThemeSettings.DEFAULT.withDesktop()));
    }

    @Test
    void damagedDesktopColourDoesNotLoseTheOtherSettings() throws IOException {
        for (String color : List.of("blue", "#12345", "#1234567", "7d6ac0", "")) {
            write("match-desktop=TRUE\npalette=mermaid\ntheme=dark\ndesktop-color=" + color + "\n");
            assertEquals(new ThemeSettings(BuiltInPalette.MERMAID, true).withDesktop(),
                    file.load(ThemeSettings.DEFAULT));
        }
    }

    @Test
    void everyCombinationIsReadBackAsSaved() throws IOException {
        for (BuiltInPalette palette : BuiltInPalette.values()) {
            for (boolean dark : new boolean[] {true, false}) {
                ThemeSettings settings = new ThemeSettings(palette, dark);
                file.save(settings);
                assertEquals(settings, file.load(ThemeSettings.DEFAULT));
            }
        }
    }

    @Test
    void unknownPaletteDoesNotLoseTheOtherSetting() throws IOException {
        write("palette=sunset\ntheme=dark\n");
        assertEquals(ThemeSettings.DEFAULT.withDark(true), file.load(ThemeSettings.DEFAULT));
    }

    @Test
    void unknownThemeDoesNotLoseTheOtherSetting() throws IOException {
        write("palette=mermaid\ntheme=purple\n");
        assertEquals(ThemeSettings.DEFAULT.withPalette(BuiltInPalette.MERMAID), file.load(ThemeSettings.DEFAULT));
    }

    @Test
    void lettersCaseSpacesAndOtherLinesDoNotMatter() throws IOException {
        write("# mine\npalette = Future_City  \nother=1\nTHEME=x\ntheme= DARK \n");
        assertEquals(new ThemeSettings(BuiltInPalette.FUTURE_CITY, true), file.load(ThemeSettings.DEFAULT));
    }

    @Test
    void damagedFileGivesTheDefaults() throws IOException {
        // An incomplete character code, then bytes that are not text
        write("palette=\\u12");
        assertEquals(ThemeSettings.DEFAULT, file.load(ThemeSettings.DEFAULT));
        Files.write(path, new byte[] {(byte) 0xFF, (byte) 0xFE, 0, (byte) 0xC3});
        assertEquals(ThemeSettings.DEFAULT, file.load(ThemeSettings.DEFAULT));
    }

    @Test
    void savesAgainWhereASingleStepCannotReplaceAFile() throws IOException {
        // Java's ZIP file system refuses an atomic move onto a file that exists
        try (FileSystem zip = FileSystems.newFileSystem(folder.resolve("test.zip"), Map.of("create", "true"))) {
            Path inZip = zip.getPath("/Ludo Sloth/appearance.properties");
            ThemeSettingsFile fileInZip = new ThemeSettingsFile(inZip);
            fileInZip.save(ThemeSettings.DEFAULT);
            ThemeSettings changed = new ThemeSettings(BuiltInPalette.MERMAID, true);
            fileInZip.save(changed);
            assertEquals(changed, fileInZip.load(ThemeSettings.DEFAULT));
            try (Stream<Path> files = Files.list(inZip.getParent())) {
                assertEquals(1, files.count());
            }
        }
    }

    @Test
    void savingLeavesNoOtherFile() throws IOException {
        file.save(ThemeSettings.DEFAULT);
        file.save(ThemeSettings.DEFAULT.withDark(true));
        try (Stream<Path> files = Files.list(path.getParent())) {
            assertEquals(1, files.count());
        }
    }

    @Test
    void failedSaveIsReportedAndLeavesNoOtherFile() throws IOException {
        // A folder that is not empty cannot be replaced by a file
        Files.createDirectories(path.resolve("inside"));
        assertThrows(IOException.class, () -> file.save(ThemeSettings.DEFAULT));
        try (Stream<Path> files = Files.list(path.getParent())) {
            assertEquals(1, files.count());
        }
    }

    private void write(String text) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }
}
