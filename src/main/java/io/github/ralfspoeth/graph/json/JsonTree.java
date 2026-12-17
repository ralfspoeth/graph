package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.MutableGraph;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * Converts the document of any JSON parser into a graph.
 *
 * <p>
 * The graph has one {@link JsonNode} per position in the document and an edge
 * from each object or array to each of its children, labeled with a {@link Step}:
 * the member name or the index. Nodes are compared by identity, so equal values
 * at different positions stay apart. Each node holds the parser's own node, so
 * the parser's API remains at hand.
 * </p>
 *
 * <p>
 * {@link #of(Object, Function, Function)} needs to know only how to get the
 * elements of an array and the members of an object, e.g.:
 * </p>
 * <table>
 * <caption>Successor functions for some parsers</caption>
 * <tr><th>Parser</th><th>{@code J}</th><th>{@code elements}</th><th>{@code members}</th></tr>
 * <tr><td>Greyson</td><td>{@code JsonValue}</td>
 * <td>{@code v -> v instanceof JsonArray a ? a.elements() : null}</td>
 * <td>{@code v -> v instanceof JsonObject o ? o.members().entrySet() : null}</td></tr>
 * <tr><td>Jackson</td><td>{@code JsonNode}</td>
 * <td>{@code n -> n.isArray() ? n : null}</td>
 * <td>{@code n -> n.isObject() ? n.properties() : null}</td></tr>
 * <tr><td>Gson</td><td>{@code JsonElement}</td>
 * <td>{@code e -> e.isJsonArray() ? e.getAsJsonArray() : null}</td>
 * <td>{@code e -> e.isJsonObject() ? e.getAsJsonObject().entrySet() : null}</td></tr>
 * <tr><td>Jakarta JSON-P</td><td>{@code JsonValue}</td>
 * <td>{@code v -> v instanceof JsonArray a ? a : null}</td>
 * <td>{@code v -> v instanceof JsonObject o ? o.entrySet() : null}</td></tr>
 * </table>
 *
 * <p>
 * Members and elements keep the order the parser gives them:
 * {@code successorsOf(node)} lists them in that order.
 * </p>
 *
 * <p>
 * The graph is all there is; it answers the usual questions about a document:
 * </p>
 * {@snippet :
 * MutableGraph<JsonNode<JsonValue>, Step> g = JsonTree.of(json, elements, members);
 * JsonNode<JsonValue> root = g.sources().iterator().next();           // the only source
 * g.predecessorsOf(node);                                              // the parent, and the step from it
 * g.shortestPath(root, node).orElseThrow().labels();                   // the steps from the root
 * g.sinks().stream().filter(n -> n instanceof JsonNode.Leaf<JsonValue>); // the leaves
 * }
 *
 * <p>
 * The graph is mutable so that it can be extended, e.g. by edges for references
 * within the document, before taking an immutable snapshot with
 * {@link MutableGraph#immutable()}.
 * </p>
 *
 */
public final class JsonTree {

    private JsonTree() {}

    /**
     * Converts a document of any JSON parser into a directed tree whose only
     * source is the node of {@code root}.
     * A value for which {@code elements} returns non-{@code null} is an array;
     * otherwise, one for which {@code members} returns non-{@code null} is an object;
     * otherwise it is a leaf. Each function is called at most once per value.
     * The document is traversed without recursion, so deep nesting is fine.
     *
     * @param root     the document
     * @param elements the elements of an array; {@code null} for anything else
     * @param members  the members of an object, name to value; {@code null} for anything else
     * @param <J>      the parser's node type
     * @return a new graph of the document
     */
    public static <J> MutableGraph<JsonNode<J>, Step> of(
            J root,
            Function<? super J, ? extends @Nullable Iterable<? extends J>> elements,
            Function<? super J, ? extends @Nullable Iterable<? extends Map.Entry<String, ? extends J>>> members) {
        requireNonNull(elements);
        requireNonNull(members);
        var g = Graph.<JsonNode<J>, Step>directed();
        var first = classify(root, elements, members);
        g.add(first.node());
        var stack = new ArrayDeque<Pending<J>>();
        stack.push(first);
        while (!stack.isEmpty()) {
            var p = stack.pop();
            if (p.elements() != null) {
                int i = 0;
                for (J element : p.elements()) {
                    var child = classify(element, elements, members);
                    g.link(p.node(), child.node(), new Step.Index(i++));
                    stack.push(child);
                }
            } else if (p.members() != null) {
                for (var member : p.members()) {
                    var child = classify(member.getValue(), elements, members);
                    g.link(p.node(), child.node(), new Step.Member(requireNonNull(member.getKey(), "member name")));
                    stack.push(child);
                }
            }
        }
        return g;
    }

    /** a node whose children are still to be added */
    private record Pending<J>(JsonNode<J> node,
                              @Nullable Iterable<? extends J> elements,
                              @Nullable Iterable<? extends Map.Entry<String, ? extends J>> members) {}

    private static <J> Pending<J> classify(
            J value,
            Function<? super J, ? extends @Nullable Iterable<? extends J>> elements,
            Function<? super J, ? extends @Nullable Iterable<? extends Map.Entry<String, ? extends J>>> members) {
        requireNonNull(value, "JSON value");
        var el = elements.apply(value);
        if (el != null) return new Pending<>(new JsonNode.ArrayNode<>(value), el, null);
        var mem = members.apply(value);
        if (mem != null) return new Pending<>(new JsonNode.ObjectNode<>(value), null, mem);
        return new Pending<>(new JsonNode.Leaf<>(value), null, null);
    }
}
