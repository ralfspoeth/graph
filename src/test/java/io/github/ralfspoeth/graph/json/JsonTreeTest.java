package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.MutableGraph;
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

/** JsonTree, and how the plain graph API answers the usual questions about a document */
class JsonTreeTest {

    // Greyson

    private static JsonValue parse(String json) {
        try {
            return Greyson.readValue(new StringReader(json)).orElseThrow();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static MutableGraph<JsonNode<JsonValue>, Step> graph(JsonValue json) {
        return JsonTree.of(json,
                v -> v instanceof JsonArray(List<JsonValue> elements) ? elements : null,
                v -> v instanceof JsonObject(Map<String, JsonValue> members) ? members.entrySet() : null);
    }

    // the usual questions, answered by the graph

    private static <J> JsonNode<J> root(Graph<JsonNode<J>, Step> g) {
        return g.source().orElseThrow();
    }

    private static <J> Optional<JsonNode<J>> at(Graph<JsonNode<J>, Step> g, Step... steps) {
        Optional<JsonNode<J>> node = Optional.of(root(g));
        for (var step : steps) {
            node = node.flatMap(n -> g.successorsOf(n).stream()
                    .filter(e -> e.label().equals(step)).map(Edge::to).findFirst());
        }
        return node;
    }

    private static <J> List<Step> stepsTo(Graph<JsonNode<J>, Step> g, JsonNode<J> node) {
        return g.shortestPath(root(g), node).orElseThrow().labels();
    }

    private static <J> List<J> leafValues(Graph<JsonNode<J>, Step> g) {
        return g.sinks().stream().filter(n -> n instanceof JsonNode.Leaf<J>).map(JsonNode::value).toList();
    }

    /** back to Greyson, from the structure only: leaves are taken from the graph, containers rebuilt */
    private static JsonValue toJson(Graph<JsonNode<JsonValue>, Step> g, JsonNode<JsonValue> node) {
        return switch (node) {
            case JsonNode.Leaf<JsonValue> leaf -> leaf.value();
            case JsonNode.ObjectNode<JsonValue> _ -> {
                var members = new HashMap<String, JsonValue>();
                for (var e : g.successorsOf(node)) {
                    members.put(((Member) e.label()).name(), toJson(g, e.to()));
                }
                yield new JsonObject(members);
            }
            case JsonNode.ArrayNode<JsonValue> _ ->
                    new JsonArray(g.successorsOf(node).stream().map(e -> toJson(g, e.to())).toList());
        };
    }

    private static final JsonValue PROJECT = parse("""
            {"name": "graph", "version": 1,
             "deps": [{"name": "basix", "version": 1}, {"name": "junit", "version": 6}]}
            """);

    @Test
    void structure() {
        var g = graph(PROJECT);
        assertEquals(10, g.size());
        assertEquals(9, g.edgeCount());
        assertEquals(1, g.sources().size());
        assertInstanceOf(JsonNode.ObjectNode.class, root(g));
        assertSame(PROJECT, root(g).value());
        assertFalse(g.hasCycles());
        assertEquals(4, g.layers().size(), "the depth of the document");
    }

    @Test
    void roundTrip() {
        for (var json : List.of(PROJECT, parse("[]"), parse("{}"), parse("42"), parse("null"),
                parse("[[1, [2, [3]]], {\"a\": {}, \"b\": [null, true]}]"))) {
            var g = graph(json);
            assertEquals(json, toJson(g, root(g)), json.json());
        }
    }

    @Test
    void equalValuesAreDifferentNodes() {
        var g = graph(PROJECT);
        var ones = g.sinks().stream().filter(n -> n.value().equals(Basic.of(1))).toList();
        assertEquals(2, ones.size());
        assertNotSame(ones.get(0), ones.get(1));
        assertEquals(Set.of(List.of(new Member("version")), List.of(new Member("deps"), new Index(0), new Member("version"))),
                Set.copyOf(ones.stream().map(n -> stepsTo(g, n)).toList()));
    }

    @Test
    void emptyContainersAreSinksButNotLeaves() {
        var g = graph(parse("{\"a\": [], \"b\": {}, \"c\": 0}"));
        assertEquals(3, g.sinks().size());
        assertEquals(List.of(Basic.of(0)), leafValues(g));
        assertInstanceOf(JsonNode.ArrayNode.class, at(g, new Member("a")).orElseThrow());
        assertInstanceOf(JsonNode.ObjectNode.class, at(g, new Member("b")).orElseThrow());
    }

    @Test
    void navigateDownAndUp() {
        var g = graph(PROJECT);
        var junit = at(g, new Member("deps"), new Index(1)).orElseThrow();
        assertEquals(parse("{\"name\": \"junit\", \"version\": 6}"), junit.value());
        assertEquals(Optional.empty(), at(g, new Member("deps"), new Index(2)));

        var version = at(g, new Member("deps"), new Index(1), new Member("version")).orElseThrow();
        var parent = g.predecessorsOf(version).iterator().next();
        assertEquals(new Member("version"), parent.label());
        assertSame(junit, parent.from());
        assertEquals(List.of(new Member("deps"), new Index(1), new Member("version")), stepsTo(g, version));
        assertTrue(g.predecessorsOf(root(g)).isEmpty());
    }

    @Test
    void elementsKeepTheirOrder() {
        var g = graph(parse("[\"c\", \"a\", \"b\"]"));
        var out = g.successorsOf(root(g));
        assertEquals(List.of(new Index(0), new Index(1), new Index(2)), out.stream().map(Edge::label).toList());
        assertEquals(List.of(new JsonString("c"), new JsonString("a"), new JsonString("b")),
                out.stream().map(e -> e.to().value()).toList());
    }

    @Test
    void theGraphCanBeExtended() {
        // e.g. a reference from one position to another, then an immutable snapshot
        var g = graph(PROJECT);
        var basix = at(g, new Member("deps"), new Index(0)).orElseThrow();
        var junit = at(g, new Member("deps"), new Index(1)).orElseThrow();
        var snapshot = g.link(junit, basix, new Member("$ref")).immutable();
        assertEquals(10, snapshot.edgeCount());
        assertEquals(1, snapshot.sources().size());
    }

    @Test
    void graphsCompareByIdentity() {
        // the price of identity: equal documents give unequal graphs
        assertNotEquals(graph(PROJECT), graph(PROJECT));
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
        var g = JsonTree.of(doc,
                o -> o instanceof List<?> l ? l : null,
                o -> o instanceof Map<?, ?> m
                        ? m.entrySet().stream().map(e -> Map.entry(e.getKey().toString(), e.getValue())).toList()
                        : null);
        assertEquals(6, g.size());
        assertEquals(2, leafValues(g).stream().filter("a"::equals).count());
        assertEquals("b", at(g, new Member("tags"), new Index(1)).orElseThrow().value());
    }

    @Test
    void deepNestingDoesNotOverflow() {
        // an array nested 100 000 levels deep, given as numbers: n's only element is n + 1
        int depth = 100_000;
        var g = JsonTree.of(0, n -> n < depth ? List.of(n + 1) : null, _ -> null);
        assertEquals(depth + 1, g.size());
        var deepest = g.sinks().iterator().next();
        assertEquals(depth, deepest.value());
        assertEquals(depth, stepsTo(g, deepest).size());
    }

    @Test
    void functionsAreCalledOncePerValue() {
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
