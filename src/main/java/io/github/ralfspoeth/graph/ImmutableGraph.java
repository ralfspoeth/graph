package io.github.ralfspoeth.graph;

import java.util.*;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * An unmodifiable {@link Graph}.
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public final class ImmutableGraph<T, L extends Comparable<? super L>> extends AbstractGraph<T, L> {

    private ImmutableGraph() {}

    /**
     * Creates a graph from nodes and edges.
     *
     * @param nodes the nodes
     * @param edges the edges; both ends must be contained in {@code nodes}
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return the graph
     * @throws IllegalArgumentException if an edge refers to an unknown node
     */
    public static <T, L extends Comparable<? super L>> ImmutableGraph<T, L> of(
            Collection<? extends T> nodes, Collection<? extends Graph.Edge<T, L>> edges) {
        var g = new ImmutableGraph<T, L>();
        nodes.forEach(g::addNode);
        edges.forEach(g::addEdge);
        return g;
    }

    /**
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return an empty graph
     */
    public static <T, L extends Comparable<? super L>> ImmutableGraph<T, L> empty() {
        return new ImmutableGraph<>();
    }

    /**
     * Creates an immutable copy of the given graph.
     *
     * @param graph the graph
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return the given graph if it is immutable already, a copy otherwise
     */
    public static <T, L extends Comparable<? super L>> ImmutableGraph<T, L> copyOf(Graph<T, L> graph) {
        return graph instanceof ImmutableGraph<T, L> ig ? ig : of(graph.nodes(), graph.edges());
    }

    /**
     * Creates a graph from nodes and a function yielding, for each node,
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
    public static <T, L extends Comparable<? super L>> ImmutableGraph<T, L> usingLabelMap(
            Collection<T> elements, Function<? super T, ? extends Map<L, T>> successors) {
        requireNonNull(successors);
        var edges = new ArrayList<Graph.Edge<T, L>>();
        for (T from : elements) {
            var map = successors.apply(from);
            if (map != null) map.forEach((label, to) -> edges.add(new Graph.Edge<>(from, to, label)));
        }
        return of(elements, edges);
    }

    /**
     * Creates a graph with unlabeled edges; all edges carry {@link EquiLabel#CONSTANT}.
     *
     * @param elements   the nodes
     * @param successors the successors of each node; may return {@code null}
     *                   for nodes without successors
     * @param <T>        the type of the nodes
     * @return the graph
     * @throws IllegalArgumentException if a successor is not contained in {@code elements}
     */
    public static <T> ImmutableGraph<T, EquiLabel<Void>> usingUnlabeledCollection(
            Collection<T> elements, Function<? super T, ? extends Collection<T>> successors) {
        requireNonNull(successors);
        var edges = new ArrayList<Graph.Edge<T, EquiLabel<Void>>>();
        for (T from : elements) {
            var succ = successors.apply(from);
            if (succ != null) succ.forEach(to -> edges.add(new Graph.Edge<>(from, to, EquiLabel.CONSTANT)));
        }
        return of(elements, edges);
    }

    /**
     * Like {@link #usingLabelMap(Collection, Function)}, with each label
     * wrapped into a {@link ComparableLabel}.
     *
     * @param elements   the nodes
     * @param successors label-to-successor map for each node
     * @param <T>        the type of the nodes
     * @param <L>        the type of the raw labels
     * @return the graph
     */
    public static <T, L extends Comparable<? super L>> ImmutableGraph<T, ComparableLabel<L>> usingComparableLabeledSuccessors(
            Collection<T> elements, Function<? super T, ? extends Map<L, T>> successors) {
        requireNonNull(successors);
        return usingLabelMap(elements, n -> {
            var map = successors.apply(n);
            if (map == null) return null;
            var tmp = new LinkedHashMap<ComparableLabel<L>, T>();
            map.forEach((l, t) -> tmp.put(new ComparableLabel<>(l), t));
            return tmp;
        });
    }

    /**
     * @return a mutable copy of this graph
     */
    public MutableGraph<T, L> toMutable() {
        return new MutableGraph<>(this);
    }
}
