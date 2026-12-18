package io.github.ralfspoeth.graph;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.PatternSyntaxException;

import static org.junit.jupiter.api.Assertions.*;

class PathPatternTest {

    private static final Graph<String, String> ORG = Graph.<String, String>directed()
            .link("ann", "bob", "manages")
            .link("bob", "cid", "manages")
            .link("bob", "eve", "manages")
            .link("cid", "dev", "mentors")
            .link("eve", "dev", "mentors")
            .immutable();

    /** a -1-> b -1-> c -1-> d -1-> e */
    private static final Graph<String, Integer> CHAIN = Graph.<String, Integer>directed()
            .link("a", "b", 1).link("b", "c", 1).link("c", "d", 1).link("d", "e", 1)
            .immutable();

    private static List<String> find(Graph<String, ?> g, String start, String pattern) {
        return List.copyOf(g.find(start, pattern));
    }

    @Test
    void theJavadocExamples() {
        var p = PathPattern.<String>compile("-[manages]->+ -[mentors]->?", Function.identity());
        assertEquals(List.of("bob", "cid", "eve", "dev"), List.copyOf(p.find(ORG, "ann")));
        assertEquals(List.of("bob", "cid", "eve"), find(ORG, "ann", "-[manages]->+"));
        assertEquals(List.of("cid", "eve", "bob", "ann"), find(ORG, "dev", "<-[mentors]- <-[manages]-*"));
    }

    @Test
    void singleSteps() {
        assertEquals(List.of("bob"), find(ORG, "ann", "-[manages]->"));
        assertEquals(List.of(), find(ORG, "ann", "-[mentors]->"));
        assertEquals(List.of("cid", "eve"), find(ORG, "dev", "<-[mentors]-"));
        assertEquals(List.of("cid", "eve", "ann"), find(ORG, "bob", "-[manages]-"), "successors first");
        assertEquals(List.of("cid", "eve"), find(ORG, "bob", "-[]->"));
    }

    @Test
    void sequencesAndChoices() {
        assertEquals(List.of("cid", "eve"), find(ORG, "ann", "-[manages]-> -[manages]->"));
        assertEquals(List.of("dev"), find(ORG, "bob", "-[]-> -[mentors]->"));
        assertEquals(List.of("bob", "dev"), find(ORG, "cid", "<-[manages]- | -[mentors]->"));
        assertEquals(List.of("dev", "bob"), find(ORG, "cid", "-[manages|mentors]-"), "successors first");
        assertEquals(List.of("ann", "dev"), find(ORG, "bob", "(<-[manages]- | -[]-> -[]->)"));
    }

    @Test
    void repetitions() {
        assertEquals(List.of("a", "b", "c", "d", "e"), find(CHAIN, "a", "-[1]->*"));
        assertEquals(List.of("b", "c", "d", "e"), find(CHAIN, "a", "-[1]->+"));
        assertEquals(List.of("a", "b"), find(CHAIN, "a", "-[1]->?"));
        assertEquals(List.of("c"), find(CHAIN, "a", "-[1]->{2}"));
        assertEquals(List.of("c", "d"), find(CHAIN, "a", "-[1]->{2,3}"));
        assertEquals(List.of("d", "e"), find(CHAIN, "a", "-[1]->{3,}"));
        assertEquals(List.of("a"), find(CHAIN, "a", "-[1]->{0}"));
        assertEquals(List.of("c", "e"), find(CHAIN, "a", "(-[]-> -[]->)+"));
        assertEquals(List.of("a", "c", "e"), find(CHAIN, "a", "(-[]->{2})*"));
        assertEquals(List.of("b", "d"), find(CHAIN, "a", "-[]-> (-[]-> -[]->)*"));
    }

    @Test
    void cyclesTerminate() {
        var ring = Graph.<Integer, String>directed().link(0, 1, "x").link(1, 2, "x").link(2, 0, "x");
        assertEquals(Set.of(0, 1, 2), ring.find(0, "-[x]->*"));
        assertEquals(Set.of(0), ring.find(0, "(-[x]->{3})+"));
        assertEquals(Set.of(0, 1, 2), ring.find(0, "(-[x]->*)*"));
        var loop = Graph.<Integer, String>directed().link(0, 0, "x");
        assertEquals(Set.of(0), loop.find(0, "-[x]->+"));
    }

    @Test
    void theEmptyPatternMatchesTheStartNodes() {
        assertEquals(List.of("ann"), find(ORG, "ann", ""));
        assertEquals(List.of("ann", "bob"), find(ORG, "ann", "-[]->{0,1}"));
        assertEquals(Set.of("ann", "dev"), ORG.find(List.of("ann", "dev"), "  "));
    }

    @Test
    void severalStartNodes() {
        assertEquals(Set.of("bob", "dev"), ORG.find(List.of("ann", "cid"), "-[]->"));
        assertEquals(Set.of(), ORG.find(List.of(), "-[]->"));
    }

