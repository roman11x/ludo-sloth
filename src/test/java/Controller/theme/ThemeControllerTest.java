package Controller.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import Model.theme.BuiltInPalette;
import Model.theme.ThemeSettings;

class ThemeControllerTest {

    private static final ThemeSettings DARK_MERMAID = new ThemeSettings(BuiltInPalette.MERMAID, true);
    private static final ThemeSettings DESKTOP = ThemeSettings.DEFAULT.withDesktop();
    private static final int BLUE = 0x2060C0;
    private static final int ORANGE = 0xC06020;

    @TempDir
    private Path folder;
    private final List<Map<String, String>> shown = new ArrayList<>();
    private final WaitingTasks background = new WaitingTasks();
    private final WaitingTasks javaFx = new WaitingTasks();
    private OptionalInt wallpaper = OptionalInt.of(BLUE);
    private int looks;

    // ----- Built-in palettes

    @Test
    void paletteNeedsNoDesktopAndWritesNothing() {
        ThemeController theme = start(ThemeSettings.DEFAULT);
        theme.apply();
        theme.checkDesktop();
        assertEquals(List.of(colors(ThemeSettings.DEFAULT)), shown);
        assertEquals(0, background.count());
        assertFalse(Files.exists(settingsFile()));
    }

    @Test
    void changeIsShownAtOnceAndKeptForTheNextStart() {
        assertTrue(start(ThemeSettings.DEFAULT).change(now -> DARK_MERMAID));
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
        assertEquals(DARK_MERMAID, start(DESKTOP).settings());
    }

    @Test
    void previewIsNotKept() {
        start(ThemeSettings.DEFAULT).preview(DARK_MERMAID);
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
        assertEquals(ThemeSettings.DEFAULT, start(ThemeSettings.DEFAULT).settings());
    }

    @Test
    void changeThatCannotBeSavedStillApplies() throws IOException {
        // The settings' folder cannot be created, because a file has its name
        Files.createFile(settingsFile().getParent());
        ThemeController theme = start(ThemeSettings.DEFAULT);
        assertFalse(theme.change(now -> DARK_MERMAID));
        assertEquals(DARK_MERMAID, theme.settings());
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
    }

    @Test
    void previewStaysOutOfTheFileWhenTheDesktopsColourIsSaved() {
        // As with --dev-dark, both before and during the look
        for (boolean previewFirst : new boolean[] {true, false}) {
            ThemeController theme = start(DESKTOP);
            wallpaper = OptionalInt.of(previewFirst ? BLUE : ORANGE);
            if (previewFirst) {
                theme.preview(theme.settings().withDark(true));
                theme.checkDesktop();
            } else {
                theme.checkDesktop();
                background.runNext();
                theme.preview(theme.settings().withDark(true));
            }
            while (background.count() > 0) {
                background.runNext();
            }
            javaFx.runNext();
            ThemeSettings onScreen = DESKTOP.withDesktopColor(wallpaper.getAsInt()).withDark(true);
            assertEquals(onScreen, theme.settings());
            assertEquals(onScreen.withDark(false), start(DESKTOP).settings());
        }
    }

    @Test
    void previewStaysOutOfTheFileWhenThePlayerChoosesSomethingElse() {
        ThemeController theme = start(ThemeSettings.DEFAULT);
        theme.preview(theme.settings().withDark(true));
        theme.change(now -> now.withPalette(BuiltInPalette.MERMAID));
        assertEquals(DARK_MERMAID, theme.settings());
        assertEquals(DARK_MERMAID.withDark(false), start(ThemeSettings.DEFAULT).settings());
    }

    // ----- The desktop's colours

    @Test
    void newInstallationTakesTheDesktopsColoursAndOpensInThemNextTime() {
        ThemeController theme = start(DESKTOP);
        theme.apply();
        theme.checkDesktop();
        finishLook();
        ThemeSettings found = DESKTOP.withDesktopColor(BLUE);
        assertEquals(List.of(colors(ThemeSettings.DEFAULT), colors(found)), shown);
        shown.clear();
        start(DESKTOP).apply();
        assertEquals(List.of(colors(found)), shown);
    }

    @Test
    void unchangedWallpaperChangesNothingOnScreen() {
        ThemeController theme = matchingBlue();
        theme.checkDesktop();
        finishLook();
        assertEquals(List.of(), shown);
    }

    @Test
    void withoutAColourTheLastOneStaysThenThePalette() {
        ThemeController theme = matchingBlue();
        wallpaper = OptionalInt.empty();
        theme.checkDesktop();
        finishLook();
        assertTrue(theme.isDesktopUnreadable());
        assertEquals(colors(DESKTOP.withDesktopColor(BLUE)), theme.settings().colors().asHex());

        wallpaper = OptionalInt.of(ORANGE);
        theme.checkDesktop();
        finishLook();
        assertFalse(theme.isDesktopUnreadable());
        assertEquals(colors(DESKTOP.withDesktopColor(ORANGE)), theme.settings().colors().asHex());
    }

    @Test
    void desktopThatNeverGaveAColourLeavesTheLastPalette() {
        ThemeController theme = start(ThemeSettings.DEFAULT);
        wallpaper = OptionalInt.empty();
        theme.change(now -> DARK_MERMAID);
        theme.change(now -> now.withDesktop());
        finishLook();
        assertTrue(theme.isDesktopUnreadable());
        assertEquals(colors(DARK_MERMAID), shown.getLast());
    }

