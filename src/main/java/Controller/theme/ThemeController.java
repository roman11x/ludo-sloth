package Controller.theme;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;

import Model.theme.ThemeSettings;
import Model.theme.ThemeSettingsFile;
import Model.wallpaper.DesktopWallpaper;
import javafx.application.Platform;

/**
 * Keeps the look of the whole application in step with the player's settings: reads them at startup,
 * and applies and saves every change at once. There is one for as long as the application runs.
 * <p>
 * While the game matches the desktop, {@link #checkDesktop()} looks at the wallpaper on a background
 * thread, one look at a time. Everything else, the answer included, happens on the JavaFX thread, so
 * the fields need no locks.
 */
public class ThemeController {

    private final ThemeSettingsFile file;
    private final Supplier<OptionalInt> desktopColor;
    private final ExecutorService background;
    private final Executor javaFx;
    private final Consumer<Map<String, String>> showColors;
    private ThemeSettings settings;
    private Runnable onDesktopChecked = () -> { };
    private boolean desktopUnreadable;

    /** The look at the desktop that is going on, or null. */
    private Future<?> looking;
    /** Whether the desktop may have changed since {@link #looking} began. */
    private boolean lookAgain;
    /** Goes up when a look is given up, so that its answer can be recognised as out of date. */
    private int currentLook;

    /**
     * Reads the settings. Nothing is shown until {@link #apply()}. A new installation matches the
     * desktop, except where the system would greet the player with a question about it.
     *
     * @param settingsFile where the settings are kept, normally {@link AppearanceFile#path()}
     * @param showColors   gives the application's window new colours, by role name
     */
    public ThemeController(Path settingsFile, Consumer<Map<String, String>> showColors) {
        this(settingsFile, showColors, new DesktopWallpaper());
    }

    private ThemeController(Path settingsFile, Consumer<Map<String, String>> showColors, DesktopWallpaper desktop) {
        this(settingsFile, showColors,
                desktop.mayAskPermission() ? ThemeSettings.DEFAULT : ThemeSettings.DEFAULT.withDesktop(),
                desktop::color, Executors.newSingleThreadExecutor(work -> {
                    Thread thread = new Thread(work, "desktop wallpaper");
                    // Never keeps a closed game running
                    thread.setDaemon(true);
                    return thread;
                }), Platform::runLater);
    }

    /**
     * For tests, which bring their own desktop and threads.
     *
     * @param firstLook    the settings of a new installation
     * @param desktopColor looks at the desktop; used only on {@code background}
     * @param background   runs one task at a time
     * @param javaFx       runs what it is given on the thread that uses this controller
     */
    ThemeController(Path settingsFile, Consumer<Map<String, String>> showColors, ThemeSettings firstLook,
                    Supplier<OptionalInt> desktopColor, ExecutorService background, Executor javaFx) {
        this.file = new ThemeSettingsFile(settingsFile);
        this.showColors = Objects.requireNonNull(showColors, "showColors");
        this.desktopColor = Objects.requireNonNull(desktopColor, "desktopColor");
        this.background = Objects.requireNonNull(background, "background");
        this.javaFx = Objects.requireNonNull(javaFx, "javaFx");
        this.settings = file.load(firstLook);
    }

    /** The settings in use. */
    public ThemeSettings settings() {
        return settings;
    }

    /** Shows the application in the colours of the current settings. */
    public void apply() {
        showColors.accept(settings.colors().asHex());
    }

    /** Uses other settings until the application closes, without saving them. */
    public void preview(ThemeSettings newSettings) {
        boolean matched = settings.matchDesktop();
        settings = Objects.requireNonNull(newSettings, "newSettings");
        apply();
        if (matched != settings.matchDesktop()) {
            stopLooking();
            checkDesktop();
        }
    }

    /**
     * Uses other settings from now on.
     *
     * @return whether they were saved; if not, they still apply until the application closes
     */
    public boolean change(ThemeSettings newSettings) {
        preview(newSettings);
        return save();
    }

    /**
     * Looks whether the desktop has other colours now, if the game matches it, and returns at once.
     * Call it whenever the player may have changed the wallpaper, such as on returning to the game.
     */
    public void checkDesktop() {
        if (!settings.matchDesktop()) {
            return;
        }
        if (looking != null) {
            lookAgain = true;
            return;
        }
        int look = currentLook;
        looking = background.submit(() -> {
            OptionalInt color = findColor();
            javaFx.execute(() -> desktopChecked(look, color));
        });
    }

    private OptionalInt findColor() {
        try {
            return desktopColor.get();
        } catch (RuntimeException unexpected) {
            // The look of the game is never worth more than a message on the Appearance screen
            return OptionalInt.empty();
        }
    }

    private void desktopChecked(int look, OptionalInt color) {
        if (look != currentLook) {
            return;
        }
        looking = null;
        desktopUnreadable = color.isEmpty();
        // Without a new colour the last one stays, or the palette if there never was one
        if (color.isPresent() && !color.equals(settings.desktopColor())) {
            // The settings of now, not of when the look began: the dark theme may have been switched
            settings = settings.withDesktopColor(color.getAsInt());
            apply();
            // Only saves the next start a moment in other colours, so a failure needs no message
            save();
        }
        onDesktopChecked.run();
        if (lookAgain) {
            lookAgain = false;
            checkDesktop();
        }
    }

    private void stopLooking() {
        currentLook++;
        lookAgain = false;
        desktopUnreadable = false;
        if (looking != null) {
            looking.cancel(true);
            looking = null;
        }
    }

    /** Whether the game should match the desktop but could not get a colour from it the last time. */
    public boolean isDesktopUnreadable() {
        return desktopUnreadable;
    }

    /**
     * Sets what happens after each look at the desktop, instead of what was set before.
     * {@code null} means nothing happens.
     */
    public void setOnDesktopChecked(Runnable action) {
        onDesktopChecked = action == null ? () -> { } : action;
    }

    /** Stops looking at the desktop for good, with any program that does it. Call it when the application closes. */
    public void close() {
        stopLooking();
        background.shutdownNow();
    }

    private boolean save() {
        try {
            file.save(settings);
            return true;
        } catch (IOException notSaved) {
            return false;
        }
    }
}
