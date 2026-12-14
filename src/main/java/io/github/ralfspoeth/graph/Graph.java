package io.github.ralfspoeth.graph;

import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static java.util.Objects.requireNonNull;

/**
 * A directed graph whose nodes are of type {@code T} and whose edges carry
 * labels of type {@code L}.
 *
 * <p>
 * Nodes are identified by {@link Object#equals(Object) equality}; a graph
 * never contains two equal nodes, and never contains {@code null}.
 * Two nodes may be connected by several edges as long as their labels differ.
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
public interface Graph<T, L extends Comparable<? super L>> extends Iterable<T> {

    /**
     * A directed, labeled edge.
     *
     * @param from  the start node
     * @param to    the end node
     * @param label the label
     * @param <T>   the type of the nodes
     * @param <L>   the type of the label
     */
    record Edge<T, L extends Comparable<? super L>>(T from, T to, L label) {
        /**
         * Canonical constructor; no component may be {@code null}.
         *
         * @param from  the start node
         * @param to    the end node
         * @param label the label
         */
        public Edge {
            requireNonNull(from, "from");
            requireNonNull(to, "to");
            requireNonNull(label, "label");
        }

        /**
         * @return {@code true} if this edge starts and ends at the same node
         */
        public boolean isLoop() {
            return from.equals(to);
        }
    }

    /**
     * @return all nodes of the graph
     */
    Set<T> nodes();

    /**
     * @return all edges of the graph
     */
    Set<Edge<T, L>> edges();

    /**
     * @param node a node
     * @return {@code true} if the node is part of the graph
     */
    boolean contains(T node);

    /**
     * @return the number of nodes
     */
    int size();

    /**
     * @return {@code true} if the graph has no nodes
     */
    default boolean isEmpty() {
        return size() == 0;
    }

    /**
     * Iterates over the nodes of the graph.
     *
     * @return an iterator over the nodes
     */
    @Override
    default Iterator<T> iterator() {
        return nodes().iterator();
    }

    /**
     * @param from a node of the graph
     * @return the edges starting at {@code from}
     */
    Set<Edge<T, L>> successorsOf(T from);

    /**
     * @param to a node of the graph
     * @return the edges ending at {@code to}
     */
    Set<Edge<T, L>> predecessorsOf(T to);

    /**
     * @return the nodes without incoming edges
     */
    Set<T> sources();

    /**
     * @return the nodes without outgoing edges
     */
    Set<T> sinks();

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
     * The subgraph induced by the given nodes, i.e. containing these nodes
     * and all edges between them.
     *
     * @param nodes nodes of the graph
     * @return the induced subgraph
     */
    Graph<T, L> subgraph(Collection<? extends T> nodes);

    /**
     * @param node a node of the graph
     * @return the subgraph induced by {@link #reachableFrom(Object)}
     */
    default Graph<T, L> subgraphFrom(T node) {
        return subgraph(reachableFrom(node));
    }

    /**
     * @param node a node of the graph
     * @return the subgraph induced by {@link #reaching(Object)}
     */
    default Graph<T, L> subgraphTo(T node) {
        return subgraph(reaching(node));
    }

    /**
     * Splits the graph into its weakly connected components.
     *
     * @return the components; empty if the graph is empty
     */
    Collection<Graph<T, L>> subgraphs();

    /**
     * @return {@code true} if the graph contains a directed cycle (self loops included)
     */
    boolean hasCycles();

    /**
     * A topological ordering of the nodes: for each edge, its start node
     * precedes its end node.
     *
     * @return the nodes in topological order
     * @throws IllegalStateException if the graph has cycles
     */
    List<T> topologicalOrder();

    /**
     * All paths from {@code from} to {@code to} that visit no node twice.
     * If both nodes are equal, the result contains the empty path only.
     *
     * @param from the start node
     * @param to   the end node
     * @return all simple paths, shortest first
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
}
