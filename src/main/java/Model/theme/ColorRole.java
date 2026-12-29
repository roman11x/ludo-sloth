package Model.theme;

import static Model.theme.ColorRole.Tint.BACKGROUND;
import static Model.theme.ColorRole.Tint.NEUTRAL;
import static Model.theme.ColorRole.Tint.NEUTRAL_VARIANT;
import static Model.theme.ColorRole.Tint.PRIMARY_TINT;
import static Model.theme.ColorRole.Tint.SECONDARY_BUTTON;
import static Model.theme.ColorRole.Tint.SECONDARY_TINT;
import static Model.theme.ColorRole.Tint.TERTIARY_TINT;

import java.util.Locale;

/**
 * What a colour of a theme is for. These are Material Design 3's colour roles, plus two for the
 * board; "on" means "drawn on top of".
 * <p>
 * Each role is one tint of the theme's starting colour at one brightness (its tone, 0 is black and
 * 100 is white) in the light theme and another in the dark one. The distance between two tones
 * decides how readable one is on the other, whatever the starting colour. Hues, tints and most tones
 * are Material's Tonal Spot scheme. The backgrounds are more strongly tinted than Material's, so
 * the theme shows on every screen; the containers in the light theme are darker to match.
 */
public enum ColorRole {
    PRIMARY(PRIMARY_TINT, 40, 80),
    ON_PRIMARY(PRIMARY_TINT, 100, 20),
    PRIMARY_CONTAINER(PRIMARY_TINT, 85, 30),
    ON_PRIMARY_CONTAINER(PRIMARY_TINT, 20, 90),
    SECONDARY(SECONDARY_TINT, 40, 80),
    SECONDARY_CONTAINER(SECONDARY_BUTTON, 84, SECONDARY_TINT, 30),
    ON_SECONDARY_CONTAINER(SECONDARY_TINT, 20, 90),
    TERTIARY_CONTAINER(TERTIARY_TINT, 90, 30),
    ON_TERTIARY_CONTAINER(TERTIARY_TINT, 30, 90),
    SURFACE(BACKGROUND, 96, 8),
    ON_SURFACE(NEUTRAL, 10, 90),
    ON_SURFACE_VARIANT(NEUTRAL_VARIANT, 30, 80),
    SURFACE_CONTAINER(BACKGROUND, 92, 14),
    SURFACE_CONTAINER_HIGH(BACKGROUND, 90, 19),
    OUTLINE(NEUTRAL_VARIANT, 50, 60),
    OUTLINE_VARIANT(NEUTRAL_VARIANT, 80, 30),
    BOARD_BASE(BACKGROUND, 80, 14),
    BOARD_TILE(BACKGROUND, 98, 26);

    /** How strongly a role takes the hue of the starting colour, or of its companion hue. */
    enum Tint {
        PRIMARY_TINT(0, 36),
        SECONDARY_TINT(0, 16),
        SECONDARY_BUTTON(0, 20),
        TERTIARY_TINT(60, 24),
        BACKGROUND(0, 16),
        NEUTRAL(0, 6),
        NEUTRAL_VARIANT(0, 8);

        final double hueShift;
        final double chroma;

        /**
         * @param hueShift degrees around the colour wheel from the starting colour
         * @param chroma   how colourful, from 0 for grey
         */
        Tint(double hueShift, double chroma) {
            this.hueShift = hueShift;
            this.chroma = chroma;
        }
    }

    private final Tint lightTint;
    private final int lightTone;
    private final Tint darkTint;
    private final int darkTone;

    ColorRole(Tint tint, int lightTone, int darkTone) {
        this(tint, lightTone, tint, darkTone);
    }

    ColorRole(Tint lightTint, int lightTone, Tint darkTint, int darkTone) {
        this.lightTint = lightTint;
        this.lightTone = lightTone;
        this.darkTint = darkTint;
        this.darkTone = darkTone;
    }

    Tint tint(boolean dark) {
        return dark ? darkTint : lightTint;
    }

    int tone(boolean dark) {
        return dark ? darkTone : lightTone;
    }

    /** The role's name as Material writes it, such as {@code on-primary}. */
    public String roleName() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
