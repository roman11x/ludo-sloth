package View;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import Model.theme.BuiltInPalette;
import Model.theme.ThemeSettings;
import View.theme.ThemeStylesheet;

/**
 * Checks that {@code ludo.css} names every colour once, in its {@code .root} block, so a theme can
 * replace the application colours there and reach every screen. Reads the file as text; no window is
 * opened.
 */
class StylesheetColoursTest {

    private static final Pattern ROOT_BLOCK = Pattern.compile("\\.root \\{(.*?)\\}", Pattern.DOTALL);
    private static final Pattern COLOUR_NAME = Pattern.compile("(?<![\\w.-])-(?:md|app|board|player)-[a-z-]+");
    // A rule: its selectors and its declarations
    private static final Pattern RULE = Pattern.compile("([^{}]+)\\{([^{}]*)\\}");
    // A property whose value is a colour, with that value
    private static final Pattern COLOUR_PROPERTY = Pattern.compile(
            "(-fx-(?:[a-z-]*-)?(?:color|fill|stroke|accent|background)|-ludo-[a-z]+):([^;]*);");
    // Inside such a value: a hex colour, a colour function, or a bare word such as red or lightgray.
    // Our own names start with "-", so they never match; other functions, such as derive(), are allowed.
    private static final Pattern LITERAL_COLOUR = Pattern.compile(
            "#[0-9a-fA-F]+|\\b(?:rgba?|hsba?)\\(|(?<![\\w-])(?!transparent\\b)[a-zA-Z]+\\b(?![\\w(-])");
    // One of our colours being given its value in a .root block
    private static final Pattern DECLARATION = Pattern.compile(
            "(?m)^\\s*(-(?:md|app|board|player)-[a-z-]+)\\s*:([^;]*);");
    // The colours that carry meaning in the game, which no theme may change
    private static final Pattern FIXED_NAME = Pattern.compile("-player-.*|-board-question-.*");
    // A rule for one player or one question level; the rest of the board follows the theme
    private static final Pattern FIXED_COLOUR_RULE = Pattern.compile(
            "([^{}]*\\.(?:(?:player|tint)-(?:red|green|yellow|blue)|board-question-(?:badge-)?(?:easy|medium|hard))\\b[^{}]*)\\{([^}]*)\\}");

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
        undefined.removeAll(declarations(definitions).keySet());
        assertTrue(undefined.isEmpty(), "Used but not defined in .root: " + undefined);
    }

    @Test
    void everyDefinedColourIsUsed() {
        Set<String> unused = new TreeSet<>(declarations(definitions).keySet());
        unused.removeAll(names(rules));
        assertTrue(unused.isEmpty(), "Defined in .root but never used: " + unused);
    }

    @Test
    void playerAndQuestionLevelRulesUseFixedColoursOnly() {
        List<MatchResult> fixedRules = FIXED_COLOUR_RULE.matcher(rules).results().toList();
        // A colour and a tint for each of the four players, a mark and a badge for each of the three levels
        assertTrue(fixedRules.size() >= 14, "ludo.css should have a rule for every player and question level");
        for (MatchResult rule : fixedRules) {
            for (String name : names(rule.group(2))) {
                assertTrue(FIXED_NAME.matcher(name).matches(),
                        rule.group(1).strip() + " uses " + name + ", which a theme can change");
            }
        }
    }

    /**
     * The colours the rules give a meaning (BRD-008): each selector with the one property and colour
     * it must have. Catches a rule that is missing, or that uses another player's or level's colour.
     */
    @ParameterizedTest
    @CsvSource({
            ".player-red, -fx-fill, -player-red",
            ".player-green, -fx-fill, -player-green",
            ".player-yellow, -fx-fill, -player-yellow",
            ".player-blue, -fx-fill, -player-blue",
            ".tint-red, -fx-fill, -player-red-tint",
            ".tint-green, -fx-fill, -player-green-tint",
            ".tint-yellow, -fx-fill, -player-yellow-tint",
            ".tint-blue, -fx-fill, -player-blue-tint",
            ".board-question-easy, -fx-fill, -board-question-easy",
            ".board-question-medium, -fx-fill, -board-question-medium",
            ".board-question-hard, -fx-fill, -board-question-hard",
            ".board-question-badge-easy, -fx-fill, -board-question-easy-tint",
            ".board-question-badge-medium, -fx-fill, -board-question-medium-tint",
            ".board-question-badge-hard, -fx-fill, -board-question-hard-tint",
            ".board-question-badge-easy, -fx-stroke, -board-question-easy",
            ".board-question-badge-medium, -fx-stroke, -board-question-medium",
            ".board-question-badge-hard, -fx-stroke, -board-question-hard",
            // Yellow alone hardly shows on a pale tile
            ".board-arrow.player-yellow, -fx-stroke, -player-on-yellow",
            ".board-question.board-question-medium, -fx-stroke, -player-on-yellow"})
    void selectorHasItsOwnColour(String selector, String property, String colour) {
        assertEquals(List.of(colour), valuesOf(selector, property), selector + " " + property);
    }

    /** The colours themselves, so that a name cannot quietly come to mean another colour. */
    @ParameterizedTest
    @CsvSource({
            "-player-red, #d32f2f",
            "-player-green, #2e7d32",
            "-player-yellow, #fbc02d",
            "-player-blue, #1565c0",
            "-board-question-easy, #2e7d32",
            "-board-question-medium, #fbc02d",
            "-board-question-hard, #d32f2f"})
    void meaningfulColourKeepsItsValue(String name, String value) {
        assertEquals(value, declarations(definitions).get(name));
    }

    @Test
    void playerAndQuestionLevelColoursAreNotDefinedFromThemeColours() {
        Map<String, String> fixedColours = declarations(definitions);
        fixedColours.keySet().removeIf(name -> !FIXED_NAME.matcher(name).matches());
        assertFalse(fixedColours.isEmpty(), ".root should define the player and question level colours");
        fixedColours.forEach((name, value) ->
                assertTrue(names(value).isEmpty(), name + " should be a colour of its own"));
    }

    @Test
    void themeReplacesEveryThemeColourAndNothingElse() {
        Map<String, String> themeColours = declarations(definitions);
        themeColours.keySet().removeIf(name -> FIXED_NAME.matcher(name).matches());
        // The same values too: ludo.css holds the default theme, and a theme is made while running
        assertEquals(themeColours, themeDeclarations(ThemeSettings.DEFAULT));
        for (BuiltInPalette palette : BuiltInPalette.values()) {
            assertEquals(themeColours.keySet(), themeDeclarations(new ThemeSettings(palette, true)).keySet());
        }
    }

    private static Map<String, String> themeDeclarations(ThemeSettings settings) {
        return declarations(ThemeStylesheet.css(settings.palette().colors(settings.dark()).asHex()));
    }

    private static String readWithoutComments(String resource) throws IOException {
        try (InputStream file = StylesheetColoursTest.class.getResourceAsStream(resource)) {
            String css = new String(file.readAllBytes(), StandardCharsets.UTF_8);
            return css.replaceAll("(?s)/\\*.*?\\*/", "");
        }
    }

    /** Every value the stylesheet gives {@code property} in rules for exactly {@code selector}. */
    private static List<String> valuesOf(String selector, String property) {
        List<String> values = new ArrayList<>();
        RULE.matcher(rules).results()
                .filter(rule -> Arrays.stream(rule.group(1).split(",")).map(String::strip).anyMatch(selector::equals))
                .flatMap(rule -> Arrays.stream(rule.group(2).split(";")))
                .map(declaration -> declaration.split(":", 2))
                .filter(parts -> parts.length == 2 && parts[0].strip().equals(property))
                .forEach(parts -> values.add(parts[1].strip()));
        return values;
    }

    /** The colours a .root block defines, each with its value. Fails if one is defined twice. */
    private static Map<String, String> declarations(String block) {
        Map<String, String> declarations = new TreeMap<>();
        DECLARATION.matcher(block).results().forEach(match ->
                assertNull(declarations.put(match.group(1), match.group(2).strip()),
                        match.group(1) + " is defined twice"));
        return declarations;
    }

    private static Set<String> names(String css) {
        Set<String> names = new TreeSet<>();
        COLOUR_NAME.matcher(css).results().forEach(match -> names.add(match.group()));
        return names;
    }
}
