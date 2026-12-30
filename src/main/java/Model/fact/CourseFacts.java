package Model.fact;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** Facts from the course lectures, one per line of {@code sloth/facts.txt}, in a random order. */
public final class CourseFacts {

    private final List<String> facts;
    private int nextIndex;

    public CourseFacts() {
        try (InputStream file = CourseFacts.class.getResourceAsStream("/sloth/facts.txt")) {
            facts = new String(file.readAllBytes(), StandardCharsets.UTF_8).lines().collect(Collectors.toList());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Collections.shuffle(facts);
    }

    /** The next fact. None comes back before all the others were given. */
    public String next() {
        return facts.get(nextIndex++ % facts.size());
    }
}