    @Test
    void failureWhileLookingIsTheSameAsNoColour() {
        ThemeController theme = new ThemeController(settingsFile(), shown::add, DESKTOP,
                () -> { throw new IllegalStateException("broken"); }, background, javaFx);
        theme.checkDesktop();
        finishLook();
        assertTrue(theme.isDesktopUnreadable());
        theme.checkDesktop();
        assertEquals(1, background.count(), "it can look again");
    }

    // ----- Changes while it looks

    @Test
    void wallpaperChangedDuringALookIsLookedAtOnceMore() {
        ThemeController theme = start(DESKTOP);
        theme.checkDesktop();
        background.runNext();
        // The wallpaper changes, and the player comes back to the game several times
        wallpaper = OptionalInt.of(ORANGE);
        theme.checkDesktop();
        theme.checkDesktop();
        theme.checkDesktop();
        assertEquals(0, background.count(), "never two looks at a time");
        javaFx.runNext();
        assertEquals(1, background.count());
        finishLook();
        assertEquals(OptionalInt.of(ORANGE), theme.settings().desktopColor());
        assertEquals(0, background.count());
        assertEquals(2, looks);
    }

    @Test
    void paletteChosenDuringALookWins() {
        ThemeController theme = start(DESKTOP);
        theme.checkDesktop();
        background.runNext();
        theme.checkDesktop();
        theme.change(now -> DARK_MERMAID);
        javaFx.runNext();
        assertEquals(DARK_MERMAID, theme.settings());
        assertEquals(List.of(colors(DARK_MERMAID)), shown);
        assertEquals(0, background.count(), "no more looking");
    }

    @Test
    void answerFromBeforeThePaletteIsIgnoredAfterReturningToTheDesktop() {
        ThemeController theme = start(DESKTOP);
        theme.checkDesktop();
        background.runNext();
        theme.change(now -> now.withPalette(BuiltInPalette.MERMAID));
        wallpaper = OptionalInt.of(ORANGE);
        theme.change(now -> now.withDesktop());
        // The answer of the first look arrives only now
        javaFx.runNext();
        assertEquals(OptionalInt.empty(), theme.settings().desktopColor());
        finishLook();
        assertEquals(OptionalInt.of(ORANGE), theme.settings().desktopColor());
        assertEquals(0, background.count());
    }

    @Test
    void darkThemeSwitchedDuringALookIsKept() {
        ThemeController theme = start(DESKTOP);
        theme.checkDesktop();
        background.runNext();
        theme.change(now -> now.withDark(true));
        javaFx.runNext();
        ThemeSettings expected = DESKTOP.withDesktopColor(BLUE).withDark(true);
        assertEquals(expected, theme.settings());
        assertEquals(colors(expected), shown.getLast());
        assertEquals(1, looks);
    }

    @Test
    void listenerHearsEveryLookButOnlyWhileItIsSet() {
        ThemeController theme = start(DESKTOP);
        List<String> heard = new ArrayList<>();
        theme.setOnDesktopChecked(() -> heard.add("first"));
        theme.setOnDesktopChecked(() -> heard.add("second"));
        theme.checkDesktop();
        finishLook();
        theme.setOnDesktopChecked(null);
        theme.checkDesktop();
        finishLook();
        assertEquals(List.of("second"), heard);
    }

    // ----- Real threads

    @Test
    void lookIsStoppedWhenAPaletteIsChosenOrTheGameCloses() throws Exception {
        for (boolean close : new boolean[] {true, false}) {
            CountDownLatch began = new CountDownLatch(1);
            CountDownLatch interrupted = new CountDownLatch(1);
            AtomicReference<Thread> looker = new AtomicReference<>();
            try (ExecutorService thread = Executors.newSingleThreadExecutor()) {
                ThemeController theme = new ThemeController(settingsFile(), shown::add, DESKTOP, () -> {
                    looker.set(Thread.currentThread());
                    began.countDown();
                    try {
                        Thread.sleep(60_000);
                    } catch (InterruptedException stopped) {
                        interrupted.countDown();
                    }
                    return OptionalInt.empty();
                }, thread, javaFx);
                theme.checkDesktop();
                assertTrue(began.await(5, TimeUnit.SECONDS));
                assertNotSame(Thread.currentThread(), looker.get());
                if (close) {
                    theme.close();
                } else {
                    theme.preview(DARK_MERMAID);
                }
                assertTrue(interrupted.await(5, TimeUnit.SECONDS));
            }
        }
    }

    private ThemeController start(ThemeSettings firstLook) {
        return new ThemeController(settingsFile(), shown::add, firstLook, () -> {
            looks++;
            return wallpaper;
        }, background, javaFx);
    }

    /** A game that already has the blue wallpaper's colours. */
    private ThemeController matchingBlue() {
        ThemeController theme = start(DESKTOP);
        theme.checkDesktop();
        finishLook();
        shown.clear();
        return theme;
    }

    private void finishLook() {
        background.runNext();
        javaFx.runNext();
    }

    private Path settingsFile() {
        return folder.resolve("Ludo Sloth").resolve("appearance.properties");
    }

    private static Map<String, String> colors(ThemeSettings settings) {
        return settings.colors().asHex();
    }
}
