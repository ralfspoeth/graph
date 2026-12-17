package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.ImmutableGraph;
import io.github.ralfspoeth.graph.MutableGraph;
import io.github.ralfspoeth.json.data.*;

import java.util.*;

/**
 * Example: a JSON document as a graph.
 *
 * <p>
 * The graph has one node per position in the document and an edge from each
 * object or array to each of its children, labeled with the member name or index.
 * Nodes are compared by identity, so equal values at different positions are
 * different nodes. Objects and arrays carry no data: their content is the edges
 * leaving them. Only leaves carry a {@link Basic} value.
 * </p>
 *
 * <p>
 * Greyson is used only to convert from and to {@link JsonValue}.
 * </p>
 *
 * @param root  the node of the whole document
 * @param graph the structure
 */
public record JsonDocument(JsonNode root, ImmutableGraph<JsonNode, JsonDocument.L> graph) {

    /** The step from a container to one of its children. */
    public sealed interface L {
        record Member(String name) implements L {}

        record Index(int i) implements L {}
    }

    /**
     * A position in a document, compared by identity.
     * These are final classes rather than records, which would compare by value.
     */
    public sealed interface JsonNode {
        final class ObjectNode implements JsonNode {
            @Override
            public String toString() {
                return "{}";
            }
        }

        final class ArrayNode implements JsonNode {
            @Override
            public String toString() {
                return "[]";
            }
        }

        final class Leaf implements JsonNode {
            private final Basic<?> value;

            Leaf(Basic<?> value) {
                this.value = value;
            }

            public Basic<?> value() {
                return value;
            }

            @Override
            public String toString() {
                return value.json();
            }
        }
    }

    // from and to JsonValue

    public static JsonDocument of(JsonValue value) {
        var g = Graph.<JsonNode, L>directed();
        var root = add(g, value);
        return new JsonDocument(root, g.immutable());
    }

    private static JsonNode add(MutableGraph<JsonNode, L> g, JsonValue value) {
        JsonNode node = switch (value) {
            case JsonObject _ -> new JsonNode.ObjectNode();
            case JsonArray _ -> new JsonNode.ArrayNode();
            case Basic<?> b -> new JsonNode.Leaf(b);
        };
        g.add(node);
        switch (value) {
            case JsonObject o -> o.members().forEach((name, v) -> g.link(node, add(g, v), new L.Member(name)));
            case JsonArray a -> {
                for (int i = 0; i < a.size(); i++) g.link(node, add(g, a.elements().get(i)), new L.Index(i));
            }
            case Basic<?> _ -> { }
        }
        return node;
    }

    public JsonValue toJson() {
        return toJson(root);
    }

    public JsonValue toJson(JsonNode node) {
        return switch (node) {
            case JsonNode.Leaf leaf -> leaf.value();
            case JsonNode.ObjectNode _ -> {
                var members = new HashMap<String, JsonValue>();
                for (var e : graph.successorsOf(node)) {
                    if (e.label() instanceof L.Member(var name)) members.put(name, toJson(e.to()));
                }
                yield new JsonObject(members);
            }
            case JsonNode.ArrayNode _ -> {
                var elements = new ArrayList<>(graph.successorsOf(node));
                elements.sort(Comparator.comparingInt(e -> ((L.Index) e.label()).i()));
                yield new JsonArray(elements.stream().map(e -> toJson(e.to())).toList());
            }
        };
    }

    // navigation, both ways

    /** one step down */
    public Optional<JsonNode> child(JsonNode node, L step) {
        return graph.successorsOf(node).stream().filter(e -> e.label().equals(step)).map(Edge::to).findFirst();
    }

    /** several steps down from the root */
    public Optional<JsonNode> at(L... steps) {
        var node = Optional.of(root);
        for (var step : steps) node = node.flatMap(n -> child(n, step));
        return node;
    }

    /** the parent and the step from it; empty for the root */
    public Optional<Edge<JsonNode, L>> parent(JsonNode node) {
        return graph.predecessorsOf(node).stream().findFirst();
    }

    /** the steps from the root, found by walking up */
    public List<L> stepsTo(JsonNode node) {
        var steps = new ArrayDeque<L>();
        for (var up = parent(node); up.isPresent(); up = parent(up.get().from())) {
            steps.addFirst(up.get().label());
        }
        return List.copyOf(steps);
    }

    /** all leaves holding the given value */
    public List<JsonNode.Leaf> find(Basic<?> value) {
        return graph.sinks().stream()
                .filter(n -> n instanceof JsonNode.Leaf l && l.value().equals(value))
                .map(JsonNode.Leaf.class::cast)
                .toList();
    }
}
