package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.PatternSyntaxException;

import static org.junit.jupiter.api.Assertions.*;

class NodeSyntaxTest {

    record Person(String name, int age) {}

    private static final Person ANN = new Person("ann", 60);
    private static final Person BOB = new Person("bob", 45);
    private static final Person CID = new Person("cid", 30);
    private static final Person DEV = new Person("dev", 50);

    private static final Graph<Person, String> ORG = Graph.<Person, String>directed()
            .link(ANN, BOB, "manages").link(BOB, CID, "manages").link(CID, DEV, "manages")
            .immutable();

    private static final LabelSyntax<String> STRINGS = LabelSyntax.parsed(Function.identity());

    /** "ann" for a name, "> 40" for an age */
    private static final NodeSyntax<Person> PEOPLE = text -> {
        if (text.startsWith(">")) {
            int age = Integer.parseInt(text.substring(1).strip());
            return p -> p.age() > age;
        }
        var name = LabelSyntax.unquote(text);
        return p -> p.name().equals(name);
    };

    @Test
    void predicatesFactory() {
        var older = NodeSyntax.<Person>predicates(text -> p -> p.age() > Integer.parseInt(text));
        assertEquals(Set.of(BOB), PathPattern.compile("-[manages]-> (40)", older, STRINGS).find(ORG, ANN));
    }

    @Test
    void theJavadocExample() {
        var p = PathPattern.compile("(ann) -[manages]->+ (> 40)", PEOPLE, LabelSyntax.names(String::valueOf));
        assertEquals(List.of(BOB, DEV), List.copyOf(p.find(ORG, ORG.nodes())));
    }

    @Test
    void aConditionInTheMiddleIsNoFilterOnTheResults() {
        // managed by someone over 40: cid by bob, but not dev by cid
        var p = PathPattern.compile("(> 40) -[manages]->", PEOPLE, STRINGS);
        assertEquals(Set.of(BOB, CID), p.find(ORG, ORG.nodes()));
        // only through people over 40
        var q = PathPattern.compile("(-[manages]-> (> 40))+", PEOPLE, STRINGS);
        assertEquals(Set.of(BOB), q.find(ORG, ANN), "cid is 30; dev is beyond cid");
    }

    @Test
    void alternativesAndQuotes() {
        var p = PathPattern.compile("('cid' | > 55)", PEOPLE, STRINGS);
        assertEquals(Set.of(ANN, CID), p.find(ORG, ORG.nodes()));
    }

    @Test
    void namesAndParsed() {
        var byName = NodeSyntax.names(Person::name);
        assertEquals(Set.of(CID), PathPattern.compile("-[manages]->+ ('cid')", byName, STRINGS).find(ORG, ANN));

        var g = Graph.<Integer, String>directed().link(1, 2, "next").link(2, 3, "next");
        var ints = NodeSyntax.<Integer>parsed(Integer::valueOf);
        assertEquals(Set.of(3), PathPattern.compile("-[next]->+ (3)", ints, STRINGS).find(g, 1));
    }

    @Test
    void placeholdersAreForLabels() {
        var p = PathPattern.compile("(> 40) -[?]->", PEOPLE, STRINGS, "manages"::equals);
        assertEquals(Set.of(BOB, CID), p.find(ORG, ORG.nodes()));
        assertThrows(IllegalArgumentException.class,
                () -> PathPattern.compile("(> 40)", PEOPLE, STRINGS, "manages"::equals));
    }

    @Test
    void aFailingSyntaxIsASyntaxErrorAtTheNode() {
        var e = assertThrows(PatternSyntaxException.class,
                () -> PathPattern.compile("-[manages]-> (> forty)", PEOPLE, STRINGS));
        assertEquals(14, e.getIndex(), "at the text inside the parentheses");
        assertTrue(e.getDescription().startsWith("not a node: > forty"), e.getDescription());
        assertInstanceOf(NumberFormatException.class, e.getCause());
    }

    @Test
    void theDefaultComparesWithToString() {
        var g = Graph.<String, String>directed().link("a", "b", "x");
        assertEquals(Set.of("b"), PathPattern.compile("(a) -[x]->", STRINGS).find(g, g.nodes()));
        assertEquals(Set.of("b"), PathPattern.compile("(a) -[x]->", NodeSyntax.names(String::valueOf), STRINGS)
                .find(g, g.nodes()));
    }
}
