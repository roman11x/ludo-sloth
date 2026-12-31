package Model.fact;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CourseFactsTest {

    private static final int COUNT = 28;
    // More than this does not fit the speech bubble beside a small board
    private static final int LONGEST = 160;

    @Test
    void givesEveryFactOnceBeforeTheFirstComesBack() {
        CourseFacts facts = new CourseFacts();
        String first = facts.next();
        Set<String> seen = new HashSet<>(Set.of(first));
        for (int i = 1; i < COUNT; i++) {
            assertTrue(seen.add(facts.next()));
        }
        assertEquals(first, facts.next());
    }

    @Test
    void everyFactIsShortAndNamesItsLecture() {
        CourseFacts facts = new CourseFacts();
        for (int i = 0; i < COUNT; i++) {
            String fact = facts.next();
            assertTrue(fact.matches(".+[.?!] \\(Lecture [1-8], page \\d+\\)"), fact);
            assertTrue(fact.length() <= LONGEST, fact);
        }
    }
}
