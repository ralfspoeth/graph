package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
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
        return List.copyOf(PathPattern.compile(pattern).find(g, start));
    }

    @Test
    void theJavadocExamples() {
        var p = PathPattern.compile("-[manages]->+ -[mentors]->?", LabelSyntax.<String>parsed(Function.identity()));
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
        assertEquals(Set.of(0, 1, 2), PathPattern.compile("-[x]->*").find(ring, 0));
        assertEquals(Set.of(0), PathPattern.compile("(-[x]->{3})+").find(ring, 0));
        assertEquals(Set.of(0, 1, 2), PathPattern.compile("(-[x]->*)*").find(ring, 0));
        var loop = Graph.<Integer, String>directed().link(0, 0, "x");
        assertEquals(Set.of(0), PathPattern.compile("-[x]->+").find(loop, 0));
    }

    @Test
    void theEmptyPatternMatchesTheStartNodes() {
        assertEquals(List.of("ann"), find(ORG, "ann", ""));
        assertEquals(List.of("ann", "bob"), find(ORG, "ann", "-[]->{0,1}"));
        assertEquals(Set.of("ann", "dev"), PathPattern.compile("  ").find(ORG, List.of("ann", "dev")));
    }

    @Test
    void severalStartNodes() {
        assertEquals(Set.of("bob", "dev"), PathPattern.compile("-[]->").find(ORG, List.of("ann", "cid")));
        assertEquals(Set.of(), PathPattern.compile("-[]->").find(ORG, List.of()));
    }

    @Test
    void undirectedGraphsIgnoreTheDirection() {
        var g = Graph.<String, String>undirected().link("a", "b", "x").link("c", "b", "x");
        assertEquals(Set.of("b"), PathPattern.compile("-[x]->").find(g, "a"));
        assertEquals(Set.of("b"), PathPattern.compile("<-[x]-").find(g, "a"));
        assertEquals(Set.of("a", "c"), PathPattern.compile("-[x]-> -[x]->").find(g, "a"));
    }

    @Test
    void predicatesForPlaceholders() {
        var roads = Graph.<String, Integer>directed().link("a", "b", 5).link("b", "c", 50).link("a", "c", 30);
        var shortHops = PathPattern.compile("-[?]->+", LabelSyntax.<Integer>parsed(Integer::valueOf), km -> km < 40);
        assertEquals(Set.of("b", "c"), shortHops.find(roads, "a"));
        assertEquals(Set.of(), shortHops.find(roads, "b"));
        var mixed = PathPattern.compile("-[5|?]-> -[?]->", LabelSyntax.<Integer>parsed(Integer::valueOf), km -> km > 100, km -> km > 40);
        assertEquals(Set.of("c"), mixed.find(roads, "a"));
    }

    @Test
    void namesFromAFunction() {
        record Rel(String kind, int since) {}
        var g = Graph.<String, Rel>directed().link("a", "b", new Rel("friend", 2020)).link("b", "c", new Rel("colleague", 2024));
        var p = PathPattern.compile("-[friend]-> -[colleague]->", LabelSyntax.names(Rel::kind));
        assertEquals(Set.of("c"), p.find(g, "a"));
        assertEquals(Set.of(), PathPattern.compile("-[friend]->").find(g, "a"), "compile(pattern) compares with toString()");
    }

    @Test
    void quotedAndUnusualNames() {
        var g = Graph.<String, String>directed()
                .link("a", "b", "works for").link("b", "c", "it's").link("c", "d", "x.y-z_$1");
        assertEquals(List.of("d"), find(g, "a", "-['works for']-> -['it''s']-> -[x.y-z_$1]->"));
        assertEquals(List.of("b"), find(g, "a", "-[works for]->"), "blanks within a label are part of it");
        var nulls = Graph.<String, Void>directed().link("a", "b");
        assertEquals(Set.of("b"), PathPattern.compile("-[null]->").find(nulls, "a"), "String.valueOf(null)");
    }

    @Test
    void labelsWithoutNameDoNotMatchNames() {
        var g = Graph.<String, String>directed().link("a", "b", "x");
        var p = PathPattern.compile("-[x]->", LabelSyntax.<String>names(_ -> null));
        assertEquals(Set.of(), p.find(g, "a"));
        assertEquals(Set.of("b"), PathPattern.compile("-[]->", LabelSyntax.<String>names(_ -> null)).find(g, "a"));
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
                new Case("-[|]->", 2),
                new Case("-[a]-> |", 8))) {
            if (c.pattern().equals("-[a]-> |")) {
                // an empty alternative is allowed: it matches the start node
                assertEquals(List.of("ann"), find(ORG, "ann", "-[a]-> |"));
                continue;
            }
            var e = assertThrows(PatternSyntaxException.class, () -> PathPattern.compile(c.pattern()).find(ORG, "ann"), c.pattern());
            assertEquals(c.index(), e.getIndex(), c.pattern() + ": " + e.getMessage());
            assertEquals(c.pattern(), e.getPattern());
        }
    }

    @Test
    void placeholdersAndPredicatesMustMatchInNumber() {
        assertThrows(IllegalArgumentException.class, () -> PathPattern.compile("-[?]->").find(ORG, "ann"));
        assertThrows(IllegalArgumentException.class,
                () -> PathPattern.compile("-[a]->", LabelSyntax.<String>parsed(Function.identity()), _ -> true));
        assertThrows(IllegalArgumentException.class,
                () -> PathPattern.compile("-[?]-> -[?]->", LabelSyntax.<String>parsed(Function.identity()), _ -> true));
    }

    @Test
    void startNodesMustBeInTheGraph() {
        assertThrows(IllegalArgumentException.class, () -> PathPattern.compile("-[]->").find(ORG, "zoe"));
        assertThrows(IllegalArgumentException.class, () -> PathPattern.compile("-[]->").find(ORG, List.of("ann", "zoe")));
    }

    @Test
    void aPatternIsReusableAcrossGraphs() {
        var p = PathPattern.compile("-[1]->+", LabelSyntax.names(String::valueOf));
        assertEquals("-[1]->+", p.toString());
        assertEquals(Set.of("b", "c", "d", "e"), p.find(CHAIN, "a"));
        assertEquals(Set.of(2L), p.find(Graph.<Long, Long>directed().link(1L, 2L, 1L), 1L));
    }

    // label syntaxes

    @Test
    void parsedLabelsCompareByEquals() {
        record Road(String name, int km) {}
        var roads = Graph.<String, Road>directed().link("a", "b", new Road("A1", 30)).link("b", "c", new Road("A7", 50));
        var p = PathPattern.compile("-[A1/30]-> -[A7/50 | A9/1]->", LabelSyntax.<Road>parsed(text -> {
            var parts = text.split("/");
            return new Road(parts[0], Integer.parseInt(parts[1]));
        }));
        assertEquals(Set.of("c"), p.find(roads, "a"));
        assertEquals(Set.of(), PathPattern.compile("-[A1/31]->", LabelSyntax.<Road>parsed(text -> {
            var parts = text.split("/");
            return new Road(parts[0], Integer.parseInt(parts[1]));
        })).find(roads, "a"));
    }

    @Test
    void parsedNullLabels() {
        var g = Graph.<String, Void>directed().link("a", "b");
        assertEquals(Set.of("b"), PathPattern.compile("-[none]->", LabelSyntax.<Void>parsed(_ -> null)).find(g, "a"));
    }

    @Test
    void theSyntaxSeesTheRawText() {
        var seen = new java.util.ArrayList<String>();
        PathPattern.compile("-[ kind: 'a|b]' | x ]-> <-[ 'it''s' ]-", LabelSyntax.<String>predicates(text -> {
            seen.add(text);
            return _ -> true;
        }));
        assertEquals(List.of("kind: 'a|b]'", "x", "'it''s'"), seen);
    }

    @Test
    void predicatesOfOnesOwn() {
        var roads = Graph.<String, Integer>directed().link("a", "b", 30).link("b", "c", 50).link("a", "c", 90);
        var km = LabelSyntax.<Integer>predicates(text -> {
            var limit = Integer.parseInt(text.substring(1).strip());
            return switch (text.charAt(0)) {
                case '<' -> l -> l < limit;
                case '>' -> l -> l > limit;
                default -> throw new IllegalArgumentException("expected < n or > n");
            };
        });
        assertEquals(Set.of("b", "c"), PathPattern.compile("-[< 60]->+", km).find(roads, "a"));
        assertEquals(Set.of("c"), PathPattern.compile("-[> 60]->", km).find(roads, "a"));
    }

    @Test
    void aFailingSyntaxIsASyntaxErrorAtTheLabel() {
        var integers = LabelSyntax.<Integer>parsed(Integer::valueOf);
        var e = assertThrows(PatternSyntaxException.class, () -> PathPattern.compile("-[1]-> -[ one ]->", integers));
        assertEquals(10, e.getIndex(), "at the label itself, after the blank");
        assertInstanceOf(NumberFormatException.class, e.getCause());
        assertTrue(e.getDescription().startsWith("not a label: one"), e.getDescription());
        assertThrows(PatternSyntaxException.class, () -> PathPattern.compile("-[x]->", LabelSyntax.<String>predicates(_ -> null)));
    }

    @Test
    void unquote() {
        assertEquals("it's", LabelSyntax.unquote(" 'it''s' "));
        assertEquals("deps", LabelSyntax.unquote(" deps "));
        assertEquals("'", LabelSyntax.unquote("'"));
        assertEquals("", LabelSyntax.unquote("''"));
        assertEquals("a b", LabelSyntax.unquote("a b"));
    }
}
