package View;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Checks that {@code ludo.css} names every colour once, in its {@code .root} block, so a theme can
 * replace the application colours there and reach every screen. Reads the file as text; no window is
 * opened.
 */
class StylesheetColoursTest {

    private static final Pattern ROOT_BLOCK = Pattern.compile("\\.root \\{(.*?)\\}", Pattern.DOTALL);
    private static final Pattern COLOUR_NAME = Pattern.compile("(?<![\\w.-])-(?:md|app|board|player)-[a-z-]+");
    // A property whose value is a colour, with that value
    private static final Pattern COLOUR_PROPERTY = Pattern.compile(
            "(-fx-(?:[a-z-]*-)?(?:color|fill|stroke|accent|background)|-ludo-[a-z]+):([^;]*);");
    // Inside such a value: a hex colour, a colour function, or a bare word such as red or lightgray.
    // Our own names start with "-", so they never match; other functions, such as derive(), are allowed.
    private static final Pattern LITERAL_COLOUR = Pattern.compile(
            "#[0-9a-fA-F]+|\\b(?:rgba?|hsba?)\\(|(?<![\\w-])(?!transparent\\b)[a-zA-Z]+\\b(?![\\w(-])");
    // A rule for the board or a player; the screen around the board follows the application colours
    private static final Pattern FIXED_COLOUR_RULE =
            Pattern.compile("([^{}]*\\.(?:board|tint|player)-[^{}]*)\\{([^}]*)\\}");
    // A board or player colour in the .root block, with its value
    private static final Pattern FIXED_COLOUR = Pattern.compile("(-(?:board|player)-[a-z-]+):([^;]*);");

    private static String definitions;
    private static String rules;

    @BeforeAll
    static void readStylesheet() throws IOException {
        String css = readWithoutComments("/View/ludo.css");
        List<MatchResult> roots = ROOT_BLOCK.matcher(css).results().toList();
        assertEquals(1, roots.size(), "ludo.css should have exactly one .root block");
        definitions = roots.get(0).group(1);
        rules = css.replace(roots.get(0).group(), "");
    }

    @Test
    void rulesUseNamedColoursOnly() {
        List<MatchResult> properties = COLOUR_PROPERTY.matcher(rules).results().toList();
        assertFalse(properties.isEmpty(), "ludo.css should set colours");
        for (MatchResult property : properties) {
            assertFalse(LITERAL_COLOUR.matcher(property.group(2)).find(),
                    property.group() + " should use a colour named in .root");
        }
    }

    @Test
    void everyColourNameUsedIsDefined() {
        Set<String> undefined = names(rules);
        undefined.removeAll(names(definitions));
        assertTrue(undefined.isEmpty(), "Used but not defined in .root: " + undefined);
    }

    @Test
    void everyDefinedColourIsUsed() {
        Set<String> unused = names(definitions);
        unused.removeAll(names(rules));
        assertTrue(unused.isEmpty(), "Defined in .root but never used: " + unused);
    }

    @Test
    void boardAndPlayerRulesUseFixedColoursOnly() {
        List<MatchResult> fixedRules = FIXED_COLOUR_RULE.matcher(rules).results().toList();
        assertFalse(fixedRules.isEmpty(), "ludo.css should have rules for the board and the players");
        for (MatchResult rule : fixedRules) {
            for (String name : names(rule.group(2))) {
                assertTrue(name.startsWith("-board-") || name.startsWith("-player-"),
                        rule.group(1).strip() + " uses " + name + ", which a theme can change");
            }
        }
    }

    @Test
    void boardAndPlayerColoursAreNotDefinedFromThemeColours() {
        List<MatchResult> fixedColours = FIXED_COLOUR.matcher(definitions).results().toList();
        assertFalse(fixedColours.isEmpty(), ".root should define the board and player colours");
        for (MatchResult colour : fixedColours) {
            assertTrue(names(colour.group(2)).isEmpty(), colour.group() + " should be a colour of its own");
        }
    }

    @Test
    void darkThemeReplacesEveryApplicationColourAndNothingElse() throws IOException {
        String dark = readWithoutComments("/View/theme-dark.css");
        List<MatchResult> roots = ROOT_BLOCK.matcher(dark).results().toList();
        assertEquals(1, roots.size(), "theme-dark.css should have exactly one .root block");
        assertEquals("", dark.replace(roots.get(0).group(), "").strip(), "theme-dark.css should only set colours");
        Set<String> application = names(definitions);
        application.removeIf(name -> name.startsWith("-board-") || name.startsWith("-player-"));
        assertEquals(application, names(roots.get(0).group(1)));
    }

    private static String readWithoutComments(String resource) throws IOException {
        try (InputStream file = StylesheetColoursTest.class.getResourceAsStream(resource)) {
            String css = new String(file.readAllBytes(), StandardCharsets.UTF_8);
            return css.replaceAll("(?s)/\\*.*?\\*/", "");
        }
    }

    private static Set<String> names(String css) {
        Set<String> names = new TreeSet<>();
        COLOUR_NAME.matcher(css).results().forEach(match -> names.add(match.group()));
        return names;
    }
}