    @Test
    void undirectedGraphsIgnoreTheDirection() {
        var g = Graph.<String, String>undirected().link("a", "b", "x").link("c", "b", "x");
        assertEquals(Set.of("b"), g.find("a", "-[x]->"));
        assertEquals(Set.of("b"), g.find("a", "<-[x]-"));
        assertEquals(Set.of("a", "c"), g.find("a", "-[x]-> -[x]->"));
    }

    @Test
    void predicatesForPlaceholders() {
        var roads = Graph.<String, Integer>directed().link("a", "b", 5).link("b", "c", 50).link("a", "c", 30);
        var shortHops = PathPattern.<Integer>compile("-[?]->+", _ -> null, km -> km < 40);
        assertEquals(Set.of("b", "c"), shortHops.find(roads, "a"));
        assertEquals(Set.of(), shortHops.find(roads, "b"));
        var mixed = PathPattern.<Integer>compile("-[5|?]-> -[?]->", String::valueOf, km -> km > 100, km -> km > 40);
        assertEquals(Set.of("c"), mixed.find(roads, "a"));
    }

    @Test
    void namesFromAFunction() {
        record Rel(String kind, int since) {}
        var g = Graph.<String, Rel>directed().link("a", "b", new Rel("friend", 2020)).link("b", "c", new Rel("colleague", 2024));
        var p = PathPattern.<Rel>compile("-[friend]-> -[colleague]->", Rel::kind);
        assertEquals(Set.of("c"), p.find(g, "a"));
        assertEquals(Set.of(), g.find("a", "-[friend]->"), "Graph.find compares with toString()");
    }

    @Test
    void quotedAndUnusualNames() {
        var g = Graph.<String, String>directed()
                .link("a", "b", "works for").link("b", "c", "it's").link("c", "d", "x.y-z_$1");
        assertEquals(List.of("d"), find(g, "a", "-['works for']-> -['it''s']-> -[x.y-z_$1]->"));
        var nulls = Graph.<String, Void>directed().link("a", "b");
        assertEquals(Set.of("b"), nulls.find("a", "-[null]->"), "String.valueOf(null)");
    }

    @Test
    void labelsWithoutNameDoNotMatchNames() {
        var g = Graph.<String, String>directed().link("a", "b", "x");
        var p = PathPattern.<String>compile("-[x]->", _ -> null);
        assertEquals(Set.of(), p.find(g, "a"));
        assertEquals(Set.of("b"), PathPattern.<String>compile("-[]->", _ -> null).find(g, "a"));
    }

    @Test
    void syntaxErrorsSayWhere() {
        record Case(String pattern, int index) {}
        for (var c : List.of(
                new Case("-[a]", 3),
                new Case("-[a]->)", 6),
                new Case("(-[a]->", 7),
                new Case("a", 0),
                new Case("-[]->{3,2}", 10),
                new Case("-[]->{x}", 6),
                new Case("-['a]->", 2),
                new Case("-[a b]->", 4),
                new Case("-[|]->", 2),
                new Case("-[a]-> |", 8))) {
            if (c.pattern().equals("-[a]-> |")) {
                // an empty alternative is allowed: it matches the start node
                assertEquals(List.of("ann"), find(ORG, "ann", "-[a]-> |"));
                continue;
            }
            var e = assertThrows(PatternSyntaxException.class, () -> ORG.find("ann", c.pattern()), c.pattern());
            assertEquals(c.index(), e.getIndex(), c.pattern() + ": " + e.getMessage());
            assertEquals(c.pattern(), e.getPattern());
        }
    }

    @Test
    void placeholdersAndPredicatesMustMatchInNumber() {
        assertThrows(IllegalArgumentException.class, () -> ORG.find("ann", "-[?]->"));
        assertThrows(IllegalArgumentException.class,
                () -> PathPattern.<String>compile("-[a]->", Function.identity(), _ -> true));
        assertThrows(IllegalArgumentException.class,
                () -> PathPattern.<String>compile("-[?]-> -[?]->", Function.identity(), _ -> true));
    }

    @Test
    void startNodesMustBeInTheGraph() {
        assertThrows(IllegalArgumentException.class, () -> ORG.find("zoe", "-[]->"));
        assertThrows(IllegalArgumentException.class, () -> ORG.find(List.of("ann", "zoe"), "-[]->"));
    }

    @Test
    void aPatternIsReusableAcrossGraphs() {
        var p = PathPattern.<Object>compile("-[1]->+", String::valueOf);
        assertEquals("-[1]->+", p.toString());
        assertEquals(Set.of("b", "c", "d", "e"), p.find(CHAIN, "a"));
        assertEquals(Set.of(2L), p.find(Graph.<Long, Long>directed().link(1L, 2L, 1L), 1L));
    }
}
