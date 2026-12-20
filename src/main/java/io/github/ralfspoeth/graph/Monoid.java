package io.github.ralfspoeth.graph;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.function.BinaryOperator;

import static java.util.Objects.requireNonNull;

/**
 * How values of type {@code W} combine: an associative {@link #combine(Object, Object)}
 * with a neutral {@link #identity()}, as for {@link java.util.stream.Stream#reduce(Object, BinaryOperator)}.
 * Weighted algorithms use it to add up the weights of a path, e.g.
 * {@link Path#weight(java.util.function.Function, Monoid)} and
 * {@link Graph#shortestPath(Object, Object, java.util.function.Function, Monoid)}.
 * {@snippet :
 * path.weight(Road::km, Monoid.doubles());                         // the length of the path
 * path.weight(Road::km, Monoid.of(0d, Math::max));                 // its longest road
 * g.shortestPath(a, b, Road::time, Monoid.durations());            // the quickest path
 * g.shortestPath(a, b, Road::width, Monoid.of(Integer.MAX_VALUE, Math::min),
 *         Comparator.reverseOrder());                              // the widest path
 * }
 *
 * <p>
 * Weights are not stored in a graph; they are read from the edge labels by a
 * function handed to the algorithm. An order on them, where needed, is given
 * separately, as a {@link java.util.Comparator} or by the weights being {@link Comparable}.
 * </p>
 *
 * <p>
 * Implementations must satisfy, for all {@code a}, {@code b} and {@code c}:
 * {@code combine(identity(), a)} and {@code combine(a, identity())} equal {@code a}, and
 * {@code combine(combine(a, b), c)} equals {@code combine(a, combine(b, c))}.
 * </p>
 *
 * @param <W> the type of the values
 */
public interface Monoid<W> {

    /**
     * @return the neutral element of {@link #combine(Object, Object)}, e.g. the weight of an empty path
     */
    W identity();

    /**
     * @param a a value
     * @param b another value
     * @return {@code a} and {@code b} combined, e.g. the weight of a path and that of the next edge
     */
    W combine(W a, W b);

    /**
     * Creates a monoid from its parts.
     *
     * @param identity the neutral element
     * @param combine  the associative operation
     * @param <W>      the type of the values
     * @return the monoid
     */
    static <W> Monoid<W> of(W identity, BinaryOperator<W> combine) {
        requireNonNull(identity);
        requireNonNull(combine);
        return new Monoid<>() {
            @Override
            public W identity() {
                return identity;
            }

            @Override
            public W combine(W a, W b) {
                return combine.apply(a, b);
            }
        };
    }

    /**
     * @return {@code int} addition; overflow is not detected
     */
    static Monoid<Integer> integers() {
        return of(0, Integer::sum);
    }

    /**
     * @return {@code long} addition; overflow is not detected
     */
    static Monoid<Long> longs() {
        return of(0L, Long::sum);
    }

    /**
     * @return {@code double} addition
     */
    static Monoid<Double> doubles() {
        return of(0d, Double::sum);
    }

    /**
     * @return {@link BigDecimal} addition
     */
    static Monoid<BigDecimal> bigDecimals() {
        return of(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * @return {@link Duration} addition
     */
    static Monoid<Duration> durations() {
        return of(Duration.ZERO, Duration::plus);
    }
}
