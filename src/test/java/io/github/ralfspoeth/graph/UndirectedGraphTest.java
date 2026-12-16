package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UndirectedGraphTest {

    /** a - b - c, plus isolated d */
    private static MutableGraph<String, Integer> line() {
        return MutableGraph.<String, Integer>undirected().link("a", "b", 1).link("b", "c", 2).add("d");
    }

    @Test
    void edgesAreStoredOnce() {
        var g = line();
        assertFalse(g.isDirected());
        assertEquals(2, g.edgeCount());
        assertEquals(Set.of(new Edge<>("a", "b", 1), new Edge<>("b", "c", 2)), g.edges());
        g.link("b", "a", 1); // same edge, other orientation
        assertEquals(2, g.edgeCount());
        assertTrue(g.containsEdge("b", "a", 1));
        assertTrue(g.containsEdge("a", "b", 1));
    }

    @Test
    void neighboursInBothDirections() {
        var g = line();
        assertEquals(Set.of(new Edge<>("b", "a", 1), new Edge<>("b", "c", 2)), g.successorsOf("b"));
        assertEquals(Set.of(new Edge<>("a", "b", 1), new Edge<>("c", "b", 2)), g.predecessorsOf("b"));
        assertEquals(Set.of(new Edge<>("c", "b", 2)), g.successorsOf("c"));
    }

    @Test
    void sourcesAndSinksAreIsolatedNodes() {
        var g = line();
        assertEquals(Set.of("d"), g.sources());
        assertEquals(Set.of("d"), g.sinks());
    }

    @Test
    void reachabilityIgnoresOrientation() {
        var g = line();
        assertEquals(Set.of("a", "b", "c"), g.reachableFrom("c"));
        assertEquals(Set.of("a", "b", "c"), g.reaching("a"));
        assertEquals(2, g.subgraphs().size());
        assertFalse(g.subgraphFrom("a").isDirected());
    }

    @Test
    void pathsFollowEdgesBackwards() {
        var g = line();
        var p = g.shortestPath("c", "a").orElseThrow();
        assertEquals(List.of("c", "b", "a"), p.nodes());
        assertEquals(List.of(2, 1), p.labels());
        assertEquals(1, g.paths("c", "a").size());
    }

    @Test
    void unlinkInEitherOrientation() {
        var g = line().unlink("b", "a", 1);
        assertEquals(1, g.edgeCount());
        assertTrue(g.successorsOf("a").isEmpty());
        g.unlink("c", "b");
        assertEquals(0, g.edgeCount());
        assertEquals(Set.of("a", "b", "c", "d"), g.sources());
    }

    @Test
    void removeNode() {
        var g = line().remove("b");
        assertEquals(0, g.edgeCount());
        assertTrue(g.successorsOf("a").isEmpty());
        assertTrue(g.successorsOf("c").isEmpty());
    }

    @Test
    void cycles() {
        var g = line();
        assertFalse(g.hasCycles(), "a single edge is no cycle");
        g.link("c", "a", 3);
        assertTrue(g.hasCycles());
        assertTrue(MutableGraph.<String, Integer>undirected().link("a", "a", 0).hasCycles());
        assertTrue(MutableGraph.<String, Integer>undirected().link("a", "b", 0).link("b", "a", 1).hasCycles());
        assertThrows(UnsupportedOperationException.class, g::topologicalOrder);
    }

    @Test
    void selfLoop() {
        var g = MutableGraph.<String, Integer>undirected().link("a", "a", 0);
        assertEquals(1, g.edgeCount());
        assertEquals(Set.of(new Edge<>("a", "a", 0)), g.successorsOf("a"));
        g.unlink("a", "a");
        assertEquals(0, g.edgeCount());
    }

    @Test
    void equalityIgnoresOrientation() {
        var g1 = MutableGraph.<String, Integer>undirected().link("a", "b", 1);
        var g2 = MutableGraph.<String, Integer>undirected().link("b", "a", 1);
        assertEquals(g1, g2);
        assertEquals(g1.hashCode(), g2.hashCode());
        assertNotEquals(g1, MutableGraph.<String, Integer>directed().link("a", "b", 1));
    }

    @Test
    void immutableUndirected() {
        var g = MutableGraph.<String, String>undirected()
                .addAll(List.of("a", "b"), List.of(new Edge<>("a", "b", "x")))
                .immutable();
        assertEquals(Set.of("a", "b"), new HashSet<>(g.reachableFrom("b")));
        assertEquals(line().immutable(), line());
    }
}
