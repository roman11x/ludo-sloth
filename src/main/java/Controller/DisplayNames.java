package Controller;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/** Turns the Model's enum constants into the words the screens show. */
public final class DisplayNames {

    private DisplayNames() {
    }

    /**
     * @param value a constant, such as a difficulty, a player color or a palette
     * @return its name with only the first letter of each word capitalized, for example "Easy" for
     *         {@code EASY} and "Future City" for {@code FUTURE_CITY}
     */
    public static String of(Enum<?> value) {
        return Arrays.stream(value.name().split("_"))
                .map(word -> word.charAt(0) + word.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }
}
