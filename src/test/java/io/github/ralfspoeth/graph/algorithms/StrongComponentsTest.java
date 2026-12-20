package io.github.ralfspoeth.graph.algorithms;

import io.github.ralfspoeth.graph.Graph;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class StrongComponentsTest {

    private static Graph<String, @Nullable Void> deps() {
        return Graph.<String, @Nullable Void>directed()
                .link("app", "web").link("web", "core").link("core", "web")
                .link("core", "util");
    }

    @Test
    void theJavadocExample() {
        var g = deps();
        assertEquals(List.of(Set.of("app"), Set.of("web", "core"), Set.of("util")), StrongComponents.of(g));
        assertEquals(StrongComponents.of(g), StrongComponents.condensation(g).topologicalOrder());
        assertEquals(List.of("web", "core"), List.copyOf(StrongComponents.of(g).get(1)), "in the order of nodes()");
    }

    @Test
    void theCondensationHasNoCyclesAndOneEdgePerPair() {
        // two cycles, a -> b -> a and c -> d -> e -> c, with three edges between them
        var g = Graph.<String, Integer>directed()
                .link("a", "b", 1).link("b", "a", 2)
                .link("c", "d", 3).link("d", "e", 4).link("e", "c", 5)
                .link("a", "c", 6).link("b", "d", 7).link("b", "d", 8)
                .link("e", "e", 9);
        var c = StrongComponents.condensation(g);
        assertTrue(c.isDirected());
        assertFalse(c.hasCycles());
        assertEquals(List.of(Set.of("a", "b"), Set.of("c", "d", "e")), List.copyOf(c.nodes()));
        assertEquals(1, c.edgeCount());
        assertTrue(c.isLinked(Set.of("a", "b"), Set.of("c", "d", "e")));
        assertEquals(List.of(List.of(Set.of("a", "b")), List.of(Set.of("c", "d", "e"))),
                c.layers().stream().map(List::copyOf).toList());
    }

    @Test
    void withoutCyclesEachNodeIsAComponent() {
        var g = Graph.<Integer, @Nullable Void>directed().link(1, 2).link(1, 3).link(2, 4).link(3, 4).add(5);
        var components = StrongComponents.of(g);
        assertEquals(5, components.size());
        assertTrue(components.stream().allMatch(c -> c.size() == 1));
        // a topological order, like the graph's own
        var order = components.stream().map(c -> c.iterator().next()).toList();
        assertTrue(order.indexOf(1) < order.indexOf(2) && order.indexOf(2) < order.indexOf(4));
        assertTrue(order.indexOf(1) < order.indexOf(3) && order.indexOf(3) < order.indexOf(4));
        assertEquals(g.edgeCount(), StrongComponents.condensation(g).edgeCount());
    }

    @Test
    void componentsComeBeforeThoseTheyLeadTo() {
        var g = Graph.<String, @Nullable Void>directed()
                .link("x", "y").link("y", "x")      // {x, y}
                .link("p", "q").link("q", "p")      // {p, q}
                .link("q", "x")                     // {p, q} before {x, y}
                .add("lone");
        var components = StrongComponents.of(g);
        assertEquals(3, components.size());
        assertTrue(components.indexOf(Set.of("p", "q")) < components.indexOf(Set.of("x", "y")));
        assertTrue(components.contains(Set.of("lone")));
    }

    @Test
    void undirectedGraphsHaveTheirConnectedComponents() {
        var g = Graph.<String, Integer>undirected().link("a", "b", 1).link("b", "c", 2).link("d", "e", 3).add("f");
        assertEquals(Set.of(Set.of("a", "b", "c"), Set.of("d", "e"), Set.of("f")), Set.copyOf(StrongComponents.of(g)));
        assertEquals(Set.copyOf(g.subgraphs().stream().map(s -> Set.copyOf(s.nodes())).toList()),
                Set.copyOf(StrongComponents.of(g)));
        var c = StrongComponents.condensation(g);
        assertFalse(c.isDirected());
        assertEquals(0, c.edgeCount());
    }

    @Test
    void emptyAndSelfLoops() {
        assertEquals(List.of(), StrongComponents.of(Graph.directed()));
        assertEquals(0, StrongComponents.condensation(Graph.directed()).size());
        var loop = Graph.<String, @Nullable Void>directed().link("a", "a");
        assertEquals(List.of(Set.of("a")), StrongComponents.of(loop));
        assertEquals(0, StrongComponents.condensation(loop).edgeCount());
    }

    @Test
    void longCyclesDoNotOverflowTheStack() {
        int n = 200_000;
        var g = Graph.<Integer, @Nullable Void>directed();
        for (int i = 0; i < n; i++) g.link(i, (i + 1) % n);
        g.link(0, n); // a tail out of the cycle
        var components = StrongComponents.of(g);
        assertEquals(2, components.size());
        assertEquals(n, components.get(0).size());
        assertEquals(Set.of(n), components.get(1));
    }

    @Test
    void agreesWithReachability() {
        // a random graph: u and v share a component iff each reaches the other
        var random = new Random(42);
        var g = Graph.<Integer, @Nullable Void>directed();
        for (int i = 0; i < 60; i++) g.add(i);
        for (int i = 0; i < 90; i++) g.link(random.nextInt(60), random.nextInt(60));
        var componentOf = new HashMap<Integer, Set<Integer>>();
        for (var c : StrongComponents.of(g)) for (int n : c) componentOf.put(n, c);
        for (int u : g.nodes()) {
            var reach = g.reachableFrom(u);
            for (int v : g.nodes()) {
                boolean mutual = u == v || reach.contains(v) && g.reachableFrom(v).contains(u);
                assertEquals(mutual, componentOf.get(u) == componentOf.get(v), u + ", " + v);
            }
        }
        assertFalse(StrongComponents.condensation(g).hasCycles());
    }
}
