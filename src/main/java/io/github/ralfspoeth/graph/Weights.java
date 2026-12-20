package io.github.ralfspoeth.graph;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Comparator;
import java.util.function.BinaryOperator;

import static java.util.Objects.requireNonNull;

/**
 * Makes {@link Weight}s: ready-made ones for adding numbers and durations, and any
 * other from its parts.
 * {@snippet :
 * Weights.bigDecimals();                                // adding BigDecimals, the lesser the better
 * Weights.of(0, Math::max);                             // a path weighs as much as its heaviest edge
 * Weights.of(Integer.MAX_VALUE, Math::min).reversed();  // as wide as its narrowest edge, the wider the better
 * }
 */
public final class Weights {

    private Weights() {}

    /**
     * Creates weights from their parts.
     *
     * @param identity the neutral element of {@code combine}, the weight of an empty path
     * @param combine  the associative operation adding a weight to another
     * @param order    which weight is better: the lesser
     * @param <W>      the type of the weights
     * @return the weights
     */
    public static <W> Weight<W> of(W identity, BinaryOperator<W> combine, Comparator<? super W> order) {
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
     *
     * @param identity the neutral element of {@code combine}, the weight of an empty path
     * @param combine  the associative operation adding a weight to another
     * @param <W>      the type of the weights
     * @return the weights
     */
    public static <W extends Comparable<? super W>> Weight<W> of(W identity, BinaryOperator<W> combine) {
        return of(identity, combine, Comparator.naturalOrder());
    }

    /**
     * @return {@code int} weights, added; overflow is not detected
     */
    public static Weight<Integer> integers() {
        return of(0, Integer::sum);
    }

    /**
     * @return {@code long} weights, added; overflow is not detected
     */
    public static Weight<Long> longs() {
        return of(0L, Long::sum);
    }

    /**
     * @return {@code double} weights, added
     */
    public static Weight<Double> doubles() {
        return of(0d, Double::sum);
    }

    /**
     * @return {@link BigDecimal} weights, added
     */
    public static Weight<BigDecimal> bigDecimals() {
        return of(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * @return {@link Duration} weights, added
     */
    public static Weight<Duration> durations() {
        return of(Duration.ZERO, Duration::plus);
    }
}
