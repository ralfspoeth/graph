package io.github.ralfspoeth.graph;

import java.util.Collection;

/**
 * An unmodifiable {@link Graph}.
 *
 * <p>
 * Build one with a {@link MutableGraph} and take a snapshot with
 * {@link MutableGraph#immutable()}:
 * </p>
 * {@snippet :
 * Map<String, List<String>> deps = Map.of("app", List.of("lib", "core"), "lib", List.of("core"));
 * ImmutableGraph<String, Void> g = MutableGraph.<String, Void>directed()
 *         .addAll(List.of("app", "lib", "core"), deps::get)
 *         .immutable();
 * }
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
