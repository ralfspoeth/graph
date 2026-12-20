package io.github.ralfspoeth.graph.dot;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.query.PathPattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class DotTest {

    private static final Graph<String, String> ORG = Graph.<String, String>directed()
            .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors")
            .immutable();

    @Test
    void theJavadocExample() {
        assertEquals("""
                digraph {
                  n0 [label="ann"];
                  n1 [label="bob"];
                  n2 [label="cid"];
                  n3 [label="dev"];
                  n0 -> n1 [label="manages"];
                  n1 -> n2 [label="manages"];
                  n2 -> n3 [label="mentors"];
                }
                """, Dot.of(ORG));
    }

    @Test
    void theMatchesOfAPattern() {
        assertEquals("""
                digraph {
                  n0 [label="ann"];
                  n1 [label="bob"];
                  n2 [label="cid"];
                  n0 -> n1 [label="manages"];
                  n1 -> n2 [label="manages"];
                }
                """, Dot.of(PathPattern.compile("-[manages]->+").matcher(ORG).subgraph("ann")));
    }

    @Test
    void undirectedGraphsHaveEachEdgeOnce() {
        var g = Graph.<String, Integer>undirected().link("a", "b", 1).link("b", "c", 2);
        assertEquals("""
                graph {
                  n0 [label="a"];
                  n1 [label="b"];
                  n2 [label="c"];
                  n0 -- n1 [label="1"];
                  n1 -- n2 [label="2"];
                }
                """, Dot.of(g));
    }

    @Test
    void edgesWithoutLabelsAndNodesWithoutEdges() {
        var g = Graph.<String, @Nullable Void>directed().link("a", "b").add("c");
        assertEquals("""
                digraph {
                  n0 [label="a"];
                  n1 [label="b"];
                  n2 [label="c"];
                  n0 -> n1;
                }
                """, Dot.of(g));
        assertEquals("digraph {\n}\n", Dot.of(Graph.directed()));
        assertEquals("graph {\n}\n", Dot.of(Graph.undirected()));
    }

    @Test
    void nodesWithTheSameTextStayApart() {
        record Item(String text) {
            @Override
            public String toString() {
                return "same";
            }
        }
        var g = Graph.<Item, String>directed().link(new Item("x"), new Item("y"), "to");
        assertEquals("""
                digraph {
                  n0 [label="same"];
                  n1 [label="same"];
                  n0 -> n1 [label="to"];
                }
                """, Dot.of(g));
    }

    @Test
    void textOfOnesOwn() {
        record Person(String name, int age) {}
        var ann = new Person("ann", 60);
        var bob = new Person("bob", 45);
        var g = Graph.<Person, Integer>directed().link(ann, bob, 3).link(bob, ann, 0);
        assertEquals("""
                digraph {
                  n0 [label="ann (60)"];
                  n1 [label="bob (45)"];
                  n0 -> n1 [label="3 years"];
                  n1 -> n0;
                }
                """, Dot.of(g, p -> p.name() + " (" + p.age() + ")", years -> years == 0 ? null : years + " years"));
    }

    @Test
    void quotesBackslashesAndLineBreaksAreEscaped() {
        assertEquals("\"say \\\"hi\\\"\"", Dot.quoted("say \"hi\""));
        assertEquals("\"a\\\\b\"", Dot.quoted("a\\b"));
        assertEquals("\"one\\ntwo\\nthree\\nfour\"", Dot.quoted("one\ntwo\r\nthree\rfour"));
        assertEquals("\"\"", Dot.quoted(""));
        var g = Graph.<String, String>directed().link("x\"y", "a\nb", "c\\d");
        assertEquals("""
                digraph {
                  n0 [label="x\\"y"];
                  n1 [label="a\\nb"];
                  n0 -> n1 [label="c\\\\d"];
                }
                """, Dot.of(g));
    }

    @Test
    void writeToAnAppendable() throws IOException {
        var out = new StringBuilder("// org\n");
        Dot.write(out, ORG, String::valueOf, l -> l);
        assertEquals("// org\n" + Dot.of(ORG), out.toString());
    }

    @Test
    void textMustNotBeNull() {
        assertThrows(NullPointerException.class, () -> Dot.of(ORG, _ -> null, l -> l));
    }
}
