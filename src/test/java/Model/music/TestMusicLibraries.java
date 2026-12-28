package Model.music;

import java.io.IOException;
import java.nio.file.*;

/** Test-only disk boundary shared with controller integration tests. */
public final class TestMusicLibraries {
    private TestMusicLibraries() { }
    @FunctionalInterface public interface Copy { void copy(Path source, Path target) throws IOException; }
    public static MusicLibrary withCopy(Path root, Copy copy) {
        return new MusicLibrary(root, copy::copy,
                (from, to) -> Files.move(from, to, StandardCopyOption.ATOMIC_MOVE));
    }
}
