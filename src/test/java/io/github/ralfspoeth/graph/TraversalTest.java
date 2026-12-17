package io.github.ralfspoeth.graph;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class TraversalTest {

    /** a -> b, a -> c, b -> d, c -> d */
    private static final Map<String, List<String>> DIAMOND = Map.of(
            "a", List.of("b", "c"),
            "b", List.of("d"),
            "c", List.of("d"));

    @Test
    void graphVisitsEachNodeOnce() {
        var t = Traversal.of(DIAMOND::get); // null for "d": no successors
        assertEquals(List.of("a", "b", "c", "d"), t.breadthFirst("a").toList());
        assertEquals(List.of("a", "b", "d", "c"), t.depthFirstPreOrder("a").toList());
        assertEquals(List.of("d", "b", "c", "a"), t.depthFirstPostOrder("a").toList());
    }

    @Test
    void treeVisitsEveryRoute() {
        var t = Traversal.ofTree(DIAMOND::get);
        assertEquals(List.of("a", "b", "c", "d", "d"), t.breadthFirst("a").toList());
        assertEquals(List.of("a", "b", "d", "c", "d"), t.depthFirstPreOrder("a").toList());
        assertEquals(List.of("d", "b", "d", "c", "a"), t.depthFirstPostOrder("a").toList());
    }

    @Test
    void cycles() {
        var t = Traversal.of((Integer n) -> List.of((n + 1) % 3));
        assertEquals(List.of(0, 1, 2), t.breadthFirst(0).toList());
        assertEquals(List.of(0, 1, 2), t.depthFirstPreOrder(0).toList());
        assertEquals(List.of(2, 1, 0), t.depthFirstPostOrder(0).toList());
    }

    @Test
    void severalStarts() {
        var t = Traversal.of(DIAMOND::get);
        assertEquals(List.of("c", "b", "d"), t.breadthFirst(List.of("c", "b", "c")).toList());
        assertEquals(List.of("c", "d", "b"), t.depthFirstPreOrder(List.of("c", "b")).toList());
        assertEquals(List.of("d", "c", "b"), t.depthFirstPostOrder(List.of("c", "b")).toList());
        assertEquals(List.of(), t.breadthFirst(List.of()).toList());
    }

    @Test
    void infiniteStructures() {
        // the binary tree 1 -> 2, 3; 2 -> 4, 5; ...
        var t = Traversal.ofTree((Integer n) -> List.of(2 * n, 2 * n + 1));
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), t.breadthFirst(1).limit(7).toList());
        assertEquals(List.of(1, 2, 4, 8, 16), t.depthFirstPreOrder(1).limit(5).toList());
        assertEquals(64, t.breadthFirst(1).filter(n -> n > 63).findFirst().orElseThrow());
    }

    @Test
    void successorsAreFetchedOnlyWhenNeeded() {
        var calls = new ArrayList<String>();
        var t = Traversal.of((String n) -> {
            calls.add(n);
            return DIAMOND.get(n);
        });
        assertEquals("a", t.breadthFirst("a").findFirst().orElseThrow());
        assertEquals(List.of(), calls);
        assertEquals(List.of("a", "b"), t.depthFirstPreOrder("a").limit(2).toList());
        assertEquals(List.of("a"), calls);
    }

    @Test
    void streamsAreIndependent() {
        var t = Traversal.of(DIAMOND::get);
        var it = t.breadthFirst("a").iterator();
        assertEquals(List.of("a", "b", "c", "d"), t.breadthFirst("a").toList());
        assertEquals("a", it.next());
        it.next();
        it.next();
        it.next();
        assertFalse(it.hasNext());
        assertThrows(NoSuchElementException.class, it::next);
    }

    @Test
    void nullNodesAreRejected() {
        var t = Traversal.of((String n) -> java.util.Arrays.asList("x", null));
        assertThrows(NullPointerException.class, () -> t.breadthFirst("a").toList());
    }

    @Test
    void graphTraversal() {
        var g = Graph.<String, Void>directed().addAll(List.of("a", "b", "c", "d"), DIAMOND::get);
        assertEquals(List.of("a", "b", "c", "d"), g.traversal().breadthFirst("a").toList());

        var deps = Graph.<String, Void>directed().link("app", "lib").link("app", "core").link("lib", "core");
        assertEquals(List.of("core", "lib", "app"), deps.traversal().depthFirstPostOrder("app").toList(),
                "dependencies first");

        var line = Graph.<String, Void>undirected().link("a", "b").link("b", "c");
        assertEquals(List.of("b", "a", "c"), line.traversal().breadthFirst("b").toList());

        var lazy = g.traversal().breadthFirst("x"); // nothing happens yet
        assertThrows(IllegalArgumentException.class, lazy::toList);
    }
}
