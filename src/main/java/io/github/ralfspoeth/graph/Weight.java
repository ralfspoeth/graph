package io.github.ralfspoeth.graph;

import java.util.Comparator;

/**
 * How edge weights of type {@code W} add up and which is better: a {@link Monoid}
 * for the weight of a path, and a {@link Comparator} in which the lesser weight is
 * the better one. Weighted algorithms such as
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
 * @param <W> the type of the weights
 */
public interface Weight<W> extends Monoid<W>, Comparator<W> {

    /**
     * The same weights in the reverse order: the greater weight is the better one,
     * e.g. for the widest path, where a path is as wide as its narrowest edge.
     *
     * @return the weights, reversed
     */
    @Override
    default Weight<W> reversed() {
        return Weights.of(identity(), this::combine, Comparator.super.reversed());
    }
}
