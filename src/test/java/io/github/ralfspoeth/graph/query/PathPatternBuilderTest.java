package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class PathPatternBuilderTest {

    private static final Graph<String, String> ORG = Graph.<String, String>directed()
            .link("ann", "bob", "manages")
            .link("bob", "cid", "manages")
            .link("bob", "eve", "manages")
            .link("cid", "dev", "mentors")
            .link("eve", "dev", "mentors")
            .immutable();

    private static final Predicate<String> MANAGES = "manages"::equals;
    private static final Predicate<String> MENTORS = "mentors"::equals;

    private static final LabelSyntax<String> STRINGS = LabelSyntax.parsed(Function.identity());

    /** the built pattern finds the same as its text, compiled */
    private static <T> Set<T> findBoth(PathPattern<? super T, String> built, Graph<T, String> g, T start, String expectedText,
                                       Predicate<String>... predicates) {
        assertEquals(expectedText, built.toString());
        var found = built.find(g, start);
        assertEquals(List.copyOf(found),
                List.copyOf(PathPattern.compile(expectedText, LabelSyntax.<String>predicates(_ -> _ -> true), predicates).find(g, start)),
                "the text compiles to an equivalent pattern");
        return found;
    }

    @Test
    void stepsInAllDirections() {
        assertEquals(Set.of("bob"), findBoth(PathPattern.<String, String>builder().forward(MANAGES).build(), ORG, "ann",
                "-[?]->", MANAGES));
        assertEquals(Set.of("cid", "eve"), findBoth(PathPattern.<String, String>builder().backward(MENTORS).build(), ORG, "dev",
                "<-[?]-", MENTORS));
        assertEquals(Set.of("cid", "eve", "ann"), findBoth(PathPattern.<String, String>builder().either(MANAGES).build(), ORG, "bob",
                "-[?]-", MANAGES));
        assertEquals(Set.of("cid", "eve"), PathPattern.<String, String>builder().forward().build().find(ORG, "bob"));
        assertEquals(Set.of("ann"), PathPattern.<String, String>builder().backward().build().find(ORG, "bob"));
        assertEquals(Set.of("ann", "cid", "eve"), PathPattern.<String, String>builder().either().build().find(ORG, "bob"));
        assertEquals("-[]-> <-[]- -[]-", PathPattern.<String, String>builder().forward().backward().either().build().toString());
    }

    @Test
    void theJavadocExamples() {
        var above = PathPattern.<String, String>builder()
                .backward(MENTORS)
                .backward(MANAGES).zeroOrMore()
                .build();
        assertEquals("<-[?]- <-[?]-*", above.toString());
        assertEquals(List.of("cid", "eve", "bob", "ann"), List.copyOf(above.find(ORG, "dev")));
    }

    @Test
    void repetitions() {
        var chain = Graph.<String, String>directed().link("a", "b", "x").link("b", "c", "x").link("c", "d", "x").link("d", "e", "x");
        Predicate<String> x = "x"::equals;
        assertEquals(Set.of("a", "b", "c", "d", "e"), findBoth(PathPattern.<String, String>builder().forward(x).zeroOrMore().build(), chain, "a", "-[?]->*", x));
        assertEquals(Set.of("b", "c", "d", "e"), findBoth(PathPattern.<String, String>builder().forward(x).oneOrMore().build(), chain, "a", "-[?]->+", x));
        assertEquals(Set.of("a", "b"), findBoth(PathPattern.<String, String>builder().forward(x).optional().build(), chain, "a", "-[?]->?", x));
        assertEquals(Set.of("c"), findBoth(PathPattern.<String, String>builder().forward(x).repeat(2, 2).build(), chain, "a", "-[?]->{2}", x));
        assertEquals(Set.of("c", "d"), findBoth(PathPattern.<String, String>builder().forward(x).repeat(2, 3).build(), chain, "a", "-[?]->{2,3}", x));
        assertEquals(Set.of("d", "e"), findBoth(PathPattern.<String, String>builder().forward(x).atLeast(3).build(), chain, "a", "-[?]->{3,}", x));
        assertEquals(Set.of("c", "e"), findBoth(PathPattern.<String, String>builder().group(g -> g.forward(x).forward(x)).oneOrMore().build(),
                chain, "a", "(-[?]-> -[?]->)+", x, x));
    }

    @Test
    void choicesAndGroups() {
        var p = PathPattern.<String, String>builder().backward(MANAGES).or().forward(MENTORS).build();
        assertEquals(Set.of("bob", "dev"), findBoth(p, ORG, "cid", "<-[?]- | -[?]->", MANAGES, MENTORS));

        var q = PathPattern.<String, String>builder()
                .group(g -> g.backward(MANAGES).or().forward(MENTORS)).oneOrMore()
                .build();
        assertEquals(Set.of("bob", "dev", "ann"), findBoth(q, ORG, "cid", "(<-[?]- | -[?]->)+", MANAGES, MENTORS));

        var r = PathPattern.<String, String>builder()
                .forward(MANAGES).group(g -> g.forward(MANAGES).or().forward(MENTORS))
                .build();
        assertEquals(Set.of("cid", "eve"), findBoth(r, ORG, "ann", "-[?]-> (-[?]-> | -[?]->)", MANAGES, MANAGES, MENTORS));
    }

    @Test
    void emptyPatternsAndAlternatives() {
        var empty = PathPattern.<String, String>builder().build();
        assertEquals("", empty.toString());
        assertEquals(Set.of("ann"), empty.find(ORG, "ann"));
        var orNothing = PathPattern.<String, String>builder().forward(MANAGES).or().build();
        assertEquals(Set.of("ann", "bob"), orNothing.find(ORG, "ann"));
        var emptyGroup = PathPattern.<String, String>builder().group(_ -> {}).zeroOrMore().build();
        assertEquals("()*", emptyGroup.toString());
        assertEquals(Set.of("ann"), emptyGroup.find(ORG, "ann"));
        assertEquals(Set.of("ann"), PathPattern.compile("()*", STRINGS).find(ORG, "ann"));
    }

    @Test
    void compiledPatternsCanBePartOfABuiltOne() {
        var managers = PathPattern.compile("<-[manages]-+", STRINGS);
        var p = PathPattern.<String, String>builder().backward(MENTORS).then(managers).build();
        assertEquals("<-[?]- <-[manages]-+", p.toString(), "the compiled part keeps its text");
        assertEquals(Set.of("bob", "ann"), p.find(ORG, "dev"));
        var q = PathPattern.<String, String>builder().forward().then(PathPattern.compile("-[a]- | -[b|'c d']->", STRINGS)).build();
        assertEquals("-[]-> (-[a]- | -[b|'c d']->)", q.toString(), "a choice within a sequence needs parentheses");
    }

    @Test
    void equalLabelsWithIsEqual() {
        record Rel(String kind) {}
        var g = Graph.<String, Rel>directed().link("a", "b", new Rel("x")).link("b", "c", new Rel("y"));
        var p = PathPattern.<String, Rel>builder().forward(Predicate.isEqual(new Rel("x"))).forward(Predicate.isEqual(new Rel("y"))).build();
        assertEquals(Set.of("c"), p.find(g, "a"));
    }

    @Test
    void misuse() {
        assertThrows(IllegalStateException.class, () -> PathPattern.<String, String>builder().zeroOrMore());
        assertThrows(IllegalStateException.class, () -> PathPattern.<String, String>builder().forward().or().optional());
        assertThrows(IllegalArgumentException.class, () -> PathPattern.<String, String>builder().forward().repeat(3, 2));
        assertThrows(IllegalArgumentException.class, () -> PathPattern.<String, String>builder().forward().repeat(-1, 2));
        assertThrows(IllegalArgumentException.class, () -> PathPattern.<String, String>builder().forward().atLeast(-1));
        assertThrows(NullPointerException.class, () -> PathPattern.<String, String>builder().forward(null));
    }

    @Test
    void aBuilderCanBeReused() {
        var b = PathPattern.<String, String>builder().forward(MANAGES);
        var one = b.build();
        var two = b.forward(MANAGES).build();
        assertEquals(Set.of("bob"), one.find(ORG, "ann"));
        assertEquals(Set.of("cid", "eve"), two.find(ORG, "ann"));
        assertEquals("-[?]->", one.toString());
        assertEquals("-[?]-> -[?]->", two.toString());
    }
}
