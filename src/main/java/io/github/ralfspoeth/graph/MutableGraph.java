package io.github.ralfspoeth.graph;

import java.util.List;

/**
 * A modifiable {@link Graph}.
 *
 * <p>This class is not thread-safe.</p>
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public final class MutableGraph<T, L extends Comparable<? super L>> extends AbstractGraph<T, L> {

    /**
     * Creates an empty graph.
     */
    public MutableGraph() {}

    /**
     * Creates a graph containing the nodes and edges of the given graph.
     *
     * @param graph the graph to copy
     */
    public MutableGraph(Graph<T, L> graph) {
        graph.nodes().forEach(this::addNode);
        graph.edges().forEach(this::addEdge);
    }

    /**
     * Adds a node.
     *
     * @param node the node, not {@code null}
     * @return {@code true} if the node was not contained before
     */
    public boolean add(T node) {
        return addNode(node);
    }

    /**
     * Removes a node and all its incident edges.
     *
     * @param node the node
     * @return {@code true} if the node was contained before
     */
    public boolean remove(T node) {
        return node != null && removeNode(node);
    }

    /**
     * Adds an edge; both nodes are added to the graph if necessary.
     *
     * @param from  the start node
     * @param to    the end node
     * @param label the label
     * @return {@code true} if the edge was not contained before
     */
    public boolean link(T from, T to, L label) {
        var edge = new Edge<>(from, to, label);
        addNode(from);
        addNode(to);
        return addEdge(edge);
    }

    /**
     * Adds an edge; both nodes are added to the graph if necessary.
     *
     * @param edge the edge
     * @return {@code true} if the edge was not contained before
     */
    public boolean link(Edge<T, L> edge) {
        return link(edge.from(), edge.to(), edge.label());
    }

    /**
     * Removes the edge with the given label between the two nodes.
     *
     * @param from  the start node
     * @param to    the end node
     * @param label the label
     * @return {@code true} if the edge existed
     */
    public boolean unlink(T from, T to, L label) {
        return removeEdge(new Edge<>(from, to, label));
    }

    /**
     * Removes all edges from {@code from} to {@code to}, whatever their label.
     *
     * @param from the start node
     * @param to   the end node
     * @return {@code true} if at least one edge was removed
     */
    public boolean unlink(T from, T to) {
        var out = outgoing.get(from);
        if (out == null) return false;
        boolean changed = false;
        for (var e : List.copyOf(out)) {
            if (e.to().equals(to)) changed |= removeEdge(e);
        }
        return changed;
    }

    /**
     * Removes all nodes and edges.
     */
    public void clear() {
        clearAll();
    }

    /**
     * @return an immutable snapshot of this graph
     */
    public ImmutableGraph<T, L> toImmutable() {
        return ImmutableGraph.copyOf(this);
    }
}
