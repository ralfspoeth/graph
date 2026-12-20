package io.github.ralfspoeth.graph;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class WeightedGraphTest {

    record Road(String name, BigDecimal km, Duration time) {
        Road(String name, String km, int minutes) {
            this(name, new BigDecimal(km), Duration.ofMinutes(minutes));
        }
    }

    /** two routes from A to C: via B (short but slow) or direct (long but fast) */
    private static ImmutableGraph<String, Road> roads() {
        return Graph.<String, Road>undirected()
                .link("A", "B", new Road("ab", "10.5", 60))
                .link("B", "C", new Road("bc", "20.25", 60))
                .link("A", "C", new Road("ac", "50", 45))
                .add("D")
                .immutable();
    }

    @Test
    void shortestByDistance() {
        var p = roads().shortestPath("A", "C", Road::km, Monoid.bigDecimals()).orElseThrow();
        assertEquals(List.of("A", "B", "C"), p.nodes());
        assertEquals(new BigDecimal("30.75"), p.weight(Road::km, Monoid.bigDecimals()));
    }

    @Test
    void fastestByTime() {
        var p = roads().shortestPath("A", "C", Road::time, Monoid.durations()).orElseThrow();
        assertEquals(List.of("A", "C"), p.nodes());
        assertEquals(Duration.ofMinutes(45), p.weight(Road::time, Monoid.durations()));
    }

    @Test
    void undirectedEdgesWorkBackwards() {
        var p = roads().shortestPath("C", "A", Road::km, Monoid.bigDecimals()).orElseThrow();
        assertEquals(List.of("C", "B", "A"), p.nodes());
    }

    @Test
    void unreachableAndTrivial() {
        var g = roads();
        assertEquals(Optional.empty(), g.shortestPath("A", "D", Road::km, Monoid.bigDecimals()));
        assertEquals(0, g.shortestPath("A", "A", Road::km, Monoid.bigDecimals()).orElseThrow().length());
    }

    @Test
    void customWeights() {
        // bottleneck: a path weighs as much as its heaviest edge
        var g = Graph.<String, Integer>directed().link("a", "b", 1).link("b", "c", 1).link("a", "c", 5);
        var bottleneck = Monoid.of(0, Math::max);
        assertEquals(List.of("a", "b", "c"), g.shortestPath("a", "c", i -> i, bottleneck).orElseThrow().nodes());
        assertEquals(List.of("a", "b", "c"), g.shortestPath("a", "c", i -> i, Monoid.integers()).orElseThrow().nodes());
        assertEquals(List.of("a", "c"), g.shortestPath("a", "c").orElseThrow().nodes());
    }

    @Test
    void widestPath() {
        // a path is as wide as its narrowest edge; the wider, the better
        var g = Graph.<String, Integer>directed()
                .link("a", "b", 10).link("b", "c", 8)
                .link("a", "c", 3);
        var narrowest = Monoid.of(Integer.MAX_VALUE, Math::min);
        var widest = g.shortestPath("a", "c", i -> i, narrowest, Comparator.reverseOrder()).orElseThrow();
        assertEquals(List.of("a", "b", "c"), widest.nodes());
        assertEquals(8, widest.weight(i -> i, narrowest));
    }

    @Test
    void pathWeightsNeedNoOrder() {
        var p = roads().shortestPath("A", "C", Road::km, Monoid.bigDecimals()).orElseThrow();
        Monoid<List<String>> names = Monoid.of(List.of(),
                (a, b) -> java.util.stream.Stream.concat(a.stream(), b.stream()).toList());
        assertEquals(List.of("ab", "bc"), p.weight(r -> List.of(r.name()), names));
        assertEquals(List.of(), Path.<String, Road>of("A").weight(r -> List.of(r.name()), names));
    }

    @Test
    void edgesWhichMakeAPathBetterAreRejected() {
        // with min as the sum and the natural order, every edge makes a path better
        var g = Graph.<String, Integer>directed().link("a", "b", 1);
        var e = assertThrows(IllegalArgumentException.class,
                () -> g.shortestPath("a", "b", i -> i, Monoid.of(Integer.MAX_VALUE, Math::min)));
        assertTrue(e.getMessage().contains("makes a path better"), e.getMessage());
    }

    @Test
    void negativeWeightsAreRejected() {
        var g = Graph.<String, Double>directed().link("a", "b", -1.0);
        assertThrows(IllegalArgumentException.class, () -> g.shortestPath("a", "b", d -> d, Monoid.doubles()));
    }
}
