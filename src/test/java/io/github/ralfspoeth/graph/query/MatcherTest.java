package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.Path;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MatcherTest {

    private static final Graph<String, String> ORG = Graph.<String, String>directed()
            .link("ann", "bob", "manages")
            .link("bob", "cid", "manages")
            .link("bob", "eve", "manages")
            .link("cid", "dev", "mentors")
            .immutable();

    private static Edge<String, String> e(String from, String to, String label) {
        return new Edge<>(from, to, label);
    }

    @Test
    void theJavadocExample() {
        var m = PathPattern.compile("-[manages]->+ -[mentors]->").matcher(ORG);
        assertSame(ORG, m.graph());
        assertEquals("-[manages]->+ -[mentors]->", m.pattern().toString());
        assertEquals(Set.of("dev"), m.nodes("ann"));
        assertEquals(List.of(e("ann", "bob", "manages"), e("bob", "cid", "manages"), e("cid", "dev", "mentors")),
                List.copyOf(m.edges("ann")), "bob -> eve leads to no match");
        var sub = m.subgraph("ann");
        assertTrue(sub.isDirected());
        assertEquals(List.of("ann", "bob", "cid", "dev"), List.copyOf(sub.nodes()));
        assertEquals(3, sub.edgeCount());
        var paths = m.paths("ann");
        assertEquals(1, paths.size());
        assertEquals(List.of("ann", "bob", "cid", "dev"), paths.getFirst().nodes());
        assertTrue(m.matches(paths.getFirst()));
    }

    @Test
    void nodesAreWhatFindReturns() {
        for (var pattern : List.of("-[manages]->+", "-[]->*", "<-[manages]-", "-[mentors]-> | -[manages]-> -[manages]->")) {
            var p = PathPattern.compile(pattern);
            for (var start : ORG.nodes()) {
                assertEquals(List.copyOf(p.find(ORG, start)), List.copyOf(p.matcher(ORG).nodes(start)), pattern + " from " + start);
            }
        }
    }

    @Test
    void edgesOfAllMatches() {
        var m = PathPattern.compile("-[manages]->+").matcher(ORG);
        assertEquals(Set.of(e("ann", "bob", "manages"), e("bob", "cid", "manages"), e("bob", "eve", "manages")), m.edges("ann"));
        assertEquals(Set.of(), m.edges("dev"));
        assertEquals(Set.of(), PathPattern.compile("-[mentors]->").matcher(ORG).edges("ann"));
    }

    @Test
    void edgesFollowedBackwardsAreTheGraphsOwn() {
        var m = PathPattern.compile("<-[mentors]- <-[manages]-+").matcher(ORG);
        assertEquals(Set.of(e("cid", "dev", "mentors"), e("bob", "cid", "manages"), e("ann", "bob", "manages")), m.edges("dev"));
        var paths = m.paths("dev");
        assertEquals(List.of("bob", "ann"), paths.stream().map(Path::last).toList());
        var toAnn = paths.get(1);
        assertEquals(List.of("dev", "cid", "bob", "ann"), toAnn.nodes());
        assertEquals(e("dev", "cid", "mentors"), toAnn.edges().getFirst(), "reversed, so that the path is connected");
        assertTrue(m.matches(toAnn));
    }

    @Test
    void theStartNodeBelongsToTheSubgraphOnlyIfAMatchStartsThere() {
        var m = PathPattern.compile("-[mentors]->").matcher(ORG);
        var sub = m.subgraph(List.of("ann", "cid"));
        assertEquals(Set.of("cid", "dev"), sub.nodes());
        assertEquals(Set.of(e("cid", "dev", "mentors")), sub.edges());
        var empty = PathPattern.compile("").matcher(ORG).subgraph("ann");
        assertEquals(Set.of("ann"), empty.nodes());
        assertEquals(0, empty.edgeCount());
    }

    @Test
    void cyclesAndShortestPaths() {
        // 0 -> 1 -> 2 -> 0, and a shortcut 0 -> 2
        var g = Graph.<Integer, String>directed().link(0, 1, "x").link(1, 2, "x").link(2, 0, "x").link(0, 2, "x");
        var m = PathPattern.compile("-[x]->+").matcher(g);
        assertEquals(Set.of(1, 2, 0), m.nodes(0));
        assertEquals(g.edges(), m.edges(0));
        var paths = m.paths(0);
        assertEquals(List.of(1, 1, 2), paths.stream().map(Path::length).toList(), "to 1 and 2 directly, back to 0 via 2");
        assertEquals(List.of(0, 2, 0), paths.get(2).nodes());
        paths.forEach(p -> assertTrue(m.matches(p), p.toString()));
    }

    @Test
    void shortestCountsEdgesNotPatternSteps() {
        // a -x-> b -y-> c and a -z-> c; the pattern prefers neither alternative syntactically
        var g = Graph.<String, String>directed().link("a", "b", "x").link("b", "c", "y").link("a", "c", "z");
        var m = PathPattern.compile("((-[x]-> -[y]->) | (((-[z]->))))").matcher(g);
        assertEquals(List.of(List.of("a", "c")), m.paths("a").stream().map(Path::nodes).toList());
    }

    @Test
    void severalStartNodes() {
        var m = PathPattern.compile("-[manages]->").matcher(ORG);
        assertEquals(Set.of("bob", "cid", "eve"), m.nodes(List.of("ann", "bob")));
        assertEquals(List.of("bob", "cid", "eve"), m.paths(List.of("ann", "bob")).stream().map(Path::last).toList());
        assertEquals(Set.of("ann", "bob", "cid", "eve"), m.subgraph(List.of("ann", "bob")).nodes());
    }

    @Test
    void undirectedGraphs() {
        var g = Graph.<String, String>undirected().link("a", "b", "x").link("b", "c", "x");
        var m = PathPattern.compile("-[x]-> -[x]->").matcher(g);
        assertEquals(Set.of("a", "c"), m.nodes("a"), "there and back again, or on");
        assertEquals(2, m.edges("a").size(), "each undirected edge once");
        var sub = m.subgraph("a");
        assertFalse(sub.isDirected());
        assertEquals(2, sub.edgeCount());
        var toC = m.paths("a").stream().filter(p -> p.last().equals("c")).findFirst().orElseThrow();
        assertEquals(List.of("a", "b", "c"), toC.nodes());
        assertTrue(m.matches(toC));
    }

    @Test
    void matches() {
        var m = PathPattern.compile("-[manages]->+ -[mentors]->").matcher(ORG);
        assertTrue(m.matches(Path.<String, String>of("ann").append("manages", "bob").append("manages", "cid").append("mentors", "dev")));
        assertTrue(m.matches(Path.<String, String>of("bob").append("manages", "cid").append("mentors", "dev")));
        assertFalse(m.matches(Path.<String, String>of("ann").append("manages", "bob").append("manages", "cid")), "incomplete");
        assertFalse(m.matches(Path.<String, String>of("ann").append("manages", "bob").append("mentors", "dev")), "no such edge");
        assertFalse(m.matches(Path.of("ann")));
        assertTrue(PathPattern.compile("-[]->*").matcher(ORG).matches(Path.of("ann")), "the empty path");
        var back = PathPattern.compile("<-[manages]-").matcher(ORG);
        assertTrue(back.matches(Path.<String, String>of("bob").append("manages", "ann")));
        assertFalse(back.matches(Path.<String, String>of("ann").append("manages", "bob")));
        var either = PathPattern.compile("-[manages]-").matcher(ORG);
        assertTrue(either.matches(Path.<String, String>of("bob").append("manages", "ann")));
        assertTrue(either.matches(Path.<String, String>of("ann").append("manages", "bob")));
    }

    @Test
    void theGraphMayChangeBetweenCalls() {
        var g = Graph.<String, String>directed().link("a", "b", "x");
        var m = PathPattern.compile("-[x]->+").matcher(g);
        assertEquals(Set.of("b"), m.nodes("a"));
        g.link("b", "c", "x");
        assertEquals(Set.of("b", "c"), m.nodes("a"));
    }

    @Test
    void startNodesMustBeInTheGraph() {
        var m = PathPattern.compile("-[]->").matcher(ORG);
        assertThrows(IllegalArgumentException.class, () -> m.nodes("zoe"));
        assertThrows(IllegalArgumentException.class, () -> m.edges("zoe"));
        assertThrows(IllegalArgumentException.class, () -> m.subgraph(List.of("ann", "zoe")));
        assertThrows(IllegalArgumentException.class, () -> m.paths("zoe"));
    }

    @Test
    void typedByTheGraph() {
        record Rel(String kind) {}
        var g = Graph.<String, Rel>directed().link("a", "b", new Rel("x"));
        PathPattern<Object, Object> any = PathPattern.compile("-[]->");
        Matcher<String, Rel> m = any.matcher(g);
        Set<Edge<String, Rel>> edges = m.edges("a");
        assertEquals(Set.of(new Edge<>("a", "b", new Rel("x"))), edges);
    }
}
