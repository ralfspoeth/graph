package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Traversal;
import io.github.ralfspoeth.graph.json.JsonDocument.JsonNode;
import io.github.ralfspoeth.graph.json.JsonDocument.L.Index;
import io.github.ralfspoeth.graph.json.JsonDocument.L.Member;
import io.github.ralfspoeth.json.Greyson;
import io.github.ralfspoeth.json.data.Basic;
import io.github.ralfspoeth.json.data.JsonValue;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class JsonDocumentTest {

    private static JsonValue parse(String json) {
        try {
            return Greyson.readValue(new StringReader(json)).orElseThrow();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    private static final JsonValue PROJECT = parse("""
            {"name": "graph", "version": 1,
             "deps": [{"name": "basix", "version": 1}, {"name": "junit", "version": 6}]}
            """);

    @Test
    void structure() {
        var doc = JsonDocument.of(PROJECT);
        assertEquals(10, doc.graph().size());
        assertEquals(9, doc.graph().edgeCount());
        assertEquals(Set.of(doc.root()), doc.graph().sources());
        assertEquals(6, doc.graph().sinks().size());
        assertFalse(doc.graph().hasCycles());
        assertEquals(4, doc.graph().layers().size(), "the depth of the document");
    }

    @Test
    void roundTrip() {
        for (var json : List.of(PROJECT, parse("[]"), parse("{}"), parse("42"), parse("[[1, [2, [3]]], {\"a\": {}}]"))) {
            assertEquals(json, JsonDocument.of(json).toJson(), json.json());
        }
    }

    @Test
    void equalValuesAreDifferentNodes() {
        var doc = JsonDocument.of(PROJECT);
        var ones = doc.find(Basic.of(1));
        assertEquals(2, ones.size());
        assertEquals(Set.of(List.of(new Member("version")), List.of(new Member("deps"), new Index(0), new Member("version"))),
                Set.copyOf(ones.stream().map(doc::stepsTo).toList()));
    }

    @Test
    void navigateDown() {
        var doc = JsonDocument.of(PROJECT);
        var junit = doc.at(new Member("deps"), new Index(1)).orElseThrow();
        assertInstanceOf(JsonNode.ObjectNode.class, junit);
        assertEquals(parse("{\"name\": \"junit\", \"version\": 6}"), doc.toJson(junit));
        assertEquals(Optional.empty(), doc.at(new Member("deps"), new Index(2)));
        assertEquals(Optional.empty(), doc.at(new Member("name"), new Member("x")));
        assertSame(doc.root(), doc.at().orElseThrow());
    }

    @Test
    void navigateUp() {
        var doc = JsonDocument.of(PROJECT);
        var version = doc.at(new Member("deps"), new Index(1), new Member("version")).orElseThrow();
        var parent = doc.parent(version).orElseThrow();
        assertEquals(new Member("version"), parent.label());
        assertSame(doc.at(new Member("deps"), new Index(1)).orElseThrow(), parent.from());
        assertEquals(List.of(new Member("deps"), new Index(1), new Member("version")), doc.stepsTo(version));
        assertEquals(Optional.empty(), doc.parent(doc.root()));
        assertEquals(List.of(), doc.stepsTo(doc.root()));
    }

    @Test
    void graphsCompareByIdentity() {
        // the price of identity: equal documents give unequal graphs; compare their JSON instead
        var a = JsonDocument.of(PROJECT);
        var b = JsonDocument.of(PROJECT);
        assertNotEquals(a.graph(), b.graph());
        assertEquals(a.toJson(), b.toJson());
    }

    @Test
    void traverseWithoutBuildingAGraph() {
        // JsonValues compare by value, so only a tree traversal visits both 1s
        var tree = Traversal.ofTree((JsonValue v) -> v.children().toList());
        assertEquals(10, tree.depthFirstPreOrder(PROJECT).count());
        assertEquals(2, tree.breadthFirst(PROJECT).filter(Basic.of(1)::equals).count());
        assertEquals(9, Traversal.of((JsonValue v) -> v.children().toList()).breadthFirst(PROJECT).count());
    }
}
