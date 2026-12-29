package Model.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ThemeColorsTest {

    /** What is written on what; each has to be readable in every theme. */
    private static final Map<ColorRole, Set<ColorRole>> TEXT_ON = Map.of(
            ColorRole.ON_PRIMARY, Set.of(ColorRole.PRIMARY),
            ColorRole.ON_PRIMARY_CONTAINER, Set.of(ColorRole.PRIMARY_CONTAINER),
            ColorRole.ON_SECONDARY_CONTAINER, Set.of(ColorRole.SECONDARY_CONTAINER),
            ColorRole.ON_TERTIARY_CONTAINER, Set.of(ColorRole.TERTIARY_CONTAINER),
            ColorRole.ON_SURFACE, Set.of(ColorRole.SURFACE, ColorRole.SURFACE_CONTAINER,
                    ColorRole.SURFACE_CONTAINER_HIGH, ColorRole.BOARD_TILE),
            ColorRole.ON_SURFACE_VARIANT, Set.of(ColorRole.SURFACE, ColorRole.SURFACE_CONTAINER,
                    ColorRole.SURFACE_CONTAINER_HIGH, ColorRole.BOARD_TILE));

    /** The light values are compared with ludo.css, which holds them, in StylesheetColoursTest. */
    @ParameterizedTest
    @CsvSource({
            "PRIMARY, #cdbdff",
            "ON_PRIMARY, #34275e",
            "SECONDARY_CONTAINER, #494458",
            "TERTIARY_CONTAINER, #633b4a",
            "SURFACE, #191527",
            "ON_SURFACE, #e6e1e9",
            "OUTLINE, #938f99",
            "BOARD_TILE, #403b4f"})
    void darkMontclairKeepsItsApprovedColours(ColorRole role, String color) {
        assertEquals(color, BuiltInPalette.MONTCLAIR.colors(true).asHex().get(role.roleName()));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void textIsReadableInEveryBuiltInTheme(boolean dark) {
        for (BuiltInPalette palette : BuiltInPalette.values()) {
            assertReadable(palette.colors(dark), palette + (dark ? " dark" : " light"));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void textIsReadableWhateverTheStartingColour(boolean dark) {
        // Extremes and greys too: a wallpaper can be anything
        for (int color : new int[] {0x000000, 0xFFFFFF, 0x808080, 0xFF0000, 0xFFFF00, 0x00FF00, 0x00FFFF,
                0x0000FF, 0xFF00FF}) {
            assertReadable(ThemeColors.from(color, dark), String.format("#%06x", color));
        }
    }

    @Test
    void everyPaletteLooksDifferent() {
        Set<Integer> surfaces = new HashSet<>();
        for (BuiltInPalette palette : BuiltInPalette.values()) {
            surfaces.add(palette.colors(false).get(ColorRole.SURFACE));
            surfaces.add(palette.colors(true).get(ColorRole.SURFACE));
        }
        assertEquals(2 * BuiltInPalette.values().length, surfaces.size());
    }

    private static void assertReadable(ThemeColors colors, String theme) {
        TEXT_ON.forEach((text, backgrounds) -> backgrounds.forEach(background -> {
            double contrast = contrast(colors.get(text), colors.get(background));
            assertTrue(contrast >= 4.5, theme + ": " + text + " on " + background + " is " + contrast);
        }));
    }

    /** The contrast ratio of the web accessibility guidelines (WCAG 2), which ask for 4.5 for text. */
    private static double contrast(int one, int other) {
        double a = luminance(one);
        double b = luminance(other);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16 & 0xFF) + 0.7152 * linear(rgb >> 8 & 0xFF) + 0.0722 * linear(rgb & 0xFF);
    }

    private static double linear(int part) {
        double value = part / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}
