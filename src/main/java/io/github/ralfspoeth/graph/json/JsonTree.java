package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.ImmutableGraph;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

import static java.util.Objects.requireNonNull;

/**
 * A JSON document as a graph, built from the document of any JSON parser.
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
 * {@code graph().successorsOf(node)} lists them in that order.
 * </p>
 *
 * @param root  the node of the whole document
 * @param graph the structure: a directed tree whose only source is {@code root}
 * @param <J>   the parser's node type
 */
public record JsonTree<J>(JsonNode<J> root, ImmutableGraph<JsonNode<J>, Step> graph) {

    /**
     * Canonical constructor.
     *
     * @param root  the node of the whole document
     * @param graph the structure, which must contain {@code root}
     */
    public JsonTree {
        requireNonNull(root);
        if (!graph.contains(root)) {
            throw new IllegalArgumentException("root not in graph");
        }
    }

    /**
     * Converts a document of any JSON parser.
     * A node for which {@code elements} returns non-{@code null} is an array;
     * otherwise, one for which {@code members} returns non-{@code null} is an object;
     * otherwise it is a leaf. Each function is called at most once per node.
     * The document is traversed without recursion, so deep nesting is fine.
     *
     * @param root     the document
     * @param elements the elements of an array; {@code null} for anything else
     * @param members  the members of an object, name to value; {@code null} for anything else
     * @param <J>      the parser's node type
     * @return the tree
     */
    public static <J> JsonTree<J> of(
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
        return new JsonTree<>(first.node(), g.immutable());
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

    // navigation

    /**
     * One step down.
     *
     * @param node a node of this tree
     * @param step the step
     * @return the child reached by the step, or empty if there is none
     */
    public Optional<JsonNode<J>> child(JsonNode<J> node, Step step) {
        return graph.successorsOf(node).stream().filter(e -> e.label().equals(step)).map(Edge::to).findFirst();
    }

    /**
     * Several steps down from the root.
     *
     * @param steps the steps
     * @return the node reached, or empty if a step leads nowhere
     */
    public Optional<JsonNode<J>> at(Step... steps) {
        Optional<JsonNode<J>> node = Optional.of(root);
        for (var step : steps) node = node.flatMap(n -> child(n, step));
        return node;
    }

    /**
     * One step up.
     *
     * @param node a node of this tree
     * @return the edge from the parent, holding the parent and the step; empty for the root
     */
    public Optional<Edge<JsonNode<J>, Step>> parent(JsonNode<J> node) {
        return graph.predecessorsOf(node).stream().findFirst();
    }

    /**
     * The route from the root, found by walking up.
     *
     * @param node a node of this tree
     * @return the steps leading from the root to the node; empty for the root
     */
    public List<Step> stepsTo(JsonNode<J> node) {
        var steps = new ArrayDeque<Step>();
        for (var up = parent(node); up.isPresent(); up = parent(up.get().from())) {
            steps.addFirst(up.get().label());
        }
        return List.copyOf(steps);
    }

    /**
     * @param test the condition on the parser's node
     * @return the leaves whose value meets the condition
     */
    public List<JsonNode.Leaf<J>> leaves(Predicate<? super J> test) {
        var result = new ArrayList<JsonNode.Leaf<J>>();
        for (var n : graph.sinks()) {
            if (n instanceof JsonNode.Leaf<J> leaf && test.test(leaf.value())) result.add(leaf);
        }
        return List.copyOf(result);
    }
}
