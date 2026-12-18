package io.github.ralfspoeth.graph;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * A graph whose nodes are of type {@code T} and whose edges carry
 * labels of type {@code L}.
 *
 * <p>
 * A graph is either {@link #isDirected() directed} or undirected; this is
 * fixed when the graph is created.
 * In an undirected graph an edge connects its two ends in both directions:
 * it is reported once by {@link #edges()}, but appears among the
 * {@link #successorsOf(Object) successors} and the
 * {@link #predecessorsOf(Object) predecessors} of both ends, oriented
 * away from respectively towards the node asked for.
 * </p>
 *
 * <p>
 * Nodes are identified by {@link Object#equals(Object) equality}; a graph
 * never contains two equal nodes, and never contains {@code null}.
 * Labels may be of any type, and may be {@code null} where the label type admits it,
 * e.g. in a {@code Graph<T, @Nullable Void>} without labels.
 * Two nodes may be connected by several edges as long as their labels differ.
 * Weights are not a separate property of an edge; weighted algorithms
 * read them from the labels, see {@link Weights}.
 * </p>
 *
 * <p>
 * Methods taking a node argument throw an {@link IllegalArgumentException}
 * when the node is not contained in the graph, and a {@link NullPointerException}
 * when it is {@code null}.
 * All collections returned are unmodifiable snapshots.
 * </p>
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public sealed interface Graph<T, L extends @Nullable Object> permits AbstractGraph {

    /**
     * A labeled edge.
     * In an undirected graph, the edges {@code (a, b, l)} and {@code (b, a, l)}
     * denote the same connection.
     *
     * @param from  the start node
     * @param to    the end node
     * @param label the label, may be {@code null}
     * @param <T>   the type of the nodes
     * @param <L>   the type of the label
     */
    record Edge<T, L extends @Nullable Object>(T from, T to, L label) {
        /**
         * Canonical constructor; the nodes must not be {@code null}.
         *
         * @param from  the start node
         * @param to    the end node
         * @param label the label, may be {@code null}
         */
        public Edge {
            requireNonNull(from, "from");
            requireNonNull(to, "to");
        }

        /**
         * @return {@code true} if this edge starts and ends at the same node
         */
        public boolean isLoop() {
            return from.equals(to);
        }

        /**
         * @return the edge with the same label in the opposite direction
         */
        public Edge<T, L> reversed() {
            return new Edge<>(to, from, label);
        }
    }

    /**
     * Starts a directed graph: returns a new, empty {@link MutableGraph}, which
     * {@link MutableGraph#immutable()} turns into an {@link ImmutableGraph} once built.
     * {@snippet :
     * Map<String, List<String>> deps = Map.of("app", List.of("lib", "core"), "lib", List.of("core"));
     * ImmutableGraph<String, Void> g = Graph.<String, Void>directed()
     *         .addAll(List.of("app", "lib", "core"), deps::get)
     *         .immutable();
     * }
     *
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return a new, empty, directed mutable graph
     */
    static <T, L> MutableGraph<T, L> directed() {
        return new MutableGraph<>(true);
    }

    /**
     * Starts an undirected graph: returns a new, empty {@link MutableGraph}, see {@link #directed()}.
     *
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return a new, empty, undirected mutable graph
     */
    static <T, L> MutableGraph<T, L> undirected() {
        return new MutableGraph<>(false);
    }

    /**
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return an empty, directed, immutable graph
     */
    static <T, L> ImmutableGraph<T, L> empty() {
        return new ImmutableGraph<>(true);
    }

    /**
     * @return {@code true} if the graph is directed, {@code false} if undirected
     */
    boolean isDirected();

    /**
     * @return this graph if it is a {@link MutableGraph}, a mutable copy otherwise
     */
    MutableGraph<T, L> mutable();

    /**
     * @return this graph if it is an {@link ImmutableGraph}, an immutable snapshot otherwise
     */
    ImmutableGraph<T, L> immutable();

    /**
     * @return all nodes of the graph
     */
    Set<T> nodes();

    /**
     * @return all edges of the graph; each undirected edge appears once,
     * in the orientation it was added with
     */
    Set<Edge<T, L>> edges();

    /**
     * @param node a node, or {@code null}
     * @return {@code true} if the node is part of the graph; {@code false} for {@code null}
     */
    boolean contains(@Nullable T node);

    /**
     * @param from  the start node
     * @param to    the end node
     * @param label the label
     * @return {@code true} if the graph contains the edge; in an undirected
     * graph, in either orientation
     */
    boolean containsEdge(T from, T to, L label);

    /**
     * The edges from one node to another, whatever their label; in an undirected
     * graph, the edges between the two nodes, each oriented from {@code from}
     * to {@code to}.
     * {@snippet :
     * var g = Graph.<String, Integer>directed().link("a", "b", 1).link("a", "b", 2).link("b", "a", 3);
     * g.edgesBetween("a", "b");  // [Edge[from=a, to=b, label=1], Edge[from=a, to=b, label=2]]
     * }
     *
     * @param from the start node
     * @param to   the end node
     * @return the edges, in the order they were added; empty if there are none
     * or if either node is not part of the graph
     */
    Set<Edge<T, L>> edgesBetween(T from, T to);

    /**
     * Whether there is an edge from one node to another, whatever its label;
     * in an undirected graph, whether there is an edge between the two nodes.
     *
     * @param from the start node
     * @param to   the end node
     * @return {@code true} if {@link #edgesBetween(Object, Object)} is not empty
     */
    boolean isLinked(T from, T to);

    /**
     * @return the number of nodes
     */
    int size();

    /**
     * @return the number of edges, each undirected edge counted once
     */
    int edgeCount();

    /**
     * @return {@code true} if the graph has no nodes
     */
    default boolean isEmpty() {
        return size() == 0;
    }

    /**
     * @param from a node of the graph
     * @return the edges leaving {@code from}; in an undirected graph,
     * all edges incident to {@code from}, oriented away from it
     */
    Set<Edge<T, L>> successorsOf(T from);

    /**
     * @param to a node of the graph
     * @return the edges arriving at {@code to}; in an undirected graph,
     * all edges incident to {@code to}, oriented towards it
     */
    Set<Edge<T, L>> predecessorsOf(T to);

    /**
     * @return the nodes without incoming edges; in an undirected graph, the isolated nodes
     */
    Set<T> sources();

    /**
     * @return the nodes without outgoing edges; in an undirected graph, the isolated nodes
     */
    Set<T> sinks();

    /**
     * The only source, if there is exactly one: the root of a tree, for example.
     * Note that a single source need not reach all nodes: in {@code a -> b} plus a
     * separate cycle {@code c <-> d}, {@code a} is the only source, yet reaches
     * neither {@code c} nor {@code d}.
     *
     * @return the only node without incoming edges, or empty if there are none or several
     */
    Optional<T> source();

    /**
     * The only sink, if there is exactly one. As with {@link #source()}, a single
     * sink need not be reachable from all nodes.
     *
     * @return the only node without outgoing edges, or empty if there are none or several
     */
    Optional<T> sink();

    /**
     * @param node a node of the graph
     * @return all nodes reachable from {@code node}, including {@code node} itself
     */
    Set<T> reachableFrom(T node);

    /**
     * @param node a node of the graph
     * @return all nodes from which {@code node} is reachable, including {@code node} itself
     */
    Set<T> reaching(T node);

    /**
     * Lazy traversals of this graph along its edges; in an undirected graph,
     * along its edges in both directions. Each node is visited once.
     * {@snippet :
     * graph.traversal().depthFirstPostOrder(start).forEach(this::build);  // dependencies first
     * }
     * The graph should not change while a traversal is under way; a start node
     * which is not part of the graph raises an {@link IllegalArgumentException}
     * when the traversal reaches it.
     *
     * @return the traversal
     * @see Traversal
     */
    default Traversal<T> traversal() {
        return Traversal.of(n -> successorsOf(n).stream().map(Edge::to).toList());
    }

    /**
     * Finds the nodes at which a route matching a {@link PathPattern} ends,
     * starting from the given node; the labels in the pattern are compared with
     * {@link String#valueOf(Object)} of the edge labels, see {@link LabelSyntax#names},
     * which suits labels such as strings and enums. For other labels, or to reuse
     * a pattern, compile one with {@link PathPattern#compile}.
     * {@snippet :
     * var org = Graph.<String, String>directed()
     *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");
     * org.find("ann", "-[manages]->+");               // [bob, cid]: everyone ann manages, directly or not
     * org.find("dev", "<-[mentors]- <-[manages]-*");  // [cid, bob, ann]: dev's mentor and their managers
     * }
     *
     * @param start   the start node
     * @param pattern the pattern
     * @return the end nodes, nearer ones first
     * @throws java.util.regex.PatternSyntaxException if the pattern is malformed
     * @throws IllegalArgumentException if the start node is not part of the graph,
     *                                  or the pattern has placeholders
     */
    default Set<T> find(T start, String pattern) {
        return PathPattern.compile(pattern, LabelSyntax.<L>names(String::valueOf)).find(this, start);
    }

    /**
     * Finds the nodes at which a route matching a {@link PathPattern} ends,
     * starting from any of the given nodes; see {@link #find(Object, String)}.
     *
     * @param starts  the start nodes
     * @param pattern the pattern
     * @return the end nodes, nearer ones first
     * @throws java.util.regex.PatternSyntaxException if the pattern is malformed
     * @throws IllegalArgumentException if a start node is not part of the graph,
     *                                  or the pattern has placeholders
     */
    default Set<T> find(Iterable<? extends T> starts, String pattern) {
        return PathPattern.compile(pattern, LabelSyntax.<L>names(String::valueOf)).find(this, starts);
    }

    /**
     * The transpose of this graph: the same nodes, with every edge reversed and
     * its label kept. Sources become sinks and vice versa, and a node reachable
     * from another one in this graph reaches it in the transpose.
     * An undirected graph is its own transpose.
     * {@snippet :
     * var deps = Graph.<String, Void>directed().link("app", "lib").link("lib", "core");
     * deps.transpose().reachableFrom("core");  // [core, lib, app]: everything that depends on core
     * }
     *
     * @return the transpose, as an immutable snapshot
     */
    ImmutableGraph<T, L> transpose();

    /**
     * The transitive closure of this graph: the same nodes, with an unlabeled
     * edge from {@code u} to {@code v} if and only if a sequence of one or more
     * edges leads from {@code u} to {@code v}. Thus a node has an edge to itself
     * if and only if it lies on a cycle; in an undirected graph, where every edge
     * can be walked there and back, that is any node with an edge. Each connected
     * component of an undirected graph becomes a complete graph.
     * {@snippet :
     * var deps = Graph.<String, Void>directed().link("app", "lib").link("lib", "core");
     * deps.transitiveClosure().isLinked("app", "core");  // true: app depends on core indirectly
     * }
     *
     * @return the transitive closure, as an immutable snapshot; directed if
     * and only if this graph is
     */
    ImmutableGraph<T, @Nullable Void> transitiveClosure();

    /**
     * The subgraph induced by the given nodes, i.e. containing these nodes
     * and all edges between them. It is directed if and only if this graph is.
     *
     * @param nodes nodes of the graph
     * @return the induced subgraph
     */
    ImmutableGraph<T, L> subgraph(Collection<? extends T> nodes);

    /**
     * @param node a node of the graph
     * @return the subgraph induced by {@link #reachableFrom(Object)}
     */
    default ImmutableGraph<T, L> subgraphFrom(T node) {
        return subgraph(reachableFrom(node));
    }

    /**
     * @param node a node of the graph
     * @return the subgraph induced by {@link #reaching(Object)}
     */
    default ImmutableGraph<T, L> subgraphTo(T node) {
        return subgraph(reaching(node));
    }

    /**
     * Splits the graph into its connected components, ignoring the direction of edges.
     *
     * @return the components; empty if the graph is empty
     */
    List<ImmutableGraph<T, L>> subgraphs();

    /**
     * Tests for cycles.
     * In a directed graph, a cycle is a directed closed walk, self loops included.
     * In an undirected graph, a cycle is a closed walk which does not use any
     * edge twice; self loops and two edges with different labels between the
     * same nodes count as cycles.
     *
     * @return {@code true} if the graph contains a cycle
     */
    boolean hasCycles();

    /**
     * A topological ordering of the nodes: for each edge, its start node
     * precedes its end node.
     *
     * @return the nodes in topological order
     * @throws IllegalStateException         if the graph has cycles
     * @throws UnsupportedOperationException if the graph is undirected
     */
    List<T> topologicalOrder();

    /**
     * Splits the nodes into layers, in order: the first layer holds the sources,
     * and each following layer holds the nodes whose predecessors all lie in
     * earlier layers. Each node is in the layer right after its latest predecessor,
     * so it sits as early as its dependencies allow.
     * The nodes within a layer are not connected to each other, so they can be
     * processed in any order or in parallel.
     *
     * <p>
     * This yields the same rounds as repeatedly taking and removing all sources
     * of a mutable copy, but without changing the graph, and in time linear in
     * the number of nodes and edges:
     * </p>
     * {@snippet :
     * for (var layer : graph.layers()) {
     *     layer.parallelStream().forEach(this::build);
     * }
     * }
     *
     * @return the layers, each non-empty; empty if the graph is empty
     * @throws IllegalStateException         if the graph has cycles
     * @throws UnsupportedOperationException if the graph is undirected
     */
    List<Set<T>> layers();

    /**
     * All paths from {@code from} to {@code to} that visit no node twice.
     * If both nodes are equal, the result contains the empty path only.
     *
     * @param from the start node
     * @param to   the end node
     * @return all simple paths, fewest edges first
     */
    List<Path<T, L>> paths(T from, T to);

    /**
     * A path with the fewest edges from {@code from} to {@code to}.
     *
     * @param from the start node
     * @param to   the end node
     * @return the path, or empty if {@code to} cannot be reached from {@code from}
     */
    Optional<Path<T, L>> shortestPath(T from, T to);

    /**
     * A path of minimal weight from {@code from} to {@code to} (Dijkstra's algorithm).
     *
     * @param from    the start node
     * @param to      the end node
     * @param weight  the weight of an edge, computed from its label
     * @param weights how weights add up and compare
     * @param <W>     the type of the weights
     * @return the path, or empty if {@code to} cannot be reached from {@code from}
     * @throws IllegalArgumentException if an edge with a negative weight is encountered
     */
    <W> Optional<Path<T, L>> shortestPath(T from, T to, Function<? super L, ? extends W> weight, Weights<W> weights);
}
