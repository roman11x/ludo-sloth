package Model.wallpaper;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Iterator;
import java.util.OptionalInt;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import javax.imageio.stream.ImageInputStream;

import Model.theme.materialcolor.QuantizerCelebi;
import Model.theme.materialcolor.Score;

/** Chooses the colour of a picture that suits a theme best, with Google's Material colour code. */
final class WallpaperColor {

    /** About how many pixels of the longer side are looked at: enough for the colours, and quick. */
    private static final int SAMPLE_SIZE = 128;
    private static final int MAX_COLORS = 128;
    private static final int OPAQUE = 0xFF000000;
    private static final int HALF_VISIBLE = 0x80;
    private static final int RGB = 0xFFFFFF;
    // Google's code always answers with a colour. This one is transparent, which none of ours is.
    private static final int NO_COLOR = 0;

    private WallpaperColor() {
    }

    /**
     * Chooses a picture's colour.
     *
     * @param image a file of a kind that Java can open: JPEG, PNG, BMP, GIF or TIFF, whatever its name
     * @return the colour as {@code 0xRRGGBB}; no value if the picture is only black, white and grey
     * @throws IOException if the file cannot be read, is damaged or is of another kind
     */
    static OptionalInt of(Path image) throws IOException {
        return of(sample(image));
    }

    /**
     * Chooses the best of these colours.
     *
     * @param pixels colours as {@code 0xAARRGGBB}; those that are mostly transparent do not count
     * @return the colour as {@code 0xRRGGBB}; no value if they are only black, white and grey
     */
    static OptionalInt of(int[] pixels) {
        int[] visible = Arrays.stream(pixels).filter(pixel -> pixel >>> 24 >= HALF_VISIBLE)
                .map(pixel -> pixel | OPAQUE).toArray();
        if (visible.length == 0) {
            return OptionalInt.empty();
        }
        int best = Score.score(QuantizerCelebi.quantize(visible, MAX_COLORS), 1, NO_COLOR).getFirst();
        return best == NO_COLOR ? OptionalInt.empty() : OptionalInt.of(best & RGB);
    }

    /** Reads every n-th pixel only, so that a large picture is never held in memory as a whole. */
    private static int[] sample(Path image) throws IOException {
        try (ImageInputStream input = new FileImageInputStream(image.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("Not a kind of picture that Java can open: " + image);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int step = Math.max(1, Math.max(reader.getWidth(0), reader.getHeight(0)) / SAMPLE_SIZE);
                ImageReadParam everyNth = reader.getDefaultReadParam();
                everyNth.setSourceSubsampling(step, step, 0, 0);
                BufferedImage sample = reader.read(0, everyNth);
                return sample.getRGB(0, 0, sample.getWidth(), sample.getHeight(), null, 0, sample.getWidth());
            } finally {
                reader.dispose();
            }
        } catch (RuntimeException damaged) {
            // Some readers answer a damaged file with one of these
            throw new IOException("Damaged picture: " + image, damaged);
        }
    }
}
