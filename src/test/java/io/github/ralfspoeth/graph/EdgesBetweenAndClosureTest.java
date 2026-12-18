package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EdgesBetweenAndClosureTest {

    // edgesBetween and isLinked

    @Test
    void edgesBetweenIgnoresLabelsAndKeepsOrder() {
        var g = Graph.<String, Integer>directed().link("a", "b", 2).link("a", "b", 1).link("b", "a", 3).link("a", "c", 4);
        assertEquals(List.of(new Edge<>("a", "b", 2), new Edge<>("a", "b", 1)), List.copyOf(g.edgesBetween("a", "b")));
        assertEquals(Set.of(new Edge<>("b", "a", 3)), g.edgesBetween("b", "a"));
        assertEquals(Set.of(), g.edgesBetween("c", "a"));
        assertTrue(g.isLinked("a", "b"));
        assertTrue(g.isLinked("b", "a"));
        assertFalse(g.isLinked("c", "a"));
    }

    @Test
    void undirectedEdgesAreOrientedAsAsked() {
        var g = Graph.<String, Integer>undirected().link("a", "b", 1);
        assertEquals(Set.of(new Edge<>("a", "b", 1)), g.edgesBetween("a", "b"));
        assertEquals(Set.of(new Edge<>("b", "a", 1)), g.edgesBetween("b", "a"));
        assertTrue(g.isLinked("b", "a"));
    }

    @Test
    void selfLoops() {
        var g = Graph.<String, Integer>directed().link("a", "a", 1).add("b");
        assertEquals(Set.of(new Edge<>("a", "a", 1)), g.edgesBetween("a", "a"));
        assertTrue(g.isLinked("a", "a"));
        assertFalse(g.isLinked("b", "b"));
    }

    @Test
    void unknownNodesAreNotLinked() {
        var g = Graph.<String, Integer>directed().link("a", "b", 1).immutable();
        assertEquals(Set.of(), g.edgesBetween("a", "x"));
        assertEquals(Set.of(), g.edgesBetween("x", "a"));
        assertFalse(g.isLinked("x", "y"));
    }

    @Test
    void edgesBetweenIsASnapshot() {
        var g = Graph.<String, Integer>directed().link("a", "b", 1);
        var between = g.edgesBetween("a", "b");
        g.link("a", "b", 2);
        assertEquals(1, between.size());
        assertThrows(UnsupportedOperationException.class, () -> between.add(new Edge<>("a", "b", 3)));
    }

    // transitiveClosure

    @Test
    void closureOfAChain() {
        var g = Graph.<String, String>directed().link("app", "lib", "uses").link("lib", "core", "uses").add("docs");
        var c = g.transitiveClosure();
        assertTrue(c.isDirected());
        assertEquals(g.nodes(), c.nodes());
        assertEquals(Set.of(
                new Edge<String, Void>("app", "lib", null),
                new Edge<String, Void>("app", "core", null),
                new Edge<String, Void>("lib", "core", null)), c.edges());
        assertFalse(c.hasCycles());
    }

    @Test
    void selfLoopsOnlyOnCycles() {
        // a -> b -> c -> b, and d -> d
        var g = Graph.<String, Void>directed().link("a", "b").link("b", "c").link("c", "b").link("d", "d");
        var c = g.transitiveClosure();
        assertFalse(c.isLinked("a", "a"));
        assertTrue(c.isLinked("b", "b"));
        assertTrue(c.isLinked("c", "c"));
        assertTrue(c.isLinked("d", "d"));
        assertTrue(c.isLinked("a", "c"));
        assertFalse(c.isLinked("c", "a"));
        assertEquals(2 + 2 + 2 + 1, c.edgeCount()); // a->b,c  b->b,c  c->b,c  d->d
    }

    @Test
    void closureIsReachability() {
        var g = Graph.<Integer, Void>directed()
                .discover(List.of(1), n -> n < 20 ? List.of(2 * n, 3 * n) : null);
        var c = g.transitiveClosure();
        for (var u : g.nodes()) {
            for (var v : g.nodes()) {
                boolean reachable = u.equals(v)
                        ? g.successorsOf(u).stream().anyMatch(e -> g.reachableFrom(e.to()).contains(u))
                        : g.reachableFrom(u).contains(v);
                assertEquals(reachable, c.isLinked(u, v), u + " -> " + v);
            }
        }
    }

    @Test
    void undirectedComponentsBecomeComplete() {
        var g = Graph.<String, Integer>undirected().link("a", "b", 1).link("b", "c", 2).add("d");
        var c = g.transitiveClosure();
        assertFalse(c.isDirected());
        assertEquals(Set.of("a", "b", "c", "d"), c.nodes());
        assertEquals(3 + 3, c.edgeCount()); // a-b, a-c, b-c, and a self-loop on each of them
        assertTrue(c.isLinked("c", "a"));
        assertTrue(c.isLinked("a", "a"));
        assertFalse(c.isLinked("d", "d"));
        assertFalse(c.isLinked("a", "d"));
    }

    @Test
    void closureOfTheEmptyGraphAndIdempotence() {
        assertTrue(Graph.<String, Integer>empty().transitiveClosure().isEmpty());
        var c = Graph.<String, Void>directed().link("a", "b").link("b", "c").link("c", "a").transitiveClosure();
        assertEquals(9, c.edgeCount());
        assertEquals(c, c.transitiveClosure());
    }
}
