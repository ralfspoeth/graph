package io.github.ralfspoeth.graph;

/**
 *
 * @param <T> the type of the data contained in the graph
 * @param <L> the label type
 */
public sealed interface Graph<T, L> /*extends Iterable<T>*/ permits ImmutableGraph, MutableGraph {
/*
    boolean isEmpty();

    Set<Edge<D, T>> successorsOf(T from);
    Set<Edge<D, T>> predeccessorsOf(T to);

    Graph<T, L> subgraphFrom(T from);

    Graph<T, L> subgraphTo(T to);

    Set<T> sources();

    Set<T> sinks();
    Collection<Graph<T, L>> subgraphs();

 */

    MutableGraph<T, L> mutable();
    ImmutableGraph<T, L> immutable();

}
