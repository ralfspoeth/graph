package io.github.ralfspoeth.graph;

/**
 * A label wrapper under which all labels compare as equal;
 * used for graphs whose edges carry no meaningful label.
 *
 * @param label the wrapped value, may be {@code null}
 * @param <T>   the type of the wrapped value
 */
public record EquiLabel<T>(T label) implements Comparable<EquiLabel<T>> {

    /**
     * The label used for unlabeled edges.
     */
    public static final EquiLabel<Void> CONSTANT = new EquiLabel<>(null);

    @Override
    public int compareTo(EquiLabel<T> o) {
        return 0;
    }
}
