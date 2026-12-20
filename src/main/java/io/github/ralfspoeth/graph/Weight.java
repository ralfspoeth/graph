package io.github.ralfspoeth.graph;

import java.util.Comparator;
import java.util.function.BinaryOperator;

import static java.util.Objects.requireNonNull;

/**
 * How edge weights of type {@code W} add up and which is better: an associative
 * {@link #combine(Object, Object)} with a neutral {@link #identity()}, as for
 * {@link java.util.stream.Stream#reduce(Object, java.util.function.BinaryOperator)},
 * and a {@link Comparator} in which the lesser weight is the better one.
 * Weighted algorithms such as
 * {@link Graph#shortestPath(Object, Object, java.util.function.Function, Weight)}
 * take one; {@link #of} makes them, and {@link Weights} has ready-made ones.
 * {@snippet :
 * g.shortestPath(a, b, Road::km, Weights.doubles());                   // the shortest path
 * g.shortestPath(a, b, Road::width,
 *         Weight.of(Integer.MAX_VALUE, Math::min).reversed());        // the widest path
 * }
 *
 * <p>
 * Weights are not stored in a graph; they are read from the edge labels by a
 * function handed to the algorithm, so one graph can be searched by distance
 * today and by travel time tomorrow.
 * </p>
 *
 * <p>
 * Implementations must satisfy, for all {@code a}, {@code b} and {@code c}:
 * {@code combine(identity(), a)} and {@code combine(a, identity())} equal {@code a}, and
 * {@code combine(combine(a, b), c)} equals {@code combine(a, combine(b, c))}.
 * </p>
 *
 * @param <W> the type of the weights
 */
public interface Weight<W> extends Comparator<W> {

    /**
     * @return the neutral element of {@link #combine(Object, Object)}, the weight of an empty path
     */
    W identity();

    /**
     * @param a a weight, e.g. that of a path
     * @param b another weight, e.g. that of the next edge
     * @return {@code a} and {@code b} combined, e.g. the weight of the longer path
     */
    W combine(W a, W b);

    /**
     * Creates weights from their parts.
     * {@snippet :
     * Weight.of(new Cost(0), Cost::plus, Comparator.comparingInt(Cost::cents));
     * }
     *
     * @param identity the neutral element of {@code combine}, the weight of an empty path
     * @param combine  the associative operation adding a weight to another
     * @param order    which weight is better: the lesser
     * @param <W>      the type of the weights
     * @return the weights
     */
    static <W> Weight<W> of(W identity, BinaryOperator<W> combine, Comparator<? super W> order) {
        requireNonNull(identity);
        requireNonNull(combine);
        requireNonNull(order);
        return new Weight<>() {
            @Override
            public W identity() {
                return identity;
            }

            @Override
            public W combine(W a, W b) {
                return combine.apply(a, b);
            }

            @Override
            public int compare(W a, W b) {
                return order.compare(a, b);
            }
        };
    }

    /**
     * Creates weights ordered naturally: the lesser the better.
     * {@snippet :
     * Weight.of(0, Math::max);                             // a path weighs as much as its heaviest edge
     * Weight.of(Integer.MAX_VALUE, Math::min).reversed();  // as wide as its narrowest edge, the wider the better
     * }
     *
     * @param identity the neutral element of {@code combine}, the weight of an empty path
     * @param combine  the associative operation adding a weight to another
     * @param <W>      the type of the weights
     * @return the weights
     */
    static <W extends Comparable<? super W>> Weight<W> of(W identity, BinaryOperator<W> combine) {
        return of(identity, combine, Comparator.naturalOrder());
    }

    /**
     * The same {@code identity} and {@code combine}, in the reverse order: the greater weight is the better one,
     * e.g. for the widest path, where a path is as wide as its narrowest edge.
     *
     * @return the weights, reversed
     */
    @Override
    default Weight<W> reversed() {
        return of(identity(), this::combine, Comparator.super.reversed());
    }
}
