package Controller.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import View.sound.SoundEffect;

class SoundControllerTest {

    @TempDir
    private Path folder;
    private Path file;
    private final List<SoundEffect> played = new ArrayList<>();

    @BeforeEach
    void chooseFile() {
        file = folder.resolve("sounds.properties");
    }

    private List<SoundEffect> playSixAndCapture() {
        played.clear();
        SoundController sounds = new SoundController((effect, semitones, gain) -> played.add(effect), file);
        sounds.play(SoundEffect.SIX);
        sounds.play(SoundEffect.SENT_TO_CASTLE);
        return played;
    }

    @Test
    void everythingIsHeardAtFirst() {
        assertEquals(List.of(SoundEffect.SIX, SoundEffect.SENT_TO_CASTLE), playSixAndCapture());
    }

    @Test
    void mutedKindsAreNotHeard() throws IOException {
        Files.writeString(file, "muted=false\nmuted-groups=DICE,STEPS");
        assertEquals(List.of(SoundEffect.SENT_TO_CASTLE), playSixAndCapture());
    }

    @Test
    void nothingIsHeardWhileMuted() throws IOException {
        Files.writeString(file, "muted=true\nmuted-groups=");
        assertEquals(List.of(), playSixAndCapture());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "muted-groups=OLD_KIND,OLD_KIND", "muted=\\uXXXX"})
    void aFileThatMakesNoSenseMutesNothing(String text) throws IOException {
        Files.writeString(file, text);
        assertEquals(2, playSixAndCapture().size());
    }
}
