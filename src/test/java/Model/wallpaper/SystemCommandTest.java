package Model.wallpaper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** Uses Java itself as the program, because every computer that runs the tests has it. */
class SystemCommandTest {

    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();
    private static final Duration LONG = Duration.ofSeconds(30);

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
    void interruptionStopsTheProgram() throws InterruptedException {
        Thread worker = new Thread(() -> {
            run(LONG, "wait");
            assertTrue(Thread.currentThread().isInterrupted());
        });
        worker.start();
        while (ProcessHandle.current().children().findAny().isEmpty()) {
            Thread.sleep(10);
        }
        worker.interrupt();
        worker.join(5_000);
        assertFalse(worker.isAlive());
        assertNoProgramIsLeft();
    }

    private static void assertNoProgramIsLeft() throws InterruptedException {
        for (int i = 0; i < 200 && ProcessHandle.current().children().anyMatch(ProcessHandle::isAlive); i++) {
            Thread.sleep(10);
        }
        assertFalse(ProcessHandle.current().children().anyMatch(ProcessHandle::isAlive));
    }

    private Optional<String> run(Duration limit, String argument) {
        return commands.run(limit, JAVA, "-cp", System.getProperty("java.class.path"),
                Program.class.getName(), argument);
    }
}
