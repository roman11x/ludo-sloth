package Model.wallpaper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DesktopWallpaperTest {

    private static final String LINUX = "Linux";
    private static final String MAC = "Mac OS X";

    @TempDir
    private Path home;
    private final Map<String, String> environment = new HashMap<>();
    private final Answers commands = new Answers();

    /** Answers the system's programs by the last word of the command, and remembers what was run. */
    private static final class Answers extends SystemCommand {
        private final Map<String, String> answers = new HashMap<>();
        private final List<String> run = new ArrayList<>();
        /** What sips writes; null for nothing. */
        private Path converted;
        private boolean conversionFails;

        @Override
        Optional<String> run(Duration limit, String... command) {
            run.add(command[0]);
            if (command[0].equals("sips")) {
                return convert(Path.of(command[command.length - 1]));
            }
            return Optional.ofNullable(answers.get(command[0].equals("osascript")
                    ? command[0] : command[command.length - 1]));
        }

        private Optional<String> convert(Path copy) {
            if (converted == null) {
                return Optional.empty();
            }
            try {
                Files.write(copy, Files.readAllBytes(converted));
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            return conversionFails ? Optional.empty() : Optional.of("");
        }
    }

    // ----- Windows

    @Test
    void windowsKeepsACopyOfThePicture() throws IOException {
        environment.put("APPDATA", home.resolve("Moved").toString());
        Pictures.save(home.resolve("Moved/Microsoft/Windows/Themes/TranscodedWallpaper"), "jpg", Pictures.BLUE);
        assertHue(Pictures.BLUE, desktop("Windows 11").color());
        environment.clear();
        Pictures.save(home.resolve("AppData/Roaming/Microsoft/Windows/Themes/TranscodedWallpaper"), "jpg",
                Pictures.ORANGE);
        assertHue(Pictures.ORANGE, desktop("Windows 11").color());
        assertEquals(List.of(), commands.run);
    }

    // ----- Dux

    @ParameterizedTest
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Linux file names")
    @ValueSource(strings = {"wall.png", "with spaces.png", "\u05E8\u05E7\u05E2 \u05D9\u05E4\u05D4.png", "it's \"quoted\".png"})
    void duxNamesThePictureInItsSettings(String name) throws IOException {
        runDux("dms");
        Path picture = Pictures.save(home.resolve(name), "png", Pictures.BLUE);
        saveDux(home.resolve(".local/state"), json(picture));
        assertHue(Pictures.BLUE, desktop(LINUX).color());
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Linux file names")
    void jsonEscapesInTheNameAreDecoded() throws IOException {
        runDux("danklinux");
        Pictures.save(home.resolve("caf\u00E9.png"), "png", Pictures.BLUE);
        saveDux(home.resolve(".local/state"),
                "{\"a\": 1, \"wallpaperPath\" : \"" + home.toString().replace("/", "\\/") + "\\/caf\\u00e9.png\"}");
        assertHue(Pictures.BLUE, desktop(LINUX).color());
    }

    @Test
    void stateFolderCanBeMoved() throws IOException {
        runDux("dms");
        saveDux(home.resolve(".local/state"), "{\"wallpaperPath\":\"#c06020\"}");
        saveDux(home.resolve("moved"), "{\"wallpaperPath\":\"#2060c0\"}");
        environment.put("XDG_STATE_HOME", home.resolve("moved").toString());
        assertHue(Pictures.BLUE, desktop(LINUX).color());
        // The specification says to ignore one that is not a full path
        environment.put("XDG_STATE_HOME", "moved");
        assertHue(Pictures.ORANGE, desktop(LINUX).color());
    }

    @Test
    void duxCanHaveAPlainColour() throws IOException {
        runDux("dms");
        saveDux(home.resolve(".local/state"), "{\"wallpaperPath\":\"#ff2060c0\"}");
        assertHue(Pictures.BLUE, desktop(LINUX).color());
        saveDux(home.resolve(".local/state"), "{\"wallpaperPath\":\"#808080\"}");
        assertEquals(OptionalInt.empty(), desktop(LINUX).color());
    }

    @Test
    void duxSettingsDoNotCountWhileItIsNotRunning() throws Exception {
        saveDux(home.resolve(".local/state"), "{\"wallpaperPath\":\"#2060c0\"}");
        environment.put("XDG_CURRENT_DESKTOP", "ubuntu:GNOME");
        commands.answers.put("picture-uri", "'" + Pictures.save(home.resolve("g.png"), "png", Pictures.ORANGE).toUri() + "'\n");
        assertHue(Pictures.ORANGE, desktop(LINUX).color());
        // The socket of a process that has ended, as after a crash
        Process ended = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-version").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        ended.waitFor();
        addSocket("dms-" + ended.pid() + ".sock");
        addSocket("dms-99999999999999999999999.sock");
        assertHue(Pictures.ORANGE, desktop(LINUX).color());
        runDux("dms");
        assertHue(Pictures.BLUE, desktop(LINUX).color());
    }

    // ----- GNOME

    @Test
    void gnomeHasALightAndADarkPicture() throws IOException {
        environment.put("XDG_CURRENT_DESKTOP", "GNOME");
        commands.answers.put("picture-uri", "'" + Pictures.save(home.resolve("day sky.png"), "png", Pictures.BLUE).toUri() + "'\n");
        commands.answers.put("picture-uri-dark", "'" + Pictures.save(home.resolve("\u05DC\u05D9\u05DC\u05D4.png"), "png", Pictures.ORANGE).toUri() + "'\n");
        commands.answers.put("color-scheme", "'default'\n");
        assertHue(Pictures.BLUE, desktop(LINUX).color());
        commands.answers.put("color-scheme", "'prefer-dark'\n");
        assertHue(Pictures.ORANGE, desktop(LINUX).color());
    }

    @ParameterizedTest
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Linux file names")
    @ValueSource(strings = {"plain.png", "not encoded.png", "it's.png"})
    void gnomeAddressesNeedNotBeEncoded(String name) throws IOException {
        environment.put("XDG_CURRENT_DESKTOP", "GNOME");
        Path picture = Pictures.save(home.resolve(name), "png", Pictures.BLUE);
        String quote = name.contains("'") ? "\"" : "'";
        commands.answers.put("picture-uri", quote + "file://" + picture + quote + "\n");
        assertHue(Pictures.BLUE, desktop(LINUX).color());
    }

    @ParameterizedTest
    @ValueSource(strings = {"''", "'", "", "'https://example.com/a.png'", "'file:///no/such/file.png'"})
    void unusableGnomeAnswersGiveNoColour(String answer) {
        environment.put("XDG_CURRENT_DESKTOP", "GNOME");
        commands.answers.put("picture-uri", answer);
        assertEquals(OptionalInt.empty(), desktop(LINUX).color());
    }

    // ----- Mac

    @Test
    void macPictureIsReadOrConvertedFirst() throws IOException {
        commands.answers.put("osascript", Pictures.save(home.resolve("a b.png"), "png", Pictures.BLUE) + "\n");
        assertHue(Pictures.BLUE, desktop(MAC).color());
        assertEquals(List.of("osascript"), commands.run);
        // To Java a HEIC file is not a picture
        Path heic = Files.writeString(home.resolve("Sonoma.heic"), "heic");
        commands.answers.put("osascript", heic + "\n");
        commands.converted = Pictures.save(home.resolve("converted"), "jpg", Pictures.ORANGE);
        assertHue(Pictures.ORANGE, desktop(MAC).color());
        assertEquals("heic", Files.readString(heic), "the player's own file");
    }

    @Test
    void convertedCopyIsAlwaysDeleted() throws IOException {
        commands.answers.put("osascript", Files.writeString(home.resolve("a.heic"), "heic") + "\n");
        long before = temporaryCopies();
        assertEquals(OptionalInt.empty(), desktop(MAC).color());
        commands.converted = Pictures.save(home.resolve("converted"), "jpg", Pictures.ORANGE);
        assertHue(Pictures.ORANGE, desktop(MAC).color());
        assertEquals(before, temporaryCopies());
    }

    @Test
    void resultOfAFailedConversionIsNotUsedAndTheNextLookTriesAgain() throws IOException {
        commands.answers.put("osascript", Files.writeString(home.resolve("a.heic"), "heic") + "\n");
        commands.converted = Pictures.save(home.resolve("half"), "jpg", Pictures.ORANGE);
        commands.conversionFails = true;
        long before = temporaryCopies();
        DesktopWallpaper desktop = desktop(MAC);
        assertEquals(OptionalInt.empty(), desktop.color());
        assertEquals(before, temporaryCopies());
        commands.converted = Pictures.save(home.resolve("whole"), "jpg", Pictures.BLUE);
        commands.conversionFails = false;
        assertHue(Pictures.BLUE, desktop.color());
        assertEquals(before, temporaryCopies());
    }

    @Test
    void macIsAskedOncePerLookAndRecoversWhenPermissionIsGiven() throws IOException {
        DesktopWallpaper desktop = desktop(MAC);
        // Refused: osascript fails
        assertEquals(OptionalInt.empty(), desktop.color());
        assertEquals(List.of("osascript"), commands.run);
        commands.answers.put("osascript", Pictures.save(home.resolve("a.png"), "png", Pictures.BLUE) + "\n");
        assertHue(Pictures.BLUE, desktop.color());
        assertEquals(List.of("osascript", "osascript"), commands.run);
    }

    @Test
    void onlyMacMayAskForPermission() {
        assertTrue(desktop(MAC).mayAskPermission());
        assertFalse(desktop(LINUX).mayAskPermission());
        assertFalse(desktop("Windows 11").mayAskPermission());
    }

    // ----- All systems

    @ParameterizedTest
    @ValueSource(strings = {LINUX, MAC, "Windows 11", "FreeBSD"})
    void nothingToFindGivesNoColour(String system) {
        assertEquals(OptionalInt.empty(), desktop(system).color());
    }

    @Test
    void pictureIsReadAgainOnlyWhenItsFileChanged() throws IOException {
        Path picture = home.resolve("AppData/Roaming/Microsoft/Windows/Themes/TranscodedWallpaper");
        Pictures.save(picture, "bmp", Pictures.BLUE);
        DesktopWallpaper desktop = desktop("Windows 11");
        assertHue(Pictures.BLUE, desktop.color());
        FileTime first = Files.getLastModifiedTime(picture);
        // Other contents behind the same name, size and time: only reading it again would notice
        Pictures.save(picture, "bmp", Pictures.ORANGE);
        Files.setLastModifiedTime(picture, first);
        assertHue(Pictures.BLUE, desktop.color());
        Files.setLastModifiedTime(picture, FileTime.fromMillis(first.toMillis() + 5_000));
        assertHue(Pictures.ORANGE, desktop.color());
    }

    @Test
    void unfinishedPictureIsTriedAgain() throws IOException {
        Path picture = home.resolve("AppData/Roaming/Microsoft/Windows/Themes/TranscodedWallpaper");
        Files.createDirectories(picture.getParent());
        Files.createFile(picture);
        DesktopWallpaper desktop = desktop("Windows 11");
        assertEquals(OptionalInt.empty(), desktop.color());
        Pictures.save(picture, "jpg", Pictures.BLUE);
        assertHue(Pictures.BLUE, desktop.color());
    }

    private DesktopWallpaper desktop(String system) {
        return new DesktopWallpaper(system, home, environment, commands);
    }

    private void runDux(String name) throws IOException {
        addSocket(name + "-" + ProcessHandle.current().pid() + ".sock");
    }

    private void addSocket(String name) throws IOException {
        Path runtime = Files.createDirectories(home.resolve("run"));
        environment.put("XDG_RUNTIME_DIR", runtime.toString());
        Files.createFile(runtime.resolve(name));
    }

    private static void saveDux(Path state, String settings) throws IOException {
        Files.createDirectories(state.resolve("dms"));
        Files.writeString(state.resolve("dms/session.json"), settings);
    }

    private static String json(Path picture) {
        return "{\n  \"isLightMode\": true,\n  \"wallpaperPath\": \""
                + picture.toString().replace("\\", "\\\\").replace("\"", "\\\"")
                + "\",\n  \"wallpaperPathLight\": \"/other.png\"\n}";
    }

    private static long temporaryCopies() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(file -> file.getFileName().toString().startsWith("ludo-wallpaper")).count();
        }
    }

    private static void assertHue(int expected, OptionalInt color) {
        assertTrue(color.isPresent(), "no colour found");
        assertTrue(Pictures.sameHue(expected, color.getAsInt()), String.format("#%06x", color.getAsInt()));
    }
}
