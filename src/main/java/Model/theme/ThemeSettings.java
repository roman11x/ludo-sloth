package Model.theme;

import java.util.Objects;

/**
 * How the player wants the game to look.
 *
 * @param palette the colours
 * @param dark    whether to use the palette's dark theme
 */
public record ThemeSettings(BuiltInPalette palette, boolean dark) {

    /** The look of a new installation. */
    public static final ThemeSettings DEFAULT = new ThemeSettings(BuiltInPalette.MONTCLAIR, false);

    /** @throws NullPointerException if {@code palette} is null */
    public ThemeSettings {
        Objects.requireNonNull(palette, "palette");
    }

    /** These settings with another palette. */
    public ThemeSettings withPalette(BuiltInPalette newPalette) {
        return new ThemeSettings(newPalette, dark);
    }

    /** These settings with the light or the dark theme. */
    public ThemeSettings withDark(boolean newDark) {
        return new ThemeSettings(palette, newDark);
    }
}
