package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class TransposeTest {

    /** a -1-> b -2-> d, a -3-> c -4-> d, plus isolated e */
    private static MutableGraph<String, Integer> diamond() {
        return Graph.<String, Integer>directed()
                .link("a", "b", 1).link("b", "d", 2).link("a", "c", 3).link("c", "d", 4).add("e");
    }

    @Test
    void edgesAreReversedWithTheirLabels() {
        var t = diamond().transpose();
        assertTrue(t.isDirected());
        assertEquals(diamond().nodes(), t.nodes());
        assertEquals(Set.of(new Edge<>("b", "a", 1), new Edge<>("d", "b", 2), new Edge<>("c", "a", 3), new Edge<>("d", "c", 4)),
                t.edges());
    }

    @Test
    void sourcesAndSinksSwap() {
        var g = diamond();
        var t = g.transpose();
        assertEquals(g.sinks(), t.sources());
        assertEquals(g.sources(), t.sinks());
    }

    @Test
    void reachabilityIsReversed() {
        var g = diamond();
        var t = g.transpose();
        for (var n : g.nodes()) {
            assertEquals(g.reaching(n), t.reachableFrom(n), n);
            assertEquals(g.reachableFrom(n), t.reaching(n), n);
        }
        assertEquals(List.of(List.of("d", "b", "a"), List.of("d", "c", "a")),
                t.paths("d", "a").stream().map(Path::nodes).toList());
    }

    @Test
    void transposingTwiceGivesTheOriginal() {
        var g = diamond().link("d", "d", 5).link("b", "a", 6); // a self loop and an edge back
        assertEquals(g, g.transpose().transpose());
    }

    @Test
    void parallelEdgesKeepTheirLabels() {
        var t = Graph.<String, Integer>directed().link("a", "b", 1).link("a", "b", 2).transpose();
        assertEquals(Set.of(new Edge<>("b", "a", 1), new Edge<>("b", "a", 2)), t.edges());
    }

    @Test
    void isASnapshot() {
        var g = diamond();
        var t = g.transpose();
        g.remove("a");
        assertTrue(t.contains("a"));
        assertEquals(4, t.edgeCount());
    }

    @Test
    void undirectedGraphIsItsOwnTranspose() {
        var g = Graph.<String, Integer>undirected().link("a", "b", 1).link("b", "c", 2);
        assertEquals(g, g.transpose());
        var i = g.immutable();
        assertSame(i, i.transpose());
    }

    @Test
    void empty() {
        assertTrue(Graph.empty().transpose().isEmpty());
    }
}
