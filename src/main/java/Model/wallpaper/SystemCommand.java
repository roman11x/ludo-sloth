package Model.wallpaper;

import java.io.IOException;
import java.nio.charset.Charset;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/** Runs a program that comes with the operating system and waits for its answer, but not for ever. */
class SystemCommand {

    /**
     * Runs a program. It is stopped if it takes too long, or if the current thread is interrupted;
     * the thread then stays marked as interrupted.
     *
     * @param limit   how long it may take
     * @param command the program and its arguments, which no shell interprets
     * @return the text it printed, which may be empty; no value if it could not be started, failed or
     *         was stopped
     */
    Optional<String> run(Duration limit, String... command) {
        Process process;
        try {
            process = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException notInstalled) {
            return Optional.empty();
        }
        // The answers are short, so they fit in the pipe and can be read once the program has ended
        try {
            process.getOutputStream().close();
            if (!process.waitFor(limit.toMillis(), TimeUnit.MILLISECONDS) || process.exitValue() != 0) {
                return Optional.empty();
            }
            return Optional.of(new String(process.getInputStream().readAllBytes(), Charset.defaultCharset()));
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (IOException unreadable) {
            return Optional.empty();
        } finally {
            process.destroyForcibly();
        }
    }
}
