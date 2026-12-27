package Controller;

import java.util.Locale;

/** Turns the Model's enum constants into the words the screens show. */
public final class DisplayNames {

    private DisplayNames() {
    }

    /**
     * @param value a single-word constant, such as a difficulty or a player color
     * @return its name with only the first letter capitalized, for example "Easy" for {@code EASY}
     */
    public static String of(Enum<?> value) {
        String name = value.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}
