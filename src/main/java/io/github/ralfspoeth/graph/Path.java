package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * An immutable path through a graph: a start node followed by a
 * (possibly empty) chain of edges where each edge starts where the
 * previous one ends.
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public final class Path<T, L extends @Nullable Object> implements Iterable<Edge<T, L>> {

    private final T anchor;
    private final List<Edge<T, L>> edges;

    private Path(T anchor, List<Edge<T, L>> edges) {
        this.anchor = anchor;
        this.edges = edges;
    }

    /**
     * Creates an empty path consisting of the given node only.
     *
     * @param anchor the start node
     * @param <T>    the type of the nodes
     * @param <L>    the type of the edge labels
     * @return a path of length 0
     */
    public static <T, L extends @Nullable Object> Path<T, L> of(T anchor) {
        return new Path<>(requireNonNull(anchor), List.of());
    }

    /** a path of the given chain of edges, which the caller guarantees to be connected */
    static <T, L extends @Nullable Object> Path<T, L> ofChain(T anchor, Collection<Edge<T, L>> chain) {
        return new Path<>(requireNonNull(anchor), List.copyOf(chain));
    }

    /**
     * Returns a new path extended by the given edge.
     *
     * @param edge the edge, which must start at {@link #last()}
     * @return the extended path
     * @throws IllegalArgumentException if the edge does not start at {@link #last()}
     */
    public Path<T, L> append(Edge<T, L> edge) {
        if (!edge.from().equals(last())) {
            throw new IllegalArgumentException("edge " + edge + " does not start at " + last());
        }
        var tmp = new ArrayList<Edge<T, L>>(edges.size() + 1);
        tmp.addAll(edges);
        tmp.add(edge);
        return new Path<>(anchor, List.copyOf(tmp));
    }

    /**
     * Returns a new path extended by an edge from {@link #last()} to {@code to}.
     *
     * @param label the label of the new edge
     * @param to    the new end node
     * @return the extended path
     */
    public Path<T, L> append(L label, T to) {
        return append(new Edge<>(last(), to, label));
    }

    /**
     * @return the start node
     */
    public T first() {
        return anchor;
    }

    /**
     * @return the end node; the start node if the path is empty
     */
    public T last() {
        return edges.isEmpty() ? anchor : edges.getLast().to();
    }

    /**
     * @return the number of edges
     */
    public int length() {
        return edges.size();
    }

    /**
     * @return {@code true} if the path has no edges
     */
    public boolean isEmpty() {
        return edges.isEmpty();
    }

    /**
     * @return the edges in order
     */
    public List<Edge<T, L>> edges() {
        return edges;
    }

    /**
     * @return the nodes visited in order, starting with {@link #first()}
     */
    public List<T> nodes() {
        var tmp = new ArrayList<T>(edges.size() + 1);
        tmp.add(anchor);
        edges.forEach(e -> tmp.add(e.to()));
        return List.copyOf(tmp);
    }

    /**
     * @return the labels of the edges in order; may contain {@code null}
     */
    public List<L> labels() {
        return edges.stream().map(Edge::label).toList();
    }

    /**
     * The total weight of the path. For other folds over the edges, which need no
     * {@code Weights}, there are streams, e.g.
     * {@code path.labels().stream().map(Road::name).toList()}.
     *
     * @param weight  the weight of an edge, computed from its label
     * @param weights how the weights add up; their order is not used
     * @param <W>     the type of the weights
     * @return the weights of all edges combined, in order; {@link Weights#identity()} for the empty path
     */
    public <W> W weight(Function<? super L, ? extends W> weight, Weights<W> weights) {
        W result = weights.identity();
        for (var e : edges) result = weights.combine(result, weight.apply(e.label()));
        return result;
    }

    @Override
    public Iterator<Edge<T, L>> iterator() {
        return edges.iterator();
    }

    @Override
    public boolean equals(@Nullable Object o) {
        return o instanceof Path<?, ?> p && anchor.equals(p.anchor) && edges.equals(p.edges);
    }

    @Override
    public int hashCode() {
        return 31 * anchor.hashCode() + edges.hashCode();
    }

    @Override
    public String toString() {
        var sb = new StringBuilder().append(anchor);
        edges.forEach(e -> sb.append(" -[").append(e.label()).append("]-> ").append(e.to()));
        return sb.toString();
    }
}
