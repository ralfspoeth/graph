package io.github.ralfspoeth.graph;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class SourceAndSinkTest {

    @Test
    void single() {
        var g = Graph.<String, Void>directed().link("a", "b").link("a", "c").link("b", "d").link("c", "d");
        assertEquals(Optional.of("a"), g.source());
        assertEquals(Optional.of("d"), g.sink());
    }

    @Test
    void several() {
        var g = Graph.<String, Void>directed().link("a", "c").link("b", "c").link("c", "d").link("c", "e");
        assertEquals(Optional.empty(), g.source());
        assertEquals(Optional.empty(), g.sink());
    }

    @Test
    void none() {
        var cycle = Graph.<String, Void>directed().link("a", "b").link("b", "a");
        assertEquals(Optional.empty(), cycle.source());
        assertEquals(Optional.empty(), cycle.sink());
        assertEquals(Optional.empty(), Graph.empty().source());
        assertEquals(Optional.empty(), Graph.empty().sink());
    }

    @Test
    void singleNodeIsBoth() {
        var g = Graph.<String, Void>directed().add("x").immutable();
        assertEquals(Optional.of("x"), g.source());
        assertEquals(Optional.of("x"), g.sink());
    }

    @Test
    void onlySourceNeedNotReachEverything() {
        // a -> b, plus a separate cycle c <-> d
        var g = Graph.<String, Void>directed().link("a", "b").link("c", "d").link("d", "c");
        assertEquals(Optional.of("a"), g.source());
        assertFalse(g.reachableFrom("a").contains("c"));
    }

    @Test
    void transposeSwapsThem() {
        var g = Graph.<String, Void>directed().link("a", "b").link("b", "c");
        assertEquals(g.source(), g.transpose().sink());
        assertEquals(g.sink(), g.transpose().source());
    }

    @Test
    void undirectedCountsIsolatedNodes() {
        var g = Graph.<String, Void>undirected().link("a", "b").add("x");
        assertEquals(Optional.of("x"), g.source());
        assertEquals(Optional.of("x"), g.sink());
    }
}
