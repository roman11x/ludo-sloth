package View.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

import javax.sound.sampled.SourceDataLine;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class SoundMixerTest {

    /** What the mixer did with the sound device: "start", "sound", "silence" or "stop". */
    private final BlockingQueue<String> done = new LinkedBlockingQueue<>();

    private SourceDataLine device() {
        return (SourceDataLine) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SourceDataLine.class}, (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "start", "stop" -> done.add(method.getName());
                        case "write" -> {
                            done.add(isSilent((byte[]) arguments[0]) ? "silence" : "sound");
                            return arguments[2];
                        }
                        default -> { }
                    }
                    return null;
                });
    }

    private static boolean isSilent(byte[] bytes) {
        for (byte value : bytes) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    @Test
    void theDeviceIsUsedOnlyWhileASoundPlays() throws InterruptedException {
        SoundMixer mixer = new SoundMixer(this::device);
        // Making the sounds takes a moment, and until then none is played
        while (done.isEmpty()) {
            mixer.play(SoundEffect.STEP_GREEN);
            Thread.sleep(20);
        }
        expectOneSound();
        assertTrue(done.isEmpty(), "nothing may be written while the line rests");
        mixer.play(SoundEffect.STEP_GREEN);
        expectOneSound();
    }

    private void expectOneSound() throws InterruptedException {
        assertEquals("start", done.take());
        assertEquals("sound", done.take());
        String last = "";
        while (!last.equals("stop")) {
            last = done.take();
        }
    }

    @Test
    void loudMixesStayWithinRangeInBothChannels() {
        byte[] bytes = new byte[8];
        SoundMixer.toBytes(new float[]{8, -8}, bytes);
        assertEquals(Short.MAX_VALUE, sample(bytes, 0), 2);
        assertEquals(sample(bytes, 0), sample(bytes, 2));
        assertEquals(-Short.MAX_VALUE, sample(bytes, 4), 2);
    }

    private static short sample(byte[] bytes, int at) {
        return (short) ((bytes[at] & 0xff) | bytes[at + 1] << 8);
    }
}
