package Model.theme;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * How the player wants the game to look.
 *
 * @param matchDesktop whether the colours come from the desktop wallpaper
 * @param desktopColor the last colour the wallpaper gave, as {@code 0xRRGGBB}. It is kept while the
 *                     player uses a palette, for when they return to the desktop's colours
 * @param palette      the built-in colours: in use if {@code matchDesktop} is off, and also as long as
 *                     the wallpaper has never given a colour
 * @param dark         whether to use the dark theme
 */
public record ThemeSettings(boolean matchDesktop, OptionalInt desktopColor, BuiltInPalette palette, boolean dark) {

    /** The look without any choice by the player and without a wallpaper. */
    public static final ThemeSettings DEFAULT = new ThemeSettings(BuiltInPalette.MONTCLAIR, false);

    /** @throws NullPointerException if {@code desktopColor} or {@code palette} is null */
    public ThemeSettings {
        Objects.requireNonNull(desktopColor, "desktopColor");
        Objects.requireNonNull(palette, "palette");
    }

    /** Settings that use a built-in palette, from before the desktop gave any colour. */
    public ThemeSettings(BuiltInPalette palette, boolean dark) {
        this(false, OptionalInt.empty(), palette, dark);
    }

    /** These settings with the colours of the desktop. */
    public ThemeSettings withDesktop() {
        return new ThemeSettings(true, desktopColor, palette, dark);
    }

    /** These settings with a new colour from the desktop, whether it is in use or not. */
    public ThemeSettings withDesktopColor(int color) {
        return new ThemeSettings(matchDesktop, OptionalInt.of(color), palette, dark);
    }

    /** These settings with a built-in palette instead of what was in use. */
    public ThemeSettings withPalette(BuiltInPalette newPalette) {
        return new ThemeSettings(false, desktopColor, newPalette, dark);
    }

    /** These settings with the light or the dark theme. */
    public ThemeSettings withDark(boolean newDark) {
        return new ThemeSettings(matchDesktop, desktopColor, palette, newDark);
    }

    /** The colours to show: the desktop's if they are wanted and known, otherwise the palette's. */
    public ThemeColors colors() {
        return matchDesktop && desktopColor.isPresent()
                ? ThemeColors.from(desktopColor.getAsInt(), dark) : palette.colors(dark);
    }
}
