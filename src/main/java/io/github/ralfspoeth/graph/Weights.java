package io.github.ralfspoeth.graph;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * Ready-made {@link Weight}s for adding numbers and durations, the lesser the better;
 * {@link Weight#of(Object, java.util.function.BinaryOperator)} makes any other.
 * {@snippet :
 * Weights.bigDecimals();     // adding BigDecimals
 * Weights.durations();       // adding Durations
 * }
 */
public final class Weights {

    private Weights() {}

    /**
     * @return {@code int} weights, added; overflow is not detected
     */
    public static Weight<Integer> integers() {
        return Weight.of(0, Integer::sum);
    }

    /**
     * @return {@code long} weights, added; overflow is not detected
     */
    public static Weight<Long> longs() {
        return Weight.of(0L, Long::sum);
    }

    /**
     * @return {@code double} weights, added
     */
    public static Weight<Double> doubles() {
        return Weight.of(0d, Double::sum);
    }

    /**
     * @return {@link BigDecimal} weights, added
     */
    public static Weight<BigDecimal> bigDecimals() {
        return Weight.of(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * @return {@link Duration} weights, added
     */
    public static Weight<Duration> durations() {
        return Weight.of(Duration.ZERO, Duration::plus);
    }
}
