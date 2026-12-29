package Model.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ThemeSettingsTest {

    private static final int BLUE = 0x2060C0;
    private static final ThemeSettings MERMAID = new ThemeSettings(BuiltInPalette.MERMAID, false);

    @Test
    void desktopColourIsUsedOnceItIsKnown() {
        assertEquals(BuiltInPalette.MERMAID.colors(false).asHex(), MERMAID.withDesktop().colors().asHex());
        assertEquals(ThemeColors.from(BLUE, false).asHex(),
                MERMAID.withDesktop().withDesktopColor(BLUE).colors().asHex());
        assertEquals(ThemeColors.from(BLUE, true).asHex(),
                MERMAID.withDesktop().withDesktopColor(BLUE).withDark(true).colors().asHex());
    }

    @Test
    void withoutAnyChoiceTheFallbackIsMontclair() {
        assertEquals(BuiltInPalette.MONTCLAIR.colors(false).asHex(),
                ThemeSettings.DEFAULT.withDesktop().colors().asHex());
    }

    @Test
    void paletteReplacesTheDesktopButItsColourIsRemembered() {
        ThemeSettings palette = MERMAID.withDesktop().withDesktopColor(BLUE).withPalette(BuiltInPalette.FUTURE_CITY);
        assertEquals(BuiltInPalette.FUTURE_CITY.colors(false).asHex(), palette.colors().asHex());
        assertEquals(ThemeColors.from(BLUE, false).asHex(), palette.withDesktop().colors().asHex());
    }
}
