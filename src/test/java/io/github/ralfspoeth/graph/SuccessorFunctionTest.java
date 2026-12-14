package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SuccessorFunctionTest {

    private static final Map<String, List<String>> DEPS = Map.of(
            "app", List.of("lib", "core"),
            "lib", List.of("core"));

    @Test
    void unlabeled() {
        var g = ImmutableGraph.of(List.of("app", "lib", "core"), DEPS::get); // null for "core": no successors
        assertTrue(g.isDirected());
        assertEquals(3, g.edgeCount());
        assertEquals(Set.of("app"), g.sources());
        assertEquals(Set.of("core"), g.sinks());
        assertEquals(List.of("app", "lib", "core"), g.topologicalOrder());
        assertTrue(g.containsEdge("app", "lib", null));
    }

    @Test
    void labeledByEnds() {
        var g = ImmutableGraph.of(List.of(1, 2, 3, 4, 6), n -> n <= 3 ? List.of(2 * n) : List.of(), (a, b) -> b - a);
        assertEquals(Set.of(new Edge<>(1, 2, 1), new Edge<>(2, 4, 2), new Edge<>(3, 6, 3)), g.edges());
        assertEquals(3, g.shortestPath(1, 4, d -> d, Weights.integers()).orElseThrow().weight(d -> d, Weights.integers()));
    }

    @Test
    void successorsMustBeAmongNodes() {
        var e = assertThrows(IllegalArgumentException.class,
                () -> ImmutableGraph.of(List.of("app", "lib"), DEPS::get));
        assertTrue(e.getMessage().contains("core"));
    }

    @Test
    void failedAddAllChangesNothing() {
        var g = MutableGraph.<String, Void>directed().add("x");
        assertThrows(IllegalArgumentException.class, () -> g.addAll(List.of("app", "lib"), DEPS::get));
        assertEquals(Set.of("x"), g.nodes());
    }

    @Test
    void addAllMayReferToExistingNodes() {
        var g = MutableGraph.<String, Void>directed().add("core").addAll(List.of("app", "lib"), DEPS::get);
        assertEquals(3, g.edgeCount());
    }

    @Test
    void undirected() {
        // symmetric declaration yields one edge per pair
        Map<String, List<String>> friends = Map.of("ann", List.of("bob"), "bob", List.of("ann", "cid"), "cid", List.of("bob"));
        var g = MutableGraph.<String, Void>undirected().addAll(friends.keySet(), friends::get).immutable();
        assertFalse(g.isDirected());
        assertEquals(2, g.edgeCount());
        assertFalse(g.hasCycles());
        assertEquals(List.of("ann", "bob", "cid"), g.shortestPath("ann", "cid").orElseThrow().nodes());
    }

    @Test
    void discover() {
        // the Collatz sequence of 6
        var g = ImmutableGraph.discover(List.of(6), n -> n == 1 ? List.of() : List.of(n % 2 == 0 ? n / 2 : 3 * n + 1));
        assertEquals(List.of(6, 3, 10, 5, 16, 8, 4, 2, 1), g.topologicalOrder());
        assertEquals(Set.of(6), g.sources());
    }

    @Test
    void discoverHandlesCyclesAndLabels() {
        // n -> n + 1 mod 5, labeled with the step
        var g = ImmutableGraph.discover(List.of(0, 3), n -> List.of((n + 1) % 5), (a, b) -> a + "->" + b);
        assertEquals(5, g.size());
        assertEquals(5, g.edgeCount());
        assertTrue(g.hasCycles());
        assertTrue(g.containsEdge(4, 0, "4->0"));
    }

    @Test
    void discoverCallsSuccessorsOncePerNode() {
        var calls = new java.util.ArrayList<String>();
        ImmutableGraph.discover(List.of("app", "lib"), n -> {
            calls.add(n);
            return DEPS.get(n);
        });
        assertEquals(List.of("app", "lib", "core"), calls);
    }
}
