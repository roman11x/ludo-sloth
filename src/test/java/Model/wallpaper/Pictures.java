package Model.wallpaper;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import Model.theme.materialcolor.Hct;

/** Makes small wallpapers for the tests. */
final class Pictures {

    static final int BLUE = 0x2060C0;
    static final int ORANGE = 0xC06020;

    private Pictures() {
    }

    /** Saves a picture whose left part, {@code share} of its width, has another colour than the rest. */
    static Path save(Path file, String format, int width, int height, Color left, double share, Color right)
            throws IOException {
        BufferedImage image = new BufferedImage(width, height,
                format.equals("png") ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setBackground(right);
        graphics.clearRect(0, 0, width, height);
        graphics.setBackground(left);
        graphics.clearRect(0, 0, (int) (width * share), height);
        graphics.dispose();
        Files.createDirectories(file.getParent());
        ImageIO.write(image, format, file.toFile());
        return file;
    }

    /** Saves a picture of one colour. */
    static Path save(Path file, String format, int color) throws IOException {
        return save(file, format, 64, 48, new Color(color), 1, new Color(color));
    }

    /** Whether two colours have nearly the same hue; saving as JPEG changes a colour a little. */
    static boolean sameHue(int one, int other) {
        double distance = Math.abs(Hct.fromInt(one | 0xFF000000).getHue() - Hct.fromInt(other | 0xFF000000).getHue());
        return Math.min(distance, 360 - distance) < 5;
    }
}
