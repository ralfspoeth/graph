package io.github.ralfspoeth.graph;

import java.util.Comparator;

/**
 * How edge weights of type {@code W} add up and which is better: an associative
 * {@link #combine(Object, Object)} with a neutral {@link #identity()}, as for
 * {@link java.util.stream.Stream#reduce(Object, java.util.function.BinaryOperator)},
 * and a {@link Comparator} in which the lesser weight is the better one.
 * Weighted algorithms such as
 * {@link Graph#shortestPath(Object, Object, java.util.function.Function, Weight)}
 * take one; {@link Weights} makes them.
 * {@snippet :
 * g.shortestPath(a, b, Road::km, Weights.doubles());                   // the shortest path
 * g.shortestPath(a, b, Road::width,
 *         Weights.of(Integer.MAX_VALUE, Math::min).reversed());        // the widest path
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
     * The same {@code identity} and {@code combine}, in the reverse order: the greater weight is the better one,
     * e.g. for the widest path, where a path is as wide as its narrowest edge.
     *
     * @return the weights, reversed
     */
    @Override
    default Weight<W> reversed() {
        return Weights.of(identity(), this::combine, Comparator.super.reversed());
    }
}
