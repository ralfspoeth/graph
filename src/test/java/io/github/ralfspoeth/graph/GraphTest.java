package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class GraphTest {

    /** a -1-> b -2-> d, a -3-> c -4-> d, plus isolated e */
    private static MutableGraph<String, Integer> diamond() {
        return MutableGraph.<String, Integer>directed()
                .link("a", "b", 1)
                .link("b", "d", 2)
                .link("a", "c", 3)
                .link("c", "d", 4)
                .add("e");
    }

    @Test
    void emptyGraph() {
        var g = ImmutableGraph.<String, Integer>empty();
        assertTrue(g.isEmpty());
        assertTrue(g.isDirected());
        assertFalse(g.hasCycles());
        assertEquals(List.of(), g.topologicalOrder());
        assertTrue(g.subgraphs().isEmpty());
    }

    @Test
    void sourcesAndSinks() {
        var g = diamond();
        assertEquals(Set.of("a", "e"), g.sources());
        assertEquals(Set.of("d", "e"), g.sinks());
        assertEquals(5, g.size());
        assertEquals(4, g.edgeCount());
    }

    @Test
    void successorsAndPredecessors() {
        var g = diamond();
        assertEquals(Set.of(new Edge<>("a", "b", 1), new Edge<>("a", "c", 3)), g.successorsOf("a"));
        assertEquals(Set.of(new Edge<>("b", "d", 2), new Edge<>("c", "d", 4)), g.predecessorsOf("d"));
        assertThrows(IllegalArgumentException.class, () -> g.successorsOf("x"));
        assertThrows(NullPointerException.class, () -> g.successorsOf(null));
    }

    @Test
    void multipleLabelsBetweenSameNodes() {
        var g = MutableGraph.<String, Integer>directed().link("a", "b", 1).link("a", "b", 2).link("a", "b", 2);
        assertEquals(2, g.edgeCount());
        g.unlink("a", "b", 1);
        assertEquals(1, g.edgeCount());
        g.unlink("a", "b");
        assertEquals(0, g.edgeCount());
        assertEquals(Set.of("a", "b"), g.sinks());
    }

    @Test
    void nullLabels() {
        var g = new MutableGraph<String, Void>().link("a", "b");
        assertTrue(g.containsEdge("a", "b", null));
        assertEquals(List.of(Arrays.asList((Void) null)), g.paths("a", "b").stream().map(Path::labels).toList());
    }

    @Test
    void removeNodeRemovesIncidentEdges() {
        var g = diamond().remove("b").remove("b");
        assertEquals(2, g.edgeCount());
        assertTrue(g.edges().stream().noneMatch(e -> e.from().equals("b") || e.to().equals("b")));
    }

    @Test
    void cycles() {
        var g = diamond();
        assertFalse(g.hasCycles());
        g.link("d", "a", 5);
        assertTrue(g.hasCycles());
        assertThrows(IllegalStateException.class, g::topologicalOrder);
        g.unlink("d", "a").link("e", "e", 0);
        assertTrue(g.hasCycles());
    }

    @Test
    void topologicalOrder() {
        var g = diamond();
        var order = g.topologicalOrder();
        assertEquals(g.nodes(), new HashSet<>(order));
        for (var e : g.edges()) {
            assertTrue(order.indexOf(e.from()) < order.indexOf(e.to()), e.toString());
        }
    }

    @Test
    void reachability() {
        var g = diamond();
        assertEquals(Set.of("a", "b", "c", "d"), g.reachableFrom("a"));
        assertEquals(Set.of("b", "d"), g.reachableFrom("b"));
        assertEquals(Set.of("a", "b", "c", "d"), g.reaching("d"));
        assertEquals(Set.of("e"), g.reachableFrom("e"));
    }

    @Test
    void subgraphs() {
        var g = diamond();
        var from = g.subgraphFrom("b");
        assertEquals(Set.of("b", "d"), from.nodes());
        assertEquals(Set.of(new Edge<>("b", "d", 2)), from.edges());

        var components = g.subgraphs();
        assertEquals(2, components.size());
        assertEquals(Set.of(Set.of("a", "b", "c", "d"), Set.of("e")),
                new HashSet<>(components.stream().map(Graph::nodes).toList()));
    }

    @Test
    void paths() {
        var g = diamond();
        var paths = g.paths("a", "d");
        assertEquals(Set.of(List.of("a", "b", "d"), List.of("a", "c", "d")),
                new HashSet<>(paths.stream().map(Path::nodes).toList()));
        assertEquals(List.of(Path.of("a")), g.paths("a", "a"));
        assertTrue(g.paths("d", "a").isEmpty());
        assertTrue(g.paths("a", "e").isEmpty());
    }

    @Test
    void pathsTerminateOnCyclicGraphs() {
        var g = diamond().link("d", "a", 5).link("b", "b", 6);
        assertEquals(2, g.paths("a", "d").size());
        assertEquals(1, g.paths("d", "c").size());
    }

    @Test
    void shortestPathByEdgeCount() {
        var g = diamond().link("a", "d", 9);
        var p = g.shortestPath("a", "d").orElseThrow();
        assertEquals(List.of(9), p.labels());
        assertEquals(Optional.empty(), g.shortestPath("d", "a"));
        assertEquals(0, g.shortestPath("e", "e").orElseThrow().length());
    }

    @Test
    void path() {
        var p = Path.<String, Integer>of("a").append(1, "b").append(2, "c");
        assertEquals("a", p.first());
        assertEquals("c", p.last());
        assertEquals(2, p.length());
        assertEquals(List.of("a", "b", "c"), p.nodes());
        assertEquals(3, p.weight(i -> i, Weights.integers()));
        assertEquals("a -[1]-> b -[2]-> c", p.toString());
        assertThrows(IllegalArgumentException.class, () -> p.append(new Edge<>("x", "y", 3)));
    }

    @Test
    void immutableFactories() {
        var succ = Map.of("a", List.of("b", "c"), "b", List.of("c"));
        var g = ImmutableGraph.usingUnlabeledCollection(List.of("a", "b", "c"), succ::get);
        assertEquals(3, g.edgeCount());
        assertEquals(Set.of("c"), g.sinks());

        var labeled = ImmutableGraph.<String, String>usingLabelMap(List.of("a", "b"), n -> n.equals("a") ? Map.of("x", "b") : null);
        assertEquals(Set.of(new Edge<>("a", "b", "x")), labeled.edges());

        assertThrows(IllegalArgumentException.class,
                () -> ImmutableGraph.usingUnlabeledCollection(List.of("a"), n -> List.of("z")));
    }

    @Test
    void conversions() {
        var m = diamond();
        assertSame(m, m.mutable());
        var i = m.immutable();
        assertSame(i, i.immutable());
        assertSame(i, ImmutableGraph.copyOf(i));
        assertEquals(m, i);
        assertEquals(m.hashCode(), i.hashCode());
        m.remove("e");
        assertNotEquals(m, i);
        assertEquals(5, i.size());
        var copy = i.mutable();
        assertNotSame(copy, i.mutable());
        assertEquals(i, copy);
        assertFalse(MutableGraph.undirected().link("x", "y").immutable().mutable().isDirected());
    }

    @Test
    void returnedCollectionsAreUnmodifiableSnapshots() {
        var g = diamond();
        var nodes = g.nodes();
        assertThrows(UnsupportedOperationException.class, () -> nodes.add("z"));
        g.add("z");
        assertFalse(nodes.contains("z"));
    }
}
