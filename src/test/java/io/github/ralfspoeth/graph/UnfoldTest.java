package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class UnfoldTest {

    /** a tiny automaton: state -> (input -> next state) */
    private static final Map<String, Map<Character, String>> AUTOMATON = Map.of(
            "start", new LinkedHashMap<>(Map.of('a', "s1")),
            "s1", new LinkedHashMap<>(Map.of('b', "s2", 'c', "start")),
            "s2", Map.of());

    @Test
    void labelsComeWithTheSuccessors() {
        var g = Graph.<String, Character>directed()
                .unfold(List.of("start"), s -> AUTOMATON.get(s).entrySet().stream()
                        .map(e -> Map.entry(e.getKey(), e.getValue())).toList());
        assertEquals(Set.of("start", "s1", "s2"), g.nodes());
        assertEquals(3, g.edgeCount());
        assertTrue(g.containsEdge("start", "s1", 'a'));
        assertTrue(g.containsEdge("s1", "s2", 'b'));
        assertTrue(g.containsEdge("s1", "start", 'c'));
        assertTrue(g.hasCycles());
    }

    @Test
    void breadthFirstAndOncePerNode() {
        var calls = new ArrayList<Integer>();
        // binary heap numbering below 8, plus a back edge from every node to 1
        var g = Graph.<Integer, String>directed()
                .unfold(List.of(1), n -> {
                    calls.add(n);
                    var out = new ArrayList<Map.Entry<String, Integer>>();
                    if (2 * n < 8) out.add(Map.entry("left", 2 * n));
                    if (2 * n + 1 < 8) out.add(Map.entry("right", 2 * n + 1));
                    out.add(Map.entry("root", 1));
                    return out;
                });
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7), calls);
        assertEquals(List.copyOf(g.nodes()), calls);
        assertEquals(6 + 7, g.edgeCount());
        assertEquals(List.of("left", "right"),
                g.shortestPath(1, 5).orElseThrow().labels());
    }

    @Test
    void nullMeansNoSuccessorsAndDuplicateRootsCountOnce() {
        var calls = new ArrayList<String>();
        var g = Graph.<String, Integer>directed()
                .unfold(List.of("x", "x", "y"), s -> {
                    calls.add(s);
                    return null;
                });
        assertEquals(List.of("x", "y"), calls);
        assertEquals(Set.of("x", "y"), g.nodes());
        assertEquals(0, g.edgeCount());
    }

    @Test
    void parallelEdgesWithDistinctLabels() {
        var g = Graph.<String, Integer>directed()
                .unfold(List.of("a"), s -> s.equals("a")
                        ? List.of(Map.entry(1, "b"), Map.entry(2, "b"))
                        : List.of());
        assertEquals(2, g.edgeCount());
        assertEquals(List.of(new Edge<>("a", "b", 1), new Edge<>("a", "b", 2)),
                List.copyOf(g.successorsOf("a")));
    }

    @Test
    void nullLabelsWhereTheLabelTypeAdmitsThem() {
        var g = Graph.<String, Void>directed()
                .unfold(List.of("a"), s -> s.equals("a")
                        ? List.of(new AbstractMap.SimpleImmutableEntry<Void, String>(null, "b"))
                        : null);
        assertTrue(g.containsEdge("a", "b", null));
    }

    @Test
    void nullSuccessorIsRejected() {
        var g = Graph.<String, Integer>directed();
        assertThrows(NullPointerException.class, () -> g.unfold(List.of("a"),
                s -> List.of(new AbstractMap.SimpleImmutableEntry<Integer, String>(1, null))));
    }

    @Test
    void undirectedGraphsUnfoldToo() {
        var g = Graph.<Integer, String>undirected()
                .unfold(List.of(0), n -> n < 3 ? List.of(Map.entry("next", n + 1)) : null);
        assertFalse(g.isDirected());
        assertEquals(3, g.edgeCount());
        assertTrue(g.containsEdge(3, 2, "next"));
    }

    @Test
    void discoverIsUnfoldWithComputedLabels() {
        Map<String, List<String>> deps = Map.of("app", List.of("lib", "core"), "lib", List.of("core"));
        var viaDiscover = Graph.<String, String>directed()
                .discover(List.of("app"), deps::get, (from, to) -> from + "->" + to);
        var viaUnfold = Graph.<String, String>directed()
                .unfold(List.of("app"), from -> deps.getOrDefault(from, List.of()).stream()
                        .map(to -> Map.entry(from + "->" + to, to)).toList());
        assertEquals(viaUnfold, viaDiscover);
    }
}
