package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Traversal;
import io.github.ralfspoeth.graph.json.Step.Index;
import io.github.ralfspoeth.graph.json.Step.Member;
import io.github.ralfspoeth.json.Greyson;
import io.github.ralfspoeth.json.data.*;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class JsonTreeTest {

    // Greyson

    private static JsonValue parse(String json) {
        try {
            return Greyson.readValue(new StringReader(json)).orElseThrow();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static JsonTree<JsonValue> tree(JsonValue json) {
        return JsonTree.of(json,
                v -> v instanceof JsonArray(List<JsonValue> elements) ? elements : null,
                v -> v instanceof JsonObject(Map<String, JsonValue> members) ? members.entrySet() : null);
    }

    /** back to Greyson, from the structure only: leaves are taken from the tree, containers rebuilt */
    private static JsonValue toJson(JsonTree<JsonValue> tree, JsonNode<JsonValue> node) {
        return switch (node) {
            case JsonNode.Leaf<JsonValue> leaf -> leaf.value();
            case JsonNode.ObjectNode<JsonValue> _ -> {
                var members = new HashMap<String, JsonValue>();
                for (var e : tree.graph().successorsOf(node)) {
                    members.put(((Member) e.label()).name(), toJson(tree, e.to()));
                }
                yield new JsonObject(members);
            }
            case JsonNode.ArrayNode<JsonValue> _ -> new JsonArray(
                    tree.graph().successorsOf(node).stream().map(e -> toJson(tree, e.to())).toList());
        };
    }

    private static final JsonValue PROJECT = parse("""
            {"name": "graph", "version": 1,
             "deps": [{"name": "basix", "version": 1}, {"name": "junit", "version": 6}]}
            """);

    @Test
    void structure() {
        var t = tree(PROJECT);
        assertEquals(10, t.graph().size());
        assertEquals(9, t.graph().edgeCount());
        assertEquals(Set.of(t.root()), t.graph().sources());
        assertInstanceOf(JsonNode.ObjectNode.class, t.root());
        assertSame(PROJECT, t.root().value());
        assertFalse(t.graph().hasCycles());
        assertEquals(4, t.graph().layers().size(), "the depth of the document");
    }

    @Test
    void roundTrip() {
        for (var json : List.of(PROJECT, parse("[]"), parse("{}"), parse("42"), parse("null"),
                parse("[[1, [2, [3]]], {\"a\": {}, \"b\": [null, true]}]"))) {
            var t = tree(json);
            assertEquals(json, toJson(t, t.root()), json.json());
        }
    }

    @Test
    void equalValuesAreDifferentNodes() {
        var t = tree(PROJECT);
        var ones = t.leaves(Basic.of(1)::equals);
        assertEquals(2, ones.size());
        assertNotSame(ones.get(0), ones.get(1));
        assertEquals(Set.of(List.of(new Member("version")), List.of(new Member("deps"), new Index(0), new Member("version"))),
                Set.copyOf(ones.stream().map(t::stepsTo).toList()));
    }

    @Test
    void emptyContainersAreNotLeaves() {
        var t = tree(parse("{\"a\": [], \"b\": {}, \"c\": 0}"));
        assertEquals(3, t.graph().sinks().size());
        assertEquals(1, t.leaves(_ -> true).size());
        assertInstanceOf(JsonNode.ArrayNode.class, t.at(new Member("a")).orElseThrow());
        assertInstanceOf(JsonNode.ObjectNode.class, t.at(new Member("b")).orElseThrow());
    }

    @Test
    void navigateDown() {
        var t = tree(PROJECT);
        var junit = t.at(new Member("deps"), new Index(1)).orElseThrow();
        assertEquals(parse("{\"name\": \"junit\", \"version\": 6}"), junit.value());
        assertEquals(Optional.empty(), t.at(new Member("deps"), new Index(2)));
        assertEquals(Optional.empty(), t.at(new Member("name"), new Member("x")));
        assertSame(t.root(), t.at().orElseThrow());
    }

    @Test
    void navigateUp() {
        var t = tree(PROJECT);
        var version = t.at(new Member("deps"), new Index(1), new Member("version")).orElseThrow();
        var parent = t.parent(version).orElseThrow();
        assertEquals(new Member("version"), parent.label());
        assertSame(t.at(new Member("deps"), new Index(1)).orElseThrow(), parent.from());
        assertEquals(List.of(new Member("deps"), new Index(1), new Member("version")), t.stepsTo(version));
        assertEquals(Optional.empty(), t.parent(t.root()));
        assertEquals(List.of(), t.stepsTo(t.root()));
    }

    @Test
    void elementsKeepTheirOrder() {
        var t = tree(parse("[\"c\", \"a\", \"b\"]"));
        assertEquals(List.of(new Index(0), new Index(1), new Index(2)),
                t.graph().successorsOf(t.root()).stream().map(Graph.Edge::label).toList());
        assertEquals(List.of(new JsonString("c"), new JsonString("a"), new JsonString("b")),
                t.graph().successorsOf(t.root()).stream().map(e -> e.to().value()).toList());
    }

    @Test
    void graphsCompareByIdentity() {
        // the price of identity: equal documents give unequal graphs
        assertNotEquals(tree(PROJECT).graph(), tree(PROJECT).graph());
    }

    @Test
    void traversalWithoutAGraph() {
        // for comparison: JsonValues compare by value, so only a tree traversal visits both 1s
        var walk = Traversal.ofTree((JsonValue v) -> v.children().toList());
        assertEquals(10, walk.depthFirstPreOrder(PROJECT).count());
        assertEquals(2, walk.breadthFirst(PROJECT).filter(Basic.of(1)::equals).count());
        assertEquals(9, Traversal.of((JsonValue v) -> v.children().toList()).breadthFirst(PROJECT).count());
    }

    // another "parser": plain Java maps and lists

    @Test
    void plainJavaCollections() {
        Object doc = Map.of("tags", List.of("a", "b", "a"), "size", 3);
        var t = JsonTree.of(doc,
                o -> o instanceof List<?> l ? l : null,
                o -> o instanceof Map<?, ?> m
                        ? m.entrySet().stream().map(e -> Map.entry(e.getKey().toString(), e.getValue())).toList()
                        : null);
        assertEquals(6, t.graph().size());
        assertEquals(2, t.leaves("a"::equals).size());
        assertEquals("b", t.at(new Member("tags"), new Index(1)).orElseThrow().value());
    }

    @Test
    void deepNestingDoesNotOverflow() {
        // an array nested 100 000 levels deep, given as numbers: n's only element is n + 1
        int depth = 100_000;
        var t = JsonTree.of(0, n -> n < depth ? List.of(n + 1) : null, _ -> null);
        assertEquals(depth + 1, t.graph().size());
        var deepest = t.leaves(n -> n == depth).getFirst();
        assertEquals(depth, t.stepsTo(deepest).size());
    }

    @Test
    void functionsAreCalledOncePerNode() {
        var calls = new ArrayList<JsonValue>();
        JsonTree.of(PROJECT,
                v -> {
                    calls.add(v);
                    return v instanceof JsonArray(List<JsonValue> elements) ? elements : null;
                },
                v -> v instanceof JsonObject(Map<String, JsonValue> members) ? members.entrySet() : null);
        assertEquals(10, calls.size());
    }
}
