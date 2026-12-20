package io.github.ralfspoeth.graph.algorithms;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.Weights;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SpanningForestTest {

    record Road(String name, BigDecimal km, int lanes) {}

    private static Road road(String name, String km, int lanes) {
        return new Road(name, new BigDecimal(km), lanes);
    }

    /** a square A-B-C-D with a diagonal A-C */
    private static Graph<String, Road> roads() {
        return Graph.<String, Road>undirected()
                .link("A", "B", road("ab", "1.5", 1))
                .link("B", "C", road("bc", "2.0", 4))
                .link("C", "D", road("cd", "1.0", 2))
                .link("D", "A", road("da", "3.0", 3))
                .link("A", "C", road("ac", "2.5", 4));
    }

    private static Set<String> names(Graph<String, Road> g) {
        var result = new HashSet<String>();
        for (var e : g.edges()) result.add(e.label().name());
        return result;
    }

    private static BigDecimal total(Graph<String, Road> g) {
        return g.edges().stream().map(e -> e.label().km()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void theJavadocExamples() {
        var shortest = SpanningForest.minimum(roads(), Comparator.comparing(Road::km));
        assertEquals(Set.of("cd", "ab", "bc"), names(shortest));
        assertEquals(new BigDecimal("4.5"), total(shortest));
        assertFalse(shortest.isDirected());
        assertEquals(roads().nodes(), shortest.nodes());

        var widest = SpanningForest.minimum(roads(), Comparator.comparingInt(Road::lanes).reversed());
        assertEquals(Set.of("bc", "ac", "da"), names(widest));

        assertEquals(names(shortest),
                names(SpanningForest.minimum(roads(), Comparator.comparing(Road::km, Weights.bigDecimals()))));
    }

    @Test
    void aForestHasATreePerComponent() {
        var g = Graph.<Integer, Integer>undirected()
                .link(1, 2, 5).link(2, 3, 1).link(3, 1, 2)
                .link(4, 5, 7)
                .add(6);
        var f = SpanningForest.minimum(g, Comparator.naturalOrder());
        assertEquals(g.size(), f.size());
        assertEquals(g.size() - 3, f.edgeCount(), "nodes minus components");
        assertFalse(f.hasCycles());
        assertEquals(3, f.subgraphs().size());
        assertEquals(Set.of(1, 2, 7), Set.copyOf(f.edges().stream().map(Edge::label).toList()));
    }

    @Test
    void tiesGoToTheEdgesAddedFirst() {
        var g = Graph.<String, Integer>undirected().link("a", "b", 1).link("b", "c", 1).link("c", "a", 1);
        var f = SpanningForest.minimum(g, Comparator.naturalOrder());
        assertEquals(List.of(new Edge<>("a", "b", 1), new Edge<>("b", "c", 1)), List.copyOf(f.edges()));
    }

    @Test
    void selfLoopsAndParallelEdges() {
        var g = Graph.<String, Integer>undirected().link("a", "a", 0).link("a", "b", 9).link("a", "b", 3);
        var f = SpanningForest.minimum(g, Comparator.naturalOrder());
        assertEquals(List.of(new Edge<>("a", "b", 3)), List.copyOf(f.edges()));
    }

    @Test
    void edgesWithoutLabels() {
        var g = Graph.<String, @Nullable Void>undirected().link("a", "b").link("b", "c").link("c", "a");
        var f = SpanningForest.minimum(g, (x, y) -> 0);
        assertEquals(2, f.edgeCount());
    }

    @Test
    void directedGraphsAreRejected() {
        var g = Graph.<String, Integer>directed().link("a", "b", 1);
        assertThrows(IllegalArgumentException.class, () -> SpanningForest.minimum(g, Comparator.naturalOrder()));
    }

    @Test
    void emptyAndSingle() {
        assertEquals(0, SpanningForest.minimum(Graph.<String, Integer>undirected(), Comparator.naturalOrder()).size());
        var one = SpanningForest.minimum(Graph.<String, Integer>undirected().add("a"), Comparator.naturalOrder());
        assertEquals(Set.of("a"), one.nodes());
        assertEquals(0, one.edgeCount());
    }

    @Test
    void minimalAgainstBruteForce() {
        // every spanning tree of a small random graph weighs at least as much as Kruskal's
        var random = new Random(7);
        for (int round = 0; round < 20; round++) {
            var g = Graph.<Integer, Integer>undirected();
            for (int i = 0; i < 6; i++) g.add(i);
            for (int i = 0; i < 10; i++) {
                int a = random.nextInt(6), b = random.nextInt(6);
                if (a != b) g.link(a, b, random.nextInt(20) * 100 + i); // distinct weights
            }
            var f = SpanningForest.minimum(g, Comparator.naturalOrder());
            int components = g.subgraphs().size();
            assertEquals(g.size() - components, f.edgeCount());
            int best = f.edges().stream().mapToInt(Edge::label).sum();
            var edges = List.copyOf(g.edges());
            int k = g.size() - components;
            assertEquals(best, bruteForce(edges, k, g.size(), components));
        }
    }

    /** the least weight of k edges which keep the same components */
    private static int bruteForce(List<Edge<Integer, Integer>> edges, int k, int size, int components) {
        int best = Integer.MAX_VALUE;
        for (int mask = 0; mask < 1 << edges.size(); mask++) {
            if (Integer.bitCount(mask) != k) continue;
            var h = Graph.<Integer, Integer>undirected();
            for (int i = 0; i < size; i++) h.add(i);
            int sum = 0;
            for (int i = 0; i < edges.size(); i++) {
                if ((mask & 1 << i) != 0) {
                    h.link(edges.get(i));
                    sum += edges.get(i).label();
                }
            }
            if (h.subgraphs().size() == components) best = Math.min(best, sum);
        }
        return best;
    }
}
