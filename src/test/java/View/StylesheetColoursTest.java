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
    // A hex colour, a colour function or one of the plain names used before the colours were named
    private static final Pattern LITERAL_COLOUR =
            Pattern.compile("#[0-9a-fA-F]{3,8}\\b|\\b(?:rgba?|hsba?)\\(|(?<![\\w-])(?:white|black)(?![\\w-])");
    // A rule for the board itself; the screen around the board follows the application colours
    private static final Pattern BOARD_RULE = Pattern.compile("(\\.board-[^{}]*)\\{([^}]*)\\}");

    private static String definitions;
    private static String rules;

    @BeforeAll
    static void readStylesheet() throws IOException {
        String css;
        try (InputStream file = StylesheetColoursTest.class.getResourceAsStream("/View/ludo.css")) {
            css = new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
        css = css.replaceAll("(?s)/\\*.*?\\*/", "");
        List<MatchResult> roots = ROOT_BLOCK.matcher(css).results().toList();
        assertEquals(1, roots.size(), "ludo.css should have exactly one .root block");
        definitions = roots.get(0).group(1);
        rules = css.replace(roots.get(0).group(), "");
    }

    @Test
    void rulesUseNamedColoursOnly() {
        assertEquals(List.of(), LITERAL_COLOUR.matcher(rules).results().map(MatchResult::group).toList());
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
    void boardRulesNeverUseApplicationColours() {
        List<MatchResult> boardRules = BOARD_RULE.matcher(rules).results().toList();
        assertFalse(boardRules.isEmpty(), "ludo.css should have rules for the board");
        for (MatchResult rule : boardRules) {
            for (String name : names(rule.group(2))) {
                assertTrue(name.startsWith("-board-") || name.startsWith("-player-"),
                        rule.group(1).strip() + " uses " + name + ", which a theme can change");
            }
        }
    }

    private static Set<String> names(String css) {
        Set<String> names = new TreeSet<>();
        COLOUR_NAME.matcher(css).results().forEach(match -> names.add(match.group()));
        return names;
    }
}
