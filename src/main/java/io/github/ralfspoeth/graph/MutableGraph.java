package io.github.ralfspoeth.graph;

import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * A modifiable {@link Graph}, which also serves as the builder of
 * {@link ImmutableGraph}s. Start one with {@link Graph#directed()} or
 * {@link Graph#undirected()}:
 * {@snippet :
 * var g = Graph.<String, Integer>directed()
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
public final class MutableGraph<T, L extends @Nullable Object> extends AbstractGraph<T, L> {

    MutableGraph(boolean directed) {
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
     * @param node the node; nothing happens if {@code null}
     * @return this graph
     */
    public MutableGraph<T, L> remove(@Nullable T node) {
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
        return link(from, to, noLabel());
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
     * Adds the given nodes and edges. Both ends of each edge must be among
     * {@code nodes} or contained in this graph already; otherwise nothing is added.
     * {@snippet :
     * var g = Graph.<String, Integer>undirected()
     *         .addAll(List.of("a", "b", "c"), List.of(new Edge<>("a", "b", 1), new Edge<>("b", "c", 2)));
     * }
     *
     * @param nodes the nodes to add
     * @param edges the edges to add
     * @return this graph
     * @throws IllegalArgumentException if an edge refers to a node neither among
     *                                  {@code nodes} nor contained in this graph
     */
    public MutableGraph<T, L> addAll(Collection<? extends T> nodes, Collection<? extends Edge<T, L>> edges) {
        var known = new LinkedHashSet<T>();
        for (T n : nodes) known.add(requireNonNull(n, "node"));
        for (var e : edges) {
            for (T end : List.of(e.from(), e.to())) {
                if (!known.contains(end) && !contains(end)) {
                    throw new IllegalArgumentException("edge " + e + " refers to " + end + ", which is not among the nodes");
                }
            }
        }
        known.forEach(this::addNode);
        edges.forEach(this::addEdge);
        return this;
    }

    /**
     * Adds the given nodes and, for each of them, edges labeled {@code null}
     * to its direct successors, see {@link #addAll(Collection, Function, BiFunction)}.
     *
     * @param nodes      the nodes to add
     * @param successors the direct successors of a node; may return {@code null} for none
     * @return this graph
     * @throws IllegalArgumentException if a successor is neither among {@code nodes}
     *                                  nor contained in this graph
     */
    public MutableGraph<T, L> addAll(Collection<? extends T> nodes,
                                     Function<? super T, ? extends @Nullable Collection<? extends T>> successors) {
        return addAll(nodes, successors, (_, _) -> noLabel());
    }

    /**
     * Adds the given nodes and, for each of them, edges to its direct successors.
     * Each successor must be among {@code nodes} or contained in this graph already;
     * otherwise nothing is added. In an undirected graph, declaring both
     * {@code b} as successor of {@code a} and {@code a} as successor of {@code b}
     * with equal labels yields a single edge.
     * {@snippet :
     * var g = Graph.<Integer, Integer>directed()
     *         .addAll(List.of(1, 2, 3, 4, 6), n -> List.of(2 * n), (from, to) -> to - from);
     * // fails: 8, the successor of 4, is not among the nodes
     * }
     *
     * @param nodes      the nodes to add
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param label      the label of the edge between a node and one of its successors;
     *                   may return {@code null}
     * @return this graph
     * @throws IllegalArgumentException if a successor is neither among {@code nodes}
     *                                  nor contained in this graph
     */
    public MutableGraph<T, L> addAll(Collection<? extends T> nodes,
                                     Function<? super T, ? extends @Nullable Collection<? extends T>> successors,
                                     BiFunction<? super T, ? super T, ? extends L> label) {
        requireNonNull(successors);
        requireNonNull(label);
        var known = new LinkedHashSet<T>();
        for (T n : nodes) known.add(requireNonNull(n, "node"));
        // collect and check everything before changing anything
        var newEdges = new ArrayList<Edge<T, L>>();
        for (T from : known) {
            for (T to : successorsOf(successors, from)) {
                if (!known.contains(to) && !contains(to)) {
                    throw new IllegalArgumentException("successor " + to + " of " + from + " is not among the nodes");
                }
                newEdges.add(new Edge<>(from, to, label.apply(from, to)));
            }
        }
        known.forEach(this::addNode);
        newEdges.forEach(this::addEdge);
        return this;
    }

    /**
     * Adds the given roots and everything reachable from them, with edges labeled
     * {@code null}, see {@link #discover(Collection, Function, BiFunction)}.
     *
     * @param roots      the nodes to start from
     * @param successors the direct successors of a node; may return {@code null} for none
     * @return this graph
     */
    public MutableGraph<T, L> discover(Collection<? extends T> roots,
                                       Function<? super T, ? extends @Nullable Collection<? extends T>> successors) {
        return discover(roots, successors, (_, _) -> noLabel());
    }

    /**
     * Adds the given roots and, following {@code successors} breadth-first,
     * every node reachable from them together with the edges leading there.
     * The successor function is called once per node discovered, which must
     * be finitely many.
     * {@snippet :
     * // the Collatz sequence of 6
     * var g = Graph.<Integer, Void>directed()
     *         .discover(List.of(6), n -> n == 1 ? List.of() : List.of(n % 2 == 0 ? n / 2 : 3 * n + 1));
     * // 6 -> 3 -> 10 -> 5 -> 16 -> 8 -> 4 -> 2 -> 1
     * }
     *
     * @param roots      the nodes to start from
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param label      the label of the edge between a node and one of its successors;
     *                   may return {@code null}
     * @return this graph
     */
    public MutableGraph<T, L> discover(Collection<? extends T> roots,
                                       Function<? super T, ? extends @Nullable Collection<? extends T>> successors,
                                       BiFunction<? super T, ? super T, ? extends L> label) {
        requireNonNull(successors);
        requireNonNull(label);
        return unfold(roots, from -> {
            var next = successorsOf(successors, from);
            var result = new ArrayList<Map.Entry<L, T>>(next.size());
            for (T to : next) {
                requireNonNull(to, () -> "null successor of " + from);
                result.add(new AbstractMap.SimpleImmutableEntry<>(label.apply(from, to), to));
            }
            return result;
        });
    }

    /**
     * Adds the given roots and, following {@code successors} breadth-first,
     * every node reachable from them together with the labeled edges leading
     * there. The successor function yields, per node, the label of each outgoing
     * edge and the node it leads to; it is called once per node discovered, which
     * must be finitely many.
     * This is the most general way to grow a graph from its roots: the label
     * comes along with the successor instead of being computed from both ends.
     * {@snippet :
     * // a finite automaton, edges labeled with the input leading to the next state
     * Map<String, Map<Character, String>> transitions = Map.of(
     *         "start", Map.of('a', "s1"),
     *         "s1", Map.of('b', "s2", 'c', "start"));
     * var g = Graph.<String, Character>directed()
     *         .unfold(List.of("start"), s -> transitions.getOrDefault(s, Map.of()).entrySet());
     * }
     *
     * @param roots      the nodes to start from
     * @param successors the outgoing edges of a node, each as label and successor;
     *                   may return {@code null} for none; a label may be {@code null}
     *                   where {@code L} admits it, which
     *                   {@link AbstractMap.SimpleImmutableEntry} does, unlike {@link Map#entry}
     * @return this graph
     */
    public MutableGraph<T, L> unfold(
            Collection<? extends T> roots,
            Function<? super T, ? extends @Nullable Iterable<? extends Map.Entry<? extends L, ? extends T>>> successors) {
        requireNonNull(successors);
        var seen = new HashSet<T>();
        var queue = new ArrayDeque<T>();
        for (T r : roots) {
            if (seen.add(requireNonNull(r, "root"))) queue.add(r);
        }
        while (!queue.isEmpty()) {
            T from = queue.poll();
            addNode(from);
            var next = successors.apply(from);
            if (next == null) continue;
            for (var e : next) {
                T to = requireNonNull(requireNonNull(e, () -> "null edge from " + from).getValue(),
                        () -> "null successor of " + from);
                if (seen.add(to)) queue.add(to);
                addNode(to);
                addEdge(new Edge<>(from, to, e.getKey()));
            }
        }
        return this;
    }

    private static <T> Collection<? extends T> successorsOf(
            Function<? super T, ? extends @Nullable Collection<? extends T>> successors, T node) {
        var result = successors.apply(node);
        return result == null ? List.of() : result;
    }

    /**
     * The label of an unlabeled edge: {@code null}, meant for label types which
     * admit it, such as {@code @Nullable Void}.
     */
    private static <L> @Nullable L noLabel() {
        return null;
    }

    /**
     * Removes the edge with the given label between the two nodes, if contained;
     * in an undirected graph, in either orientation.
     *
     * @param from  the start node; nothing happens if {@code null}
     * @param to    the end node; nothing happens if {@code null}
     * @param label the label
     * @return this graph
     */
    public MutableGraph<T, L> unlink(@Nullable T from, @Nullable T to, L label) {
        if (from != null && to != null && contains(from) && contains(to)) {
            removeEdge(new Edge<>(from, to, label));
        }
        return this;
    }

    /**
     * Removes all edges from {@code from} to {@code to}, whatever their label;
     * in an undirected graph, all edges between the two nodes.
     *
     * @param from the start node; nothing happens if {@code null}
     * @param to   the end node; nothing happens if {@code null}
     * @return this graph
     */
    public MutableGraph<T, L> unlink(@Nullable T from, @Nullable T to) {
        var out = from == null || to == null ? null : outgoing.get(from);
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
