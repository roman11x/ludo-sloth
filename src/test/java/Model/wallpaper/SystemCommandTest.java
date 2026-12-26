package Model.wallpaper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

/** Uses Java itself as the program, because every computer that runs the tests has it. */
class SystemCommandTest {

    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    private static final Duration LONG = Duration.ofSeconds(30);
    private static final long WAIT_SECONDS = 10;

    private final SystemCommand commands = new SystemCommand();

    /** Runs as a program of its own: prints its argument, or waits for ever. */
    static final class Program {
        public static void main(String[] args) throws InterruptedException {
            if (args[0].equals("wait")) {
                Thread.sleep(Long.MAX_VALUE);
            }
            System.out.print(args[0]);
            System.exit(args[0].equals("fail") ? 3 : 0);
        }
    }

    @Test
    void answerIsWhatTheProgramPrints() {
        assertEquals(Optional.of("a path with 'quotes' & spaces"), run(LONG, "a path with 'quotes' & spaces"));
    }

    @Test
    void failingOrMissingProgramGivesNoAnswer() {
        assertEquals(Optional.empty(), run(LONG, "fail"));
        assertEquals(Optional.empty(), commands.run(LONG, "ludo-no-such-program"));
    }

    @Test
    void slowProgramIsStopped() throws InterruptedException {
        assertEquals(Optional.empty(), run(Duration.ofMillis(300), "wait"));
        assertNoProgramIsLeft();
    }

    @Test
    void interruptionStopsTheProgram() throws Exception {
        // A task hands on its result, and any failure, to this thread
        FutureTask<Boolean> work = new FutureTask<>(() -> {
            assertEquals(Optional.empty(), run(LONG, "wait"));
            return Thread.currentThread().isInterrupted();
        });
        Thread worker = new Thread(work);
        worker.start();
        try {
            assertTrue(soon(SystemCommandTest::programIsRunning), "the program should have started");
        } finally {
            worker.interrupt();
        }
        assertTrue(work.get(WAIT_SECONDS, TimeUnit.SECONDS), "the thread should stay marked as interrupted");
        assertNoProgramIsLeft();
    }

    private static void assertNoProgramIsLeft() throws InterruptedException {
        assertTrue(soon(() -> !programIsRunning()), "the program should have ended");
    }

    private static boolean programIsRunning() {
        return ProcessHandle.current().children().anyMatch(ProcessHandle::isAlive);
    }

    /** Waits until something is true, but not for ever. */
    private static boolean soon(BooleanSupplier isTrue) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!isTrue.getAsBoolean()) {
            if (System.nanoTime() > end) {
                return false;
            }
            Thread.sleep(10);
        }
        return true;
    }

    private Optional<String> run(Duration limit, String argument) {
        return commands.run(limit, JAVA, "-cp", System.getProperty("java.class.path"),
                Program.class.getName(), argument);
    }
}
