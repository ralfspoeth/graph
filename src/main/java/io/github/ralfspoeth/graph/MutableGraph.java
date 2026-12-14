package io.github.ralfspoeth.graph;

import java.util.List;

/**
 * A modifiable {@link Graph}, which also serves as the builder of
 * {@link ImmutableGraph}s:
 * {@snippet :
 * var g = MutableGraph.<String, Integer>directed()
 *         .link("a", "b", 1)
 *         .link("b", "c", 2)
 *         .immutable();
 * }
 *
 * <p>This class is not thread-safe.</p>
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public final class MutableGraph<T, L> extends AbstractGraph<T, L> implements Graph<T, L> {

    /**
     * Creates an empty directed graph.
     */
    public MutableGraph() {
        super(true);
    }

    private MutableGraph(boolean directed) {
        super(directed);
    }

    /**
     * Creates a graph containing the nodes and edges of the given graph;
     * it is directed if and only if the given graph is.
     *
     * @param graph the graph to copy
     */
    public MutableGraph(Graph<T, L> graph) {
        super(graph);
    }

    /**
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return an empty directed graph
     */
    public static <T, L> MutableGraph<T, L> directed() {
        return new MutableGraph<>(true);
    }

    /**
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return an empty undirected graph
     */
    public static <T, L> MutableGraph<T, L> undirected() {
        return new MutableGraph<>(false);
    }

    /**
     * Adds a node unless it is contained already.
     *
     * @param node the node, not {@code null}
     * @return this graph
     */
    public MutableGraph<T, L> add(T node) {
        addNode(node);
        return this;
    }

    /**
     * Removes a node and all its incident edges, if contained.
     *
     * @param node the node
     * @return this graph
     */
    public MutableGraph<T, L> remove(T node) {
        if (node != null) removeNode(node);
        return this;
    }

    /**
     * Adds an edge unless it is contained already;
     * both nodes are added to the graph if necessary.
     *
     * @param from  the start node
     * @param to    the end node
     * @param label the label, may be {@code null}
     * @return this graph
     */
    public MutableGraph<T, L> link(T from, T to, L label) {
        var edge = new Edge<>(from, to, label);
        addNode(from);
        addNode(to);
        addEdge(edge);
        return this;
    }

    /**
     * Adds an edge labeled {@code null}, see {@link #link(Object, Object, Object)}.
     *
     * @param from the start node
     * @param to   the end node
     * @return this graph
     */
    public MutableGraph<T, L> link(T from, T to) {
        return link(from, to, null);
    }

    /**
     * Adds an edge, see {@link #link(Object, Object, Object)}.
     *
     * @param edge the edge
     * @return this graph
     */
    public MutableGraph<T, L> link(Edge<T, L> edge) {
        return link(edge.from(), edge.to(), edge.label());
    }

    /**
     * Removes the edge with the given label between the two nodes, if contained;
     * in an undirected graph, in either orientation.
     *
     * @param from  the start node
     * @param to    the end node
     * @param label the label
     * @return this graph
     */
    public MutableGraph<T, L> unlink(T from, T to, L label) {
        if (contains(from) && contains(to)) removeEdge(new Edge<>(from, to, label));
        return this;
    }

    /**
     * Removes all edges from {@code from} to {@code to}, whatever their label;
     * in an undirected graph, all edges between the two nodes.
     *
     * @param from the start node
     * @param to   the end node
     * @return this graph
     */
    public MutableGraph<T, L> unlink(T from, T to) {
        var out = from == null ? null : outgoing.get(from);
        if (out != null) {
            for (var e : List.copyOf(out)) {
                if (e.to().equals(to)) removeEdge(e);
            }
        }
        return this;
    }

    /**
     * Removes all nodes and edges.
     *
     * @return this graph
     */
    public MutableGraph<T, L> clear() {
        clearAll();
        return this;
    }

    /**
     * @return this graph
     */
    @Override
    public MutableGraph<T, L> mutable() {
        return this;
    }

    /**
     * @return an immutable snapshot of this graph
     */
    @Override
    public ImmutableGraph<T, L> immutable() {
        return new ImmutableGraph<>(this);
    }
}
