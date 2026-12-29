package Model.theme;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

import Model.theme.materialcolor.Hct;
import Model.theme.materialcolor.TonalPalette;

/**
 * Every colour of one theme, made from a single starting colour. Only the starting colour's hue
 * matters: {@link ColorRole} decides how strong and how bright each colour is, so that text stays
 * readable in any theme.
 */
public final class ThemeColors {

    private static final int FULL_CIRCLE = 360;
    private static final int RGB = 0xFFFFFF;

    private final Map<ColorRole, Integer> colors = new EnumMap<>(ColorRole.class);

    private ThemeColors(double hue, boolean dark) {
        Map<ColorRole.Tint, TonalPalette> palettes = new EnumMap<>(ColorRole.Tint.class);
        for (ColorRole role : ColorRole.values()) {
            TonalPalette palette = palettes.computeIfAbsent(role.tint(dark), tint ->
                    TonalPalette.fromHueAndChroma((hue + tint.hueShift) % FULL_CIRCLE, tint.chroma));
            colors.put(role, palette.tone(role.tone(dark)) & RGB);
        }
    }

    /**
     * Makes a theme.
     *
     * @param startingColor red, green and blue as {@code 0xRRGGBB}
     * @param dark          whether to make the dark version
     */
    public static ThemeColors from(int startingColor, boolean dark) {
        // Google's code wants the colour to be marked as not transparent
        return new ThemeColors(Hct.fromInt(startingColor | ~RGB).getHue(), dark);
    }

    /** The colour of a role as {@code 0xRRGGBB}. */
    public int get(ColorRole role) {
        return colors.get(role);
    }

    /** All colours by {@linkplain ColorRole#roleName() role name}, written like {@code #635690}. */
    public Map<String, String> asHex() {
        Map<String, String> hex = new LinkedHashMap<>();
        colors.forEach((role, color) -> hex.put(role.roleName(), String.format("#%06x", color)));
        return Collections.unmodifiableMap(hex);
    }
}
