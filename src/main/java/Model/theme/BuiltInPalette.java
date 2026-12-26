package Model.theme;

/** The palettes that come with the game, each a starting colour for a light and a dark theme. */
public enum BuiltInPalette {
    /** Purple; the palette of a new installation. */
    MONTCLAIR(0x7D6AC0),
    /** Warm orange. */
    MERMAID(0xA38D7A),
    /** Green. */
    FUTURE_CITY(0x7EC458);

    private final int startingColor;

    BuiltInPalette(int startingColor) {
        this.startingColor = startingColor;
    }

    /** The colours of this palette's light or dark theme. */
    public ThemeColors colors(boolean dark) {
        return ThemeColors.from(startingColor, dark);
    }
}
