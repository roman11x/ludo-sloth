package Model.wallpaper;

import java.io.IOException;
import java.net.URI;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The picture on the player's desktop, and its colour. Knows where Windows, macOS, GNOME and the Dux
 * shell keep it. On any other desktop there is no colour.
 * <p>
 * Looking can take seconds, and on a Mac as long as the player needs to answer a question, so it
 * belongs on a background thread; always the same one, because the last answer is remembered.
 */
public class DesktopWallpaper {

    private static final Duration QUICK = Duration.ofSeconds(5);
    private static final Duration CONVERSION = Duration.ofSeconds(30);
    // macOS may ask the player whether the game may control Finder. Stopping before the answer would
    // only make it ask again.
    private static final Duration PLAYER_ANSWERS = Duration.ofMinutes(5);
    private static final int CONVERTED_SIZE = 512;

    private static final Pattern DUX_SOCKET = Pattern.compile("(?:dms|danklinux)-(\\d+)\\.sock");
    // The value in Dux's JSON, still with JSON's own backslashes
    private static final Pattern DUX_WALLPAPER = Pattern.compile("\"wallpaperPath\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern JSON_ESCAPE = Pattern.compile("\\\\(?:u([0-9a-fA-F]{4})|(.))");
    private static final Pattern PLAIN_COLOR = Pattern.compile("#(?:[0-9a-fA-F]{2})?([0-9a-fA-F]{6})");

    private final String system;
    private final Path home;
    private final Map<String, String> environment;
    private final SystemCommand commands;
    private Picture lastPicture;
    private OptionalInt lastColor = OptionalInt.empty();

    /** A file as it was when its colour was chosen. */
    private record Picture(Path path, long size, FileTime changed) { }

    /** Looks at the desktop of this computer. */
    public DesktopWallpaper() {
        this(System.getProperty("os.name"), Path.of(System.getProperty("user.home")), System.getenv(),
                new SystemCommand());
    }

    /**
     * Looks at a desktop with these properties; for tests.
     *
     * @param system      the operating system, as Java names it
     * @param home        the player's home folder
     * @param environment the environment variables
     * @param commands    runs the system's own programs
     */
    DesktopWallpaper(String system, Path home, Map<String, String> environment, SystemCommand commands) {
        this.system = system.toLowerCase(Locale.ROOT);
        this.home = Objects.requireNonNull(home, "home");
        this.environment = Map.copyOf(environment);
        this.commands = Objects.requireNonNull(commands, "commands");
    }

    /**
     * Whether the system may ask the player for permission the first time {@link #color()} is used, as
     * macOS does. The game should then not look before the player asks for it.
     */
    public boolean mayAskPermission() {
        return isMac();
    }

    /**
     * The colour of the desktop as it is now. A picture is read again only if its file changed.
     *
     * @return the colour as {@code 0xRRGGBB}; no value if there is no wallpaper this class can find and
     *         read, if it has no colour but black, white and grey, or if the thread was interrupted
     */
    public OptionalInt color() {
        try {
            String wallpaper = find().orElse("");
            Matcher plain = PLAIN_COLOR.matcher(wallpaper);
            if (plain.matches()) {
                return WallpaperColor.of(new int[] {0xFF000000 | Integer.parseInt(plain.group(1), 16)});
            }
            return wallpaper.isEmpty() ? OptionalInt.empty() : colorOf(Path.of(wallpaper));
        } catch (IOException | InvalidPathException unreadable) {
            return OptionalInt.empty();
        }
    }

    private OptionalInt colorOf(Path path) throws IOException {
        Picture picture = new Picture(path, Files.size(path), Files.getLastModifiedTime(path));
        if (!picture.equals(lastPicture)) {
            lastColor = read(path);
            lastPicture = picture;
        }
        return lastColor;
    }

    private OptionalInt read(Path path) throws IOException {
        try {
            return WallpaperColor.of(path);
        } catch (IOException notOpened) {
            if (!isMac()) {
                throw notOpened;
            }
            return convertAndRead(path);
        }
    }

    /** Macs come with HEIC wallpapers, which Java cannot open, and with a program that converts them. */
    private OptionalInt convertAndRead(Path path) throws IOException {
        Path copy = Files.createTempFile("ludo-wallpaper", ".jpg");
        try {
            Optional<String> done = commands.run(CONVERSION, "sips", "-s", "format", "jpeg",
                    "-Z", String.valueOf(CONVERTED_SIZE), path.toString(), "--out", copy.toString());
            // What a failed or stopped conversion leaves behind may well open, but is not the wallpaper
            if (done.isEmpty()) {
                throw new IOException("Could not be converted: " + path);
            }
            return WallpaperColor.of(copy);
        } finally {
            Files.deleteIfExists(copy);
        }
    }

    /** The wallpaper's file, or a plain colour such as {@code #7d6ac0}. */
    private Optional<String> find() throws IOException {
        if (system.startsWith("windows")) {
            // Windows' own copy of the picture in use, without a file extension
            Path settings = folder("APPDATA", home.resolve("AppData").resolve("Roaming"));
            return Optional.of(settings.resolve(Path.of("Microsoft", "Windows", "Themes", "TranscodedWallpaper"))
                    .toString());
        }
        if (isMac()) {
            return commands.run(PLAYER_ANSWERS, "osascript", "-e",
                            "tell application \"Finder\" to get POSIX path of (get desktop picture as alias)")
                    .map(DesktopWallpaper::withoutLineEnd);
        }
        if (isDuxRunning()) {
            return duxWallpaper();
        }
        if (environment.getOrDefault("XDG_CURRENT_DESKTOP", "").toUpperCase(Locale.ROOT).contains("GNOME")) {
            return gnomeWallpaper();
        }
        return Optional.empty();
    }

    private boolean isMac() {
        return system.startsWith("mac");
    }

    /**
     * Dux keeps a socket named after its process while it runs. Its settings file alone proves nothing:
     * it stays behind when the player moves to another desktop.
     */
    private boolean isDuxRunning() throws IOException {
        String runtime = environment.getOrDefault("XDG_RUNTIME_DIR", "");
        if (runtime.isEmpty() || !Files.isDirectory(Path.of(runtime))) {
            return false;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(Path.of(runtime), "*.sock")) {
            for (Path file : files) {
                Matcher socket = DUX_SOCKET.matcher(file.getFileName().toString());
                // A crash can leave the socket of a process that is gone
                if (socket.matches() && isRunning(socket.group(1))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isRunning(String processNumber) {
        try {
            return ProcessHandle.of(Long.parseLong(processNumber)).isPresent();
        } catch (NumberFormatException tooLong) {
            return false;
        }
    }

    private Optional<String> duxWallpaper() throws IOException {
        Path state = folder("XDG_STATE_HOME", home.resolve(".local").resolve("state"));
        Matcher value = DUX_WALLPAPER.matcher(Files.readString(state.resolve("dms").resolve("session.json")));
        return value.find() ? Optional.of(withoutJsonEscapes(value.group(1))) : Optional.empty();
    }

    private static String withoutJsonEscapes(String text) {
        return JSON_ESCAPE.matcher(text).replaceAll(escape -> Matcher.quoteReplacement(escape.group(1) != null
                ? String.valueOf((char) Integer.parseInt(escape.group(1), 16))
                // A path has no line breaks or tabs, so what is left stands for itself: \" \\ \/
                : escape.group(2)));
    }

    /** GNOME has one wallpaper for its light and one for its dark appearance. */
    private Optional<String> gnomeWallpaper() {
        boolean dark = gnomeSetting("org.gnome.desktop.interface", "color-scheme")
                .filter("prefer-dark"::equals).isPresent();
        return gnomeSetting("org.gnome.desktop.background", dark ? "picture-uri-dark" : "picture-uri")
                .flatMap(DesktopWallpaper::fileOf);
    }

    private Optional<String> gnomeSetting(String schema, String key) {
        return commands.run(QUICK, "gsettings", "get", schema, key).map(DesktopWallpaper::withoutLineEnd)
                // Printed in quotes: single ones, or double ones around a value that has a single one
                .filter(value -> value.length() >= 2).map(value -> value.substring(1, value.length() - 1));
    }

    private static Optional<String> fileOf(String address) {
        if (!address.startsWith("file:")) {
            return Optional.empty();
        }
        try {
            return Optional.of(Path.of(URI.create(address)).toString());
        } catch (IllegalArgumentException notEncoded) {
            // Some programs store the plain path behind "file://", spaces and all
            return Optional.of(address.substring("file:".length()).replaceFirst("^//", ""));
        }
    }

    /** A folder that an environment variable can move; only a full path counts. */
    private Path folder(String variable, Path otherwise) {
        String moved = environment.getOrDefault(variable, "");
        return !moved.isEmpty() && Path.of(moved).isAbsolute() ? Path.of(moved) : otherwise;
    }

    /** Programs end their answer with a line break. Spaces can belong to the path. */
    private static String withoutLineEnd(String answer) {
        return answer.replaceFirst("\\R$", "");
    }
}
