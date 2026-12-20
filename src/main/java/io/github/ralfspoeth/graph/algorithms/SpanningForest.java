package io.github.ralfspoeth.graph.algorithms;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.ImmutableGraph;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

import static java.util.Objects.requireNonNull;

/**
 * Spanning forests of undirected graphs: all nodes, and as few edges as keep each
 * connected component connected, i.e. a tree per component.
 * {@snippet :
 * record Road(String name, BigDecimal km, int lanes) {}
 * // the shortest network of roads which still connects every town
 * SpanningForest.minimum(roads, Comparator.comparing(Road::km));
 * // the network whose narrowest road is as wide as can be
 * SpanningForest.minimum(roads, Comparator.comparingInt(Road::lanes).reversed());
 * }
 * <p>
 * A spanning tree compares edges, but never adds their weights up, so an order on the
 * labels is all it needs; {@link io.github.ralfspoeth.graph.Weights} are orders, too:
 * {@code Comparator.comparing(Road::km, Weights.bigDecimals())}.
 * </p>
 */
public final class SpanningForest {

    private SpanningForest() {}

    /**
     * A minimum spanning forest (Kruskal's algorithm): of all spanning forests, one
     * whose edges, sorted, are least in the given order; for sums of weights, one of
     * least total weight. Of equal edges, those added to the graph first are preferred,
     * so the result is the same each time. It takes time proportional to
     * {@code e log e} for {@code e} edges.
     *
     * @param graph an undirected graph
     * @param order which edge label is better: the lesser
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return a new undirected graph with all the nodes of the graph and the edges of
     * the forest, in the order chosen; connected if and only if the graph is
     * @throws IllegalArgumentException if the graph is directed
     */
    public static <T, L extends @Nullable Object> ImmutableGraph<T, L> minimum(
            Graph<T, L> graph, Comparator<? super L> order) {
        requireNonNull(order);
        if (graph.isDirected()) {
            throw new IllegalArgumentException("a spanning forest needs an undirected graph");
        }
        var edges = new ArrayList<>(graph.edges());
        edges.sort((a, b) -> order.compare(a.label(), b.label())); // stable: ties keep their order
        var parts = new UnionFind<T>();
        var result = Graph.<T, L>undirected();
        for (T n : graph.nodes()) result.add(n);
        int needed = graph.size() - 1;
        for (Edge<T, L> e : edges) {
            if (result.edgeCount() == needed) break;
            if (parts.union(e.from(), e.to())) result.link(e);
        }
        return result.immutable();
    }

    /** disjoint sets of nodes, with path halving and union by size */
    private static final class UnionFind<T> {
        private final Map<T, T> parent = new HashMap<>();
        private final Map<T, Integer> size = new HashMap<>();

        private T find(T x) {
            parent.putIfAbsent(x, x);
            T p;
            while (!(p = parent.get(x)).equals(x)) {
                T grand = parent.get(p);
                parent.put(x, grand);
                x = grand;
            }
            return x;
        }

        /** joins the sets of a and b; false if they were one already */
        boolean union(T a, T b) {
            T ra = find(a);
            T rb = find(b);
            if (ra.equals(rb)) return false;
            int sa = size.getOrDefault(ra, 1);
            int sb = size.getOrDefault(rb, 1);
            if (sa < sb) {
                T t = ra;
                ra = rb;
                rb = t;
            }
            parent.put(rb, ra);
            size.put(ra, sa + sb);
            return true;
        }
    }
}
