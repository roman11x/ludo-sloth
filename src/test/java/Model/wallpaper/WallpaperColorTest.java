package Model.wallpaper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WallpaperColorTest {

    @TempDir
    private Path folder;

    @ParameterizedTest
    @ValueSource(strings = {"png", "jpg", "bmp", "gif", "tiff"})
    void everyKindJavaOpensGivesItsColour(String format) throws IOException {
        Path file = Pictures.save(folder.resolve("wallpaper"), format, Pictures.BLUE);
        assertTrue(Pictures.sameHue(Pictures.BLUE, WallpaperColor.of(file).orElseThrow()));
    }

    @Test
    void theColourThatCoversMostWins() throws IOException {
        Path file = Pictures.save(folder.resolve("a.png"), "png", 400, 300,
                new Color(Pictures.BLUE), 0.7, new Color(Pictures.ORANGE));
        assertTrue(Pictures.sameHue(Pictures.BLUE, WallpaperColor.of(file).orElseThrow()));
    }

    @ParameterizedTest
    @ValueSource(ints = {0x000000, 0xFFFFFF, 0x808080})
    void pictureWithoutColourGivesNoneInsteadOfGooglesBlue(int grey) throws IOException {
        assertEquals(OptionalInt.empty(), WallpaperColor.of(Pictures.save(folder.resolve("a.png"), "png", grey)));
    }

    @Test
    void invisiblePartsDoNotCount() throws IOException {
        Path mostlyInvisible = Pictures.save(folder.resolve("a.png"), "png", 200, 100,
                new Color(0xC0, 0x60, 0x20, 0x20), 0.9, new Color(Pictures.BLUE));
        assertTrue(Pictures.sameHue(Pictures.BLUE, WallpaperColor.of(mostlyInvisible).orElseThrow()));
        int[] invisible = new int[100];
        Arrays.fill(invisible, Pictures.ORANGE);
        assertEquals(OptionalInt.empty(), WallpaperColor.of(invisible));
        assertEquals(OptionalInt.empty(), WallpaperColor.of(new int[0]));
    }

    @Test
    void oneSinglePixelIsEnough() throws IOException {
        Path file = Pictures.save(folder.resolve("a.png"), "png", 1, 1, new Color(Pictures.BLUE), 1, Color.BLACK);
        assertTrue(Pictures.sameHue(Pictures.BLUE, WallpaperColor.of(file).orElseThrow()));
    }

    @Test
    void veryWidePictureIsReadWithoutItsFullSize() throws IOException {
        Path file = Pictures.save(folder.resolve("a.png"), "png", 12_000, 40,
                new Color(Pictures.BLUE), 0.8, new Color(Pictures.ORANGE));
        assertTrue(Pictures.sameHue(Pictures.BLUE, WallpaperColor.of(file).orElseThrow()));
    }

    @Test
    void unreadableFilesAreReported() throws IOException {
        assertThrows(IOException.class, () -> WallpaperColor.of(folder.resolve("missing.png")));
        Path text = Files.writeString(folder.resolve("text.jpg"), "not a picture");
        assertThrows(IOException.class, () -> WallpaperColor.of(text));
        // The start of a real picture, as when the file is still being written
        byte[] whole = Files.readAllBytes(Pictures.save(folder.resolve("a.png"), "png", Pictures.BLUE));
        Path cut = Files.write(folder.resolve("cut.png"), Arrays.copyOf(whole, 40));
        assertThrows(IOException.class, () -> WallpaperColor.of(cut));
    }
}
