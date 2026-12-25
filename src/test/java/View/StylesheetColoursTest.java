package View;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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

    @Test
    void playerAndQuestionLevelColoursAreNotDefinedFromThemeColours() {
        Map<String, String> fixedColours = declarations(definitions);
        fixedColours.keySet().removeIf(name -> !FIXED_NAME.matcher(name).matches());
        assertFalse(fixedColours.isEmpty(), ".root should define the player and question level colours");
        fixedColours.forEach((name, value) ->
                assertTrue(names(value).isEmpty(), name + " should be a colour of its own"));
    }

    @Test
    void darkThemeReplacesEveryThemeColourAndNothingElse() throws IOException {
        String dark = readWithoutComments("/View/theme-dark.css");
        List<MatchResult> roots = ROOT_BLOCK.matcher(dark).results().toList();
        assertEquals(1, roots.size(), "theme-dark.css should have exactly one .root block");
        assertEquals("", dark.replace(roots.get(0).group(), "").strip(), "theme-dark.css should only set colours");
        Set<String> themeColours = new TreeSet<>(declarations(definitions).keySet());
        themeColours.removeIf(name -> FIXED_NAME.matcher(name).matches());
        assertEquals(themeColours, declarations(roots.get(0).group(1)).keySet());
    }

    private static String readWithoutComments(String resource) throws IOException {
        try (InputStream file = StylesheetColoursTest.class.getResourceAsStream(resource)) {
            String css = new String(file.readAllBytes(), StandardCharsets.UTF_8);
            return css.replaceAll("(?s)/\\*.*?\\*/", "");
        }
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
