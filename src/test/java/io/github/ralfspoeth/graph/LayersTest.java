package io.github.ralfspoeth.graph;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class LayersTest {

    @Test
    void diamond() {
        var g = MutableGraph.<String, Void>directed()
                .link("a", "b").link("a", "c").link("b", "d").link("c", "d").add("e");
        assertEquals(List.of(Set.of("a", "e"), Set.of("b", "c"), Set.of("d")), g.layers());
    }

    @Test
    void nodeWaitsForItsLatestPredecessor() {
        // d depends on a directly and on c via b
        var g = MutableGraph.<String, Void>directed().link("a", "b").link("b", "c").link("c", "d").link("a", "d");
        assertEquals(List.of(Set.of("a"), Set.of("b"), Set.of("c"), Set.of("d")), g.layers());
    }

    @Test
    void emptyGraph() {
        assertEquals(List.of(), ImmutableGraph.empty().layers());
    }

    @Test
    void graphIsUnchanged() {
        var g = MutableGraph.<String, Void>directed().link("a", "b");
        var before = g.immutable();
        g.layers();
        assertEquals(before, g);
    }

    @Test
    void cyclesAreRejected() {
        var g = MutableGraph.<String, Void>directed().link("a", "b").link("b", "c").link("c", "b");
        assertThrows(IllegalStateException.class, g::layers);
        assertThrows(IllegalStateException.class, () -> MutableGraph.<String, Void>directed().link("a", "a").layers());
    }

    @Test
    void undirectedIsRejected() {
        assertThrows(UnsupportedOperationException.class, () -> MutableGraph.undirected().add("a").layers());
    }

    @Test
    void sameAsRemovingSourcesRepeatedly() {
        var random = new Random(42);
        for (int round = 0; round < 50; round++) {
            // random DAG: edges only from lower to higher numbers
            var g = MutableGraph.<Integer, Void>directed();
            for (int i = 0; i < 30; i++) g.add(i);
            for (int k = 0; k < 60; k++) {
                int a = random.nextInt(30), b = random.nextInt(30);
                if (a < b) g.link(a, b);
            }
            var expected = new ArrayList<Set<Integer>>();
            var work = new MutableGraph<>(g);
            while (!work.isEmpty()) {
                var sources = work.sources();
                expected.add(sources);
                sources.forEach(work::remove);
            }
            assertEquals(expected, g.layers());
        }
    }
}
