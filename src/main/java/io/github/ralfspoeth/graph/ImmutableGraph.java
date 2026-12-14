package io.github.ralfspoeth.graph;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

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
     * Creates a directed graph from nodes and a function yielding, for each node,
     * its successors keyed by the label of the connecting edge.
     *
     * @param elements   the nodes
     * @param successors label-to-successor map for each node; may return {@code null}
     *                   for nodes without successors
     * @param <T>        the type of the nodes
     * @param <L>        the type of the edge labels
     * @return the graph
     * @throws IllegalArgumentException if a successor is not contained in {@code elements}
     */
    public static <T, L> ImmutableGraph<T, L> usingLabelMap(
            Collection<T> elements, Function<? super T, ? extends Map<L, T>> successors) {
        requireNonNull(successors);
        var edges = new ArrayList<Graph.Edge<T, L>>();
        for (T from : elements) {
            var map = successors.apply(from);
            if (map != null) map.forEach((label, to) -> edges.add(new Graph.Edge<>(from, to, label)));
        }
        return directed(elements, edges);
    }

    /**
     * Creates a directed graph with unlabeled edges, i.e. all labels are {@code null}.
     *
     * @param elements   the nodes
     * @param successors the successors of each node; may return {@code null}
     *                   for nodes without successors
     * @param <T>        the type of the nodes
     * @return the graph
     * @throws IllegalArgumentException if a successor is not contained in {@code elements}
     */
    public static <T> ImmutableGraph<T, Void> usingUnlabeledCollection(
            Collection<T> elements, Function<? super T, ? extends Collection<T>> successors) {
        requireNonNull(successors);
        var edges = new ArrayList<Graph.Edge<T, Void>>();
        for (T from : elements) {
            var succ = successors.apply(from);
            if (succ != null) succ.forEach(to -> edges.add(new Graph.Edge<>(from, to, null)));
        }
        return directed(elements, edges);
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
