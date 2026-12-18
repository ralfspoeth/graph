/**
 * Directed and undirected graphs with labeled edges.
 *
 * <ul>
 * <li>{@link io.github.ralfspoeth.graph.Graph} is the read-only API and the entry point:
 * {@link io.github.ralfspoeth.graph.Graph#directed()} and
 * {@link io.github.ralfspoeth.graph.Graph#undirected()} start a
 * {@link io.github.ralfspoeth.graph.MutableGraph}, which builds an
 * {@link io.github.ralfspoeth.graph.ImmutableGraph} with
 * {@link io.github.ralfspoeth.graph.MutableGraph#immutable()}.</li>
 * <li>{@link io.github.ralfspoeth.graph.Path} is a path through a graph, as found by
 * {@link io.github.ralfspoeth.graph.Graph#paths(Object, Object)} and the shortest-path methods.</li>
 * <li>{@link io.github.ralfspoeth.graph.Weights} describes how weights of any type, read from
 * the edge labels, add up and compare.</li>
 * <li>{@link io.github.ralfspoeth.graph.Traversal} walks any structure given by a successor
 * function, lazily, without building a graph.</li>
 * <li>{@link io.github.ralfspoeth.graph.PathPattern} is a compiled pattern of routes through a
 * graph, a regular expression over edges such as {@code -[manages]->+}; see also
 * {@link io.github.ralfspoeth.graph.Graph#find(Object, String)}.</li>
 * </ul>
 *
 * <h2>Example: a JSON document as a graph</h2>
 *
 * <p>
 * {@link io.github.ralfspoeth.graph.MutableGraph#unfold unfold} grows a graph from a root and
 * a function returning each node's outgoing edges, label and successor together. That is all it
 * takes to turn a JSON document into a tree with one node per position and edges labeled by
 * member name or index; here with the Greyson parser:
 * </p>
 * {@snippet :
 * sealed interface Step {
 *     record Member(String name) implements Step {}
 *     record Index(int i) implements Step {}
 * }
 *
 * // a class, not a record: nodes compare by identity,
 * // so equal values at different positions stay apart
 * final class Node {
 *     final JsonValue value;
 *     Node(JsonValue value) { this.value = value; }
 * }
 *
 * var g = Graph.<Node, Step>directed().unfold(List.of(new Node(json)), n -> switch (n.value) {
 *     case JsonArray a -> IntStream.range(0, a.elements().size())
 *             .mapToObj(i -> Map.entry((Step) new Step.Index(i), new Node(a.elements().get(i))))
 *             .toList();
 *     case JsonObject o -> o.members().entrySet().stream()
 *             .map(m -> Map.entry((Step) new Step.Member(m.getKey()), new Node(m.getValue())))
 *             .toList();
 *     default -> null; // a leaf
 * });
 * }
 *
 * <p>The graph then answers the usual questions about the document:</p>
 * {@snippet :
 * var root = g.source().orElseThrow();                // the only source
 * g.successorsOf(node);                               // the members or elements, in document order
 * g.predecessorsOf(node);                             // the parent, and the step from it
 * g.shortestPath(root, node).orElseThrow().labels();  // the steps from the root, e.g. [Member[name=a], Index[i=1]]
 * g.sinks();                                          // the leaves and empty containers
 * }
 *
 * <p>
 * The tests of this library contain a version for any parser, {@code JsonTree}, given just
 * how to get an array's elements and an object's members.
 * </p>
 */
package io.github.ralfspoeth.graph;
