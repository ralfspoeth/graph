package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.Path;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.regex.PatternSyntaxException;

import static org.junit.jupiter.api.Assertions.*;

class NodeConditionTest {

    private static final Graph<String, String> ORG = Graph.<String, String>directed()
            .link("ann", "bob", "manages")
            .link("bob", "cid", "manages")
            .link("bob", "eve", "manages")
            .link("cid", "dev", "mentors")
            .link("eve", "dev", "mentors")
            .immutable();

    private static final List<String> EVERYONE = List.copyOf(ORG.nodes());

    private static List<String> find(Iterable<String> starts, String pattern) {
        return List.copyOf(PathPattern.compile(pattern).find(ORG, starts));
    }

    @Test
    void theJavadocExamples() {
        assertEquals(List.of("cid"), List.copyOf(PathPattern.compile("-[manages]->+ (cid)").find(ORG, "ann")));
        assertEquals(List.of("bob", "cid", "eve"), find(EVERYONE, "(ann) -[manages]->+"));
        assertEquals(List.of("dev"), find(EVERYONE, "-[]->+ (dev)"));
        assertEquals(List.of("cid", "eve"), find(EVERYONE, "-[manages]-> (bob|cid) -[manages]->"));
    }

    @Test
    void aConditionConsumesNoEdge() {
        assertEquals(List.of("ann"), find(EVERYONE, "(ann)"), "selects start nodes");
        assertEquals(List.of(), find(List.of("bob"), "(ann)"));
        assertEquals(List.of("ann"), find(EVERYONE, "(ann) (ann)"));
        assertEquals(List.of(), find(EVERYONE, "(ann) (bob)"), "both conditions on the same node");
        assertEquals(List.of("ann", "bob"), find(EVERYONE, "(ann | bob)"));
        assertEquals(List.of("ann", "bob"), find(EVERYONE, "(ann) | (bob)"));
    }

    @Test
    void conditionsCanBeRepeated() {
        assertEquals(EVERYONE, find(EVERYONE, "(ann)*"), "zero times matches anywhere");
        assertEquals(List.of("ann"), find(EVERYONE, "(ann)+"));
        assertEquals(List.of("bob", "cid", "eve"), find(List.of("ann"), "(-[manages]-> (bob|cid|eve))+"));
        assertEquals(List.of("bob", "cid"), find(List.of("ann"), "(-[manages]-> (bob|cid))+"),
                "eve fails the condition");
    }

    @Test
    void groupsAreStillGroups() {
        assertEquals(List.of("bob", "cid", "eve"), find(List.of("ann"), "(-[manages]->)+"));
        assertEquals(List.of("bob"), find(List.of("ann"), "( -[manages]-> )"));
        assertEquals(List.of("ann"), find(List.of("ann"), "()"));
        assertEquals(List.of("bob"), find(EVERYONE, "((ann) -[manages]->)"));
        assertEquals(List.of("ann", "bob"), find(List.of("ann"), "(| -[manages]->)"));
    }

    @Test
    void quotedNames() {
        var g = Graph.<String, String>directed().link("a b", "c)d", "x").link("c)d", "it's", "x");
        assertEquals(Set.of("c)d"), PathPattern.compile("('a b') -[x]-> ('c)d')").find(g, g.nodes()));
        assertEquals(Set.of("it's"), PathPattern.compile("-[x]-> ('it''s')").find(g, "c)d"));
    }

    @Test
    void namesAreTheNodesToString() {
        record Person(String name) {
            @Override
            public String toString() {
                return name;
            }
        }
        var ann = new Person("ann");
        var bob = new Person("bob");
        var g = Graph.<Person, String>directed().link(ann, bob, "manages");
        assertEquals(Set.of(bob), PathPattern.compile("(ann) -[manages]->").find(g, g.nodes()));
    }

