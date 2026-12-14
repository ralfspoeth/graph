package io.github.ralfspoeth.graph;

import static java.util.Objects.requireNonNull;

/**
 * A label wrapping a comparable value, ordered like the value.
 *
 * @param label the wrapped value
 * @param <T>   the type of the wrapped value
 */
public record ComparableLabel<T extends Comparable<? super T>>(T label) implements Comparable<ComparableLabel<T>> {

    /**
     * Canonical constructor.
     *
     * @param label the wrapped value, not {@code null}
     */
    public ComparableLabel {
        requireNonNull(label);
    }

    @Override
    public int compareTo(ComparableLabel<T> o) {
        return label.compareTo(o.label);
    }
}
