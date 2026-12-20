package io.github.ralfspoeth.graph.algorithms;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.ImmutableGraph;
import org.jspecify.annotations.Nullable;

import java.util.*;

import static java.util.Objects.requireNonNull;

/**
 * The strongly connected components of a graph: the largest sets of nodes in which
 * each node can reach each other one. In a graph without cycles, each node is a
 * component of its own; in an undirected graph, the components are the connected ones.
 * {@snippet :
 * var deps = Graph.<String, @Nullable Void>directed()
 *         .link("app", "web").link("web", "core").link("core", "web")   // web and core need each other
 *         .link("core", "util");
 * StrongComponents.of(deps);                             // [[app], [web, core], [util]]
 * StrongComponents.condensation(deps).topologicalOrder(); // the same, as a graph without cycles
 * }
 * <p>
 * The {@linkplain #condensation condensation} has a node per component and an edge
 * between two components wherever the graph has one between their members, so it has
 * no cycles: {@link Graph#topologicalOrder()} and {@link Graph#layers()} apply to it
 * whatever the graph. Both methods take time proportional to the size of the graph
 * (Tarjan's algorithm), and do not recurse, so long chains are fine.
 * </p>
 */
public final class StrongComponents {

    private StrongComponents() {}

    /**
     * The strongly connected components, in topological order: a component comes
     * before those it has edges to. Within a component, the nodes keep the order of
     * {@link Graph#nodes()}.
     *
     * @param graph the graph
     * @param <T>   the type of the nodes
     * @return the components; each node is in exactly one
     */
    public static <T> List<Set<T>> of(Graph<T, ?> graph) {
        var componentOf = componentIndex(requireNonNull(graph));
        int count = componentOf.isEmpty() ? 0 : Collections.max(componentOf.values()) + 1;
        var members = new ArrayList<Set<T>>(count);
        for (int i = 0; i < count; i++) members.add(new LinkedHashSet<>());
        // Tarjan finds sinks first, so component i comes after those with greater indices
        for (T n : graph.nodes()) members.get(count - 1 - componentOf.get(n)).add(n);
        return members.stream().map(Collections::unmodifiableSet).toList();
    }

    /**
     * The condensation: a graph with a node per strongly connected component, and an
     * edge from one component to another if the graph has an edge from a member of
     * the first to a member of the second. It has no cycles, no edges from a component
     * to itself, and at most one edge between two components; it is directed if and
     * only if the graph is.
     *
     * @param graph the graph
     * @param <T>   the type of the nodes
     * @return the condensation, its nodes in the order of {@link #of(Graph)}
     */
    public static <T> ImmutableGraph<Set<T>, @Nullable Void> condensation(Graph<T, ?> graph) {
        var components = of(graph);
        var number = new HashMap<T, Integer>();
        for (int i = 0; i < components.size(); i++) for (T n : components.get(i)) number.put(n, i);
        var result = graph.isDirected() ? Graph.<Set<T>, @Nullable Void>directed() : Graph.<Set<T>, @Nullable Void>undirected();
        for (var c : components) result.add(c);
        var linked = new HashSet<Long>();
        for (var e : graph.edges()) {
            int from = number.get(e.from());
            int to = number.get(e.to());
            if (from != to && linked.add((long) from << 32 | to)) result.link(components.get(from), components.get(to));
        }
        return result.immutable();
    }

    /** Tarjan's algorithm, without recursion: the index of each node's component, sinks first */
    private static <T> Map<T, Integer> componentIndex(Graph<T, ?> graph) {
        var tarjan = new Tarjan<T>(graph);
        for (T root : graph.nodes()) {
            if (!tarjan.index.containsKey(root)) tarjan.run(root);
        }
        return tarjan.component;
    }

    private static final class Tarjan<T> {
        private record Frame<T>(T node, Iterator<T> successors) {}

        final Graph<T, ?> graph;
        final Map<T, Integer> index = new HashMap<>();
        final Map<T, Integer> lowlink = new HashMap<>();
        final Set<T> onStack = new HashSet<>();
        final Deque<T> stack = new ArrayDeque<>();
        final Map<T, Integer> component = new HashMap<>();
        final Deque<Frame<T>> calls = new ArrayDeque<>();
        int components;

        Tarjan(Graph<T, ?> graph) {
            this.graph = graph;
        }

        private void enter(T v) {
            index.put(v, index.size());
            lowlink.put(v, index.get(v));
            stack.push(v);
            onStack.add(v);
            calls.push(new Frame<>(v, graph.successorsOf(v).stream().<T>map(e -> e.to()).iterator()));
        }

        void run(T root) {
            enter(root);
            while (!calls.isEmpty()) {
                var frame = calls.peek();
                T v = frame.node();
                if (frame.successors().hasNext()) {
                    T w = frame.successors().next();
                    if (!index.containsKey(w)) enter(w);
                    else if (onStack.contains(w)) lowlink.put(v, Math.min(lowlink.get(v), index.get(w)));
                    continue;
                }
                calls.pop();
                if (lowlink.get(v).equals(index.get(v))) {
                    T w;
                    do {
                        w = stack.pop();
                        onStack.remove(w);
                        component.put(w, components);
                    } while (!w.equals(v));
                    components++;
                }
                if (!calls.isEmpty()) {
                    T parent = calls.peek().node();
                    lowlink.put(parent, Math.min(lowlink.get(parent), lowlink.get(v)));
                }
            }
        }
    }
}
