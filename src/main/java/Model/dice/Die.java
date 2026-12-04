package Model.dice;

/**
 * Any die that can be rolled. Tests can pass a lambda such as {@code () -> 6} to get a fixed result.
 */
public interface Die {
    /** @return the face that came up */
    int roll();
}
