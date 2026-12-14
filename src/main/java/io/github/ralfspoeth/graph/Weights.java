package io.github.ralfspoeth.graph;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Comparator;
import java.util.function.BinaryOperator;

import static java.util.Objects.requireNonNull;

/**
 * Describes how edge weights of type {@code W} add up and compare, so that
 * weighted algorithms such as
 * {@link Graph#shortestPath(Object, Object, java.util.function.Function, Weights)}
 * work with any weight type.
 *
 * <p>
 * Weights are not stored in a graph; they are read from the edge labels by a
 * function handed to the algorithm, e.g. {@code g.shortestPath(a, b, Road::km, Weights.doubles())}.
 * </p>
 *
 * @param <W> the type of the weights
 */
public interface Weights<W> extends Comparator<W> {

    /**
     * @return the neutral element of {@link #add(Object, Object)}, i.e. the weight of an empty path
     */
    W zero();

    /**
     * @param a a weight
     * @param b another weight
     * @return the combined weight of {@code a} and {@code b}
     */
    W add(W a, W b);

    /**
     * Creates weights from their parts.
     *
     * @param zero  the neutral element
     * @param add   the addition
     * @param order the ordering
     * @param <W>   the type of the weights
     * @return the weights
     */
    static <W> Weights<W> of(W zero, BinaryOperator<W> add, Comparator<? super W> order) {
        requireNonNull(zero);
        requireNonNull(add);
        requireNonNull(order);
        return new Weights<>() {
            @Override
            public W zero() {
                return zero;
            }

            @Override
            public W add(W a, W b) {
                return add.apply(a, b);
            }

            @Override
            public int compare(W a, W b) {
                return order.compare(a, b);
            }
        };
    }

    /**
     * Creates weights ordered naturally.
     *
     * @param zero the neutral element
     * @param add  the addition
     * @param <W>  the type of the weights
     * @return the weights
     */
    static <W extends Comparable<? super W>> Weights<W> of(W zero, BinaryOperator<W> add) {
        return of(zero, add, Comparator.naturalOrder());
    }

    /**
     * @return {@code int} weights; overflow is not detected
     */
    static Weights<Integer> integers() {
        return of(0, Integer::sum);
    }

    /**
     * @return {@code long} weights; overflow is not detected
     */
    static Weights<Long> longs() {
        return of(0L, Long::sum);
    }

    /**
     * @return {@code double} weights
     */
    static Weights<Double> doubles() {
        return of(0d, Double::sum);
    }

    /**
     * @return {@link BigDecimal} weights
     */
    static Weights<BigDecimal> bigDecimals() {
        return of(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * @return {@link Duration} weights
     */
    static Weights<Duration> durations() {
        return of(Duration.ZERO, Duration::plus);
    }
}
