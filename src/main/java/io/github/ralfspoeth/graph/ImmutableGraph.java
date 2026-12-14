package io.github.ralfspoeth.graph;

import java.util.Collection;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * An unmodifiable {@link Graph}.
 * Use the static factories, or build one with a {@link MutableGraph} and call
 * {@link MutableGraph#immutable()}.
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public final class ImmutableGraph<T, L> extends AbstractGraph<T, L> implements Graph<T, L> {

    private ImmutableGraph(boolean directed) {
        super(directed);
    }

    ImmutableGraph(Graph<T, L> source) {
        super(source);
    }

    static <T, L> ImmutableGraph<T, L> of(boolean directed, Collection<? extends T> nodes,
                                         Collection<? extends Graph.Edge<T, L>> edges) {
        var g = new ImmutableGraph<T, L>(directed);
        nodes.forEach(g::addNode);
        edges.forEach(g::addEdge);
        return g;
    }

    /**
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return an empty directed graph
     */
    public static <T, L> ImmutableGraph<T, L> empty() {
        return new ImmutableGraph<>(true);
    }

    /**
     * Creates a directed graph from nodes and edges.
     *
     * @param nodes the nodes
     * @param edges the edges; both ends must be contained in {@code nodes}
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return the graph
     * @throws IllegalArgumentException if an edge refers to an unknown node
     */
    public static <T, L> ImmutableGraph<T, L> directed(Collection<? extends T> nodes,
                                                      Collection<? extends Graph.Edge<T, L>> edges) {
        return of(true, nodes, edges);
    }

    /**
     * Creates an undirected graph from nodes and edges.
     *
     * @param nodes the nodes
     * @param edges the edges; both ends must be contained in {@code nodes}
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return the graph
     * @throws IllegalArgumentException if an edge refers to an unknown node
     */
    public static <T, L> ImmutableGraph<T, L> undirected(Collection<? extends T> nodes,
                                                        Collection<? extends Graph.Edge<T, L>> edges) {
        return of(false, nodes, edges);
    }

    /**
     * Creates an immutable copy of the given graph.
     *
     * @param graph the graph
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return the given graph if it is immutable already, a copy otherwise
     */
    public static <T, L> ImmutableGraph<T, L> copyOf(Graph<T, L> graph) {
        return graph.immutable();
    }

    /**
     * Creates a directed graph from nodes and their direct successors;
     * all edges are labeled {@code null}.
     * {@snippet :
     * var deps = ImmutableGraph.of(List.of("app", "lib", "core"), n -> switch (n) {
     *     case "app" -> List.of("lib", "core");
     *     case "lib" -> List.of("core");
     *     default -> List.of();
     * });
     * }
     *
     * @param nodes      the nodes
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param <T>        the type of the nodes
     * @return the graph
     * @throws IllegalArgumentException if a successor is not among {@code nodes}
     * @see MutableGraph#addAll(Collection, Function) MutableGraph.addAll for undirected graphs
     */
    public static <T> ImmutableGraph<T, Void> of(Collection<? extends T> nodes,
                                                 Function<? super T, ? extends Collection<? extends T>> successors) {
        return MutableGraph.<T, Void>directed().addAll(nodes, successors).immutable();
    }

    /**
     * Creates a directed graph from nodes and their direct successors,
     * labeling each edge by a function of its ends.
     * {@snippet :
     * record City(String name, double x, double y) {}
     * Map<City, List<City>> roads = loadRoads();
     * var g = ImmutableGraph.of(roads.keySet(), roads::get,
     *         (a, b) -> Math.hypot(a.x() - b.x(), a.y() - b.y()));
     * g.shortestPath(berlin, rome, distance -> distance, Weights.doubles());
     * }
     *
     * @param nodes      the nodes
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param label      the label of the edge between a node and one of its successors
     * @param <T>        the type of the nodes
     * @param <L>        the type of the edge labels
     * @return the graph
     * @throws IllegalArgumentException if a successor is not among {@code nodes}
     * @see MutableGraph#addAll(Collection, Function, BiFunction) MutableGraph.addAll for undirected graphs
     */
    public static <T, L> ImmutableGraph<T, L> of(Collection<? extends T> nodes,
                                                 Function<? super T, ? extends Collection<? extends T>> successors,
                                                 BiFunction<? super T, ? super T, ? extends L> label) {
        return MutableGraph.<T, L>directed().addAll(nodes, successors, label).immutable();
    }

    /**
     * Creates a directed graph of the given roots and every node reachable
     * from them through {@code successors}; all edges are labeled {@code null}.
     *
     * @param roots      the nodes to start from
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param <T>        the type of the nodes
     * @return the graph
     * @see MutableGraph#discover(Collection, Function, BiFunction)
     */
    public static <T> ImmutableGraph<T, Void> discover(Collection<? extends T> roots,
                                                       Function<? super T, ? extends Collection<? extends T>> successors) {
        return MutableGraph.<T, Void>directed().discover(roots, successors).immutable();
    }

    /**
     * Creates a directed graph of the given roots and every node reachable
     * from them through {@code successors}, labeling each edge by a function of its ends.
     *
     * @param roots      the nodes to start from
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param label      the label of the edge between a node and one of its successors
     * @param <T>        the type of the nodes
     * @param <L>        the type of the edge labels
     * @return the graph
     * @see MutableGraph#discover(Collection, Function, BiFunction)
     */
    public static <T, L> ImmutableGraph<T, L> discover(Collection<? extends T> roots,
                                                       Function<? super T, ? extends Collection<? extends T>> successors,
                                                       BiFunction<? super T, ? super T, ? extends L> label) {
        return MutableGraph.<T, L>directed().discover(roots, successors, label).immutable();
    }

    /**
     * @return a new mutable copy of this graph
     */
    @Override
    public MutableGraph<T, L> mutable() {
        return new MutableGraph<>(this);
    }

    /**
     * @return this graph
     */
    @Override
    public ImmutableGraph<T, L> immutable() {
        return this;
    }
}