    @Test
    void syntaxErrors() {
        var e = assertThrows(PatternSyntaxException.class, () -> PathPattern.compile("-[a]-> (?)"));
        assertEquals(8, e.getIndex());
        e = assertThrows(PatternSyntaxException.class, () -> PathPattern.compile("(ann"));
        assertEquals("missing ')'", e.getDescription());
        e = assertThrows(PatternSyntaxException.class, () -> PathPattern.compile("(ann|)"));
        assertEquals("expected a node", e.getDescription());
        e = assertThrows(PatternSyntaxException.class, () -> PathPattern.compile("('ann)"));
        assertEquals("unterminated quote", e.getDescription());
    }

    @Test
    void builtConditions() {
        var p = PathPattern.<String, String>builder()
                .node("ann"::equals)
                .forward("manages"::equals).node(name -> name.length() == 3).forward("manages"::equals)
                .build();
        assertEquals("(?) -[?]-> (?) -[?]->", p.toString());
        assertEquals(Set.of("cid", "eve"), p.find(ORG, ORG.nodes()));

        var endsWithE = PathPattern.<String, String>builder()
                .forward().oneOrMore().node(name -> name.endsWith("e"))
                .build();
        assertEquals("-[]->+ (?)", endsWithE.toString());
        assertEquals(Set.of("eve"), endsWithE.find(ORG, "ann"));

        var repeated = PathPattern.<String, String>builder().node("ann"::equals).zeroOrMore().build();
        assertEquals("(?)*", repeated.toString());
    }

    @Test
    void builtWithACompiledPart() {
        var p = PathPattern.<String, String>builder()
                .then(PathPattern.compile("(ann)"))
                .forward("manages"::equals).oneOrMore()
                .build();
        assertEquals("(ann) -[?]->+", p.toString());
        assertEquals(Set.of("bob", "cid", "eve"), p.find(ORG, ORG.nodes()));
    }

    @Test
    void typedNodes() {
        record Person(String name, int age) {}
        var ann = new Person("ann", 50);
        var bob = new Person("bob", 40);
        var cid = new Person("cid", 30);
        var g = Graph.<Person, String>directed().link(ann, bob, "manages").link(bob, cid, "manages");
        PathPattern<Person, String> olderThan35 = PathPattern.<Person, String>builder()
                .forward("manages"::equals).oneOrMore().node(p -> p.age() > 35)
                .build();
        assertEquals(Set.of(bob), olderThan35.find(g, ann));
        Matcher<Person, String> m = olderThan35.matcher(g);
        assertEquals(Set.of(new Edge<>(ann, bob, "manages")), m.edges(ann));
    }

    @Test
    void theMatcherHonoursConditions() {
        var m = PathPattern.compile("-[manages]->+ (eve) -[mentors]->").matcher(ORG);
        assertEquals(Set.of("dev"), m.nodes("ann"));
        assertEquals(List.of(new Edge<>("ann", "bob", "manages"), new Edge<>("bob", "eve", "manages"),
                new Edge<>("eve", "dev", "mentors")), List.copyOf(m.edges("ann")), "not by way of cid");
        assertEquals(List.of("ann", "bob", "eve", "dev"), m.paths("ann").getFirst().nodes());
        assertEquals(List.of("ann", "bob", "eve", "dev"), List.copyOf(m.subgraph("ann").nodes()));

        var viaEve = Path.<String, String>of("ann").append("manages", "bob").append("manages", "eve").append("mentors", "dev");
        var viaCid = Path.<String, String>of("ann").append("manages", "bob").append("manages", "cid").append("mentors", "dev");
        assertTrue(m.matches(viaEve));
        assertFalse(m.matches(viaCid));

        var startsAtAnn = PathPattern.compile("(ann) -[manages]->").matcher(ORG);
        assertTrue(startsAtAnn.matches(Path.<String, String>of("ann").append("manages", "bob")));
        assertFalse(startsAtAnn.matches(Path.<String, String>of("bob").append("manages", "cid")));
        assertTrue(PathPattern.compile("(ann)").matcher(ORG).matches(Path.of("ann")));
        assertFalse(PathPattern.compile("(ann)").matcher(ORG).matches(Path.of("bob")));
    }
}
