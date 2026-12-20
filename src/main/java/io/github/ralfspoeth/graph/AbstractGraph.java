package io.github.ralfspoeth.graph;

import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * Common implementation of {@link MutableGraph} and {@link ImmutableGraph},
 * backed by adjacency maps.
 *
 * <p>
 * Lookups of nodes and their incident edges take constant time;
 * the iteration order of nodes and edges is the order of insertion.
 * </p>
 *
 * <p>
 * Each edge is kept once in {@link #edges}, in the orientation it was added with.
 * The adjacency maps hold it under its start node in {@link #outgoing} and under
 * its end node in {@link #incoming}; an undirected edge is additionally held
 * reversed, so that all traversals can simply follow {@link #outgoing}.
 * </p>
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
abstract sealed class AbstractGraph<T, L extends @Nullable Object> implements Graph<T, L>
        permits ImmutableGraph, MutableGraph {

    final boolean directed;
    /** the edges, each undirected edge in one orientation only */
    final Set<Edge<T, L>> edges = new LinkedHashSet<>();
    /** oriented edges leaving each node; the key set is the set of nodes */
    final Map<T, Set<Edge<T, L>>> outgoing = new LinkedHashMap<>();
    /** oriented edges arriving at each node; same key set as {@link #outgoing} */
    final Map<T, Set<Edge<T, L>>> incoming = new LinkedHashMap<>();

    AbstractGraph(boolean directed) {
        this.directed = directed;
    }

    AbstractGraph(Graph<T, L> source) {
        this(source.isDirected());
        source.nodes().forEach(this::addNode);
        source.edges().forEach(this::addEdge);
    }

    // internal mutators

    final boolean addNode(T node) {
        requireNonNull(node, "node");
        if (outgoing.containsKey(node)) {
            return false;
        }
        outgoing.put(node, new LinkedHashSet<>());
        incoming.put(node, new LinkedHashSet<>());
        return true;
    }

    final boolean addEdge(Edge<T, L> edge) {
        requireNode(edge.from());
        requireNode(edge.to());
        if (containsEdge(edge)) {
            return false;
        }
        edges.add(edge);
        attach(edge);
        if (!directed && !edge.isLoop()) attach(edge.reversed());
        return true;
    }

    private void attach(Edge<T, L> e) {
        outgoing.get(e.from()).add(e);
        incoming.get(e.to()).add(e);
    }

    private void detach(Edge<T, L> e) {
        outgoing.get(e.from()).remove(e);
        incoming.get(e.to()).remove(e);
    }

    final boolean removeEdge(Edge<T, L> edge) {
        Edge<T, L> stored;
        if (edges.contains(edge)) stored = edge;
        else if (!directed && edges.contains(edge.reversed())) stored = edge.reversed();
        else return false;
        edges.remove(stored);
        detach(stored);
        if (!directed && !stored.isLoop()) detach(stored.reversed());
        return true;
    }

    final boolean removeNode(T node) {
        if (!outgoing.containsKey(node)) {
            return false;
        }
        for (var e : List.copyOf(outgoing.get(node))) removeEdge(e);
        for (var e : List.copyOf(incoming.get(node))) removeEdge(e);
        outgoing.remove(node);
        incoming.remove(node);
        return true;
    }

    final void clearAll() {
        edges.clear();
        outgoing.clear();
        incoming.clear();
    }

    final T requireNode(T node) {
        requireNonNull(node, "node");
        if (!outgoing.containsKey(node)) {
            throw new IllegalArgumentException("not a node of this graph: " + node);
        }
        return node;
    }

    private boolean containsEdge(Edge<?, ?> e) {
        return edges.contains(e) || (!directed && edges.contains(e.reversed()));
    }

    // queries

    public boolean isDirected() {
        return directed;
    }

    public Set<T> nodes() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(outgoing.keySet()));
    }

    public Set<Edge<T, L>> edges() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(edges));
    }

    public boolean contains(@Nullable T node) {
        return node != null && outgoing.containsKey(node);
    }

    public boolean containsEdge(T from, T to, L label) {
        return contains(from) && contains(to) && containsEdge(new Edge<>(from, to, label));
    }

    public int size() {
        return outgoing.size();
    }

    public int edgeCount() {
        return edges.size();
    }

    public Set<Edge<T, L>> edgesBetween(T from, T to) {
        var out = outgoing.get(from);
        if (out == null || !outgoing.containsKey(to)) return Set.of();
        var result = new LinkedHashSet<Edge<T, L>>();
        for (var e : out) {
            if (e.to().equals(to)) result.add(e);
        }
        return Collections.unmodifiableSet(result);
    }

    public boolean isLinked(T from, T to) {
        var out = outgoing.get(from);
        if (out == null) return false;
        for (var e : out) {
            if (e.to().equals(to)) return true;
        }
        return false;
    }

    public Set<Edge<T, L>> successorsOf(T from) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(outgoing.get(requireNode(from))));
    }

    public Set<Edge<T, L>> predecessorsOf(T to) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(incoming.get(requireNode(to))));
    }

    public Set<T> sources() {
        return nodesWithout(incoming);
    }

    public Set<T> sinks() {
        return nodesWithout(outgoing);
    }

    public Optional<T> source() {
        return onlyNodeWithout(incoming);
    }

    public Optional<T> sink() {
        return onlyNodeWithout(outgoing);
    }

    /** stops at the second match */
    private Optional<T> onlyNodeWithout(Map<T, Set<Edge<T, L>>> adjacency) {
        T found = null;
        for (var entry : adjacency.entrySet()) {
            if (entry.getValue().isEmpty()) {
                if (found != null) return Optional.empty();
                found = entry.getKey();
            }
        }
        return Optional.ofNullable(found);
    }

    private Set<T> nodesWithout(Map<T, Set<Edge<T, L>>> adjacency) {
        var tmp = new LinkedHashSet<T>();
        adjacency.forEach((n, es) -> {
            if (es.isEmpty()) tmp.add(n);
        });
        return Collections.unmodifiableSet(tmp);
    }

    public Set<T> reachableFrom(T node) {
        return Collections.unmodifiableSet(traverse(requireNode(node), true));
    }

    public Set<T> reaching(T node) {
        return Collections.unmodifiableSet(traverse(requireNode(node), false));
    }

    /** breadth-first traversal following edges forward or backward */
    private Set<T> traverse(T start, boolean forward) {
        var visited = new LinkedHashSet<T>();
        var queue = new ArrayDeque<T>();
        visited.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            var n = queue.poll();
            for (var e : (forward ? outgoing : incoming).get(n)) {
                var next = forward ? e.to() : e.from();
                if (visited.add(next)) queue.add(next);
            }
        }
        return visited;
    }

    public ImmutableGraph<T, L> subgraph(Collection<? extends T> nodes) {
        var keep = new LinkedHashSet<T>();
        for (T n : nodes) keep.add(requireNode(n));
        var sub = new ArrayList<Edge<T, L>>();
        for (var e : edges) {
            if (keep.contains(e.from()) && keep.contains(e.to())) sub.add(e);
        }
        return ImmutableGraph.of(directed, keep, sub);
    }

    public ImmutableGraph<T, L> transpose() {
        if (!directed) {
            return immutable();
        }
        return ImmutableGraph.of(true, outgoing.keySet(), edges.stream().map(Edge::reversed).toList());
    }

    public ImmutableGraph<T, @Nullable Void> transitiveClosure() {
        var walk = Traversal.<T>of(this::successorNodes);
        var closure = new ArrayList<Edge<T, @Nullable Void>>();
        for (T from : outgoing.keySet()) {
            // starting from the successors: from itself is reached only via a cycle
            walk.breadthFirst(successorNodes(from)).forEach(to -> closure.add(new Edge<>(from, to, null)));
        }
        return ImmutableGraph.of(directed, outgoing.keySet(), closure);
    }

    private List<T> successorNodes(T node) {
        return outgoing.get(node).stream().map(Edge::to).toList();
    }

    public List<ImmutableGraph<T, L>> subgraphs() {
        var result = new ArrayList<ImmutableGraph<T, L>>();
        var assigned = new HashSet<T>();
        for (T start : outgoing.keySet()) {
            if (assigned.contains(start)) continue;
            var component = new LinkedHashSet<T>();
            var queue = new ArrayDeque<T>();
            component.add(start);
            queue.add(start);
            while (!queue.isEmpty()) {
                var n = queue.poll();
                for (var e : outgoing.get(n)) if (component.add(e.to())) queue.add(e.to());
                for (var e : incoming.get(n)) if (component.add(e.from())) queue.add(e.from());
            }
            assigned.addAll(component);
            result.add(subgraph(component));
        }
        return Collections.unmodifiableList(result);
    }

    public boolean hasCycles() {
        return directed ? kahn().size() < size() : undirectedHasCycles();
    }

    /** union-find: an edge joining two nodes which are connected already closes a cycle */
    private boolean undirectedHasCycles() {
        var parent = HashMap.<T, T>newHashMap(size());
        for (var e : edges) {
            T a = root(parent, e.from()), b = root(parent, e.to());
            if (a.equals(b)) return true;
            parent.put(a, b);
        }
        return false;
    }

    private static <T> T root(Map<T, T> parent, T node) {
        T r = node;
        for (T p; (p = parent.get(r)) != null; ) r = p;
        // path compression
        for (T n = node, p; !n.equals(r); n = p) {
            p = parent.get(n);
            parent.put(n, r);
        }
        return r;
    }

    public List<T> topologicalOrder() {
        if (!directed) {
            throw new UnsupportedOperationException("undirected graph");
        }
        var order = kahn();
        if (order.size() < size()) {
            throw new IllegalStateException("graph has cycles");
        }
        return Collections.unmodifiableList(order);
    }

    public List<Set<T>> layers() {
        if (!directed) {
            throw new UnsupportedOperationException("undirected graph");
        }
        var inDegree = HashMap.<T, Integer>newHashMap(size());
        var layer = new LinkedHashSet<T>();
        incoming.forEach((n, es) -> {
            inDegree.put(n, es.size());
            if (es.isEmpty()) layer.add(n);
        });
        var layers = new ArrayList<Set<T>>();
        int placed = 0;
        for (var current = layer; !current.isEmpty(); ) {
            layers.add(Collections.unmodifiableSet(current));
            placed += current.size();
            var next = new LinkedHashSet<T>();
            for (T n : current) {
                for (var e : outgoing.get(n)) {
                    if (inDegree.merge(e.to(), -1, Integer::sum) == 0) next.add(e.to());
                }
            }
            current = next;
        }
        if (placed < size()) {
            throw new IllegalStateException("graph has cycles");
        }
        return Collections.unmodifiableList(layers);
    }

    /**
     * Kahn's algorithm.
     *
     * @return the topologically sorted nodes; contains fewer nodes than
     * the graph if and only if the graph has cycles
     */
    private List<T> kahn() {
        var inDegree = HashMap.<T, Integer>newHashMap(size());
        var ready = new ArrayDeque<T>();
        incoming.forEach((n, es) -> {
            inDegree.put(n, es.size());
            if (es.isEmpty()) ready.add(n);
        });
        var order = new ArrayList<T>(size());
        while (!ready.isEmpty()) {
            var n = ready.poll();
            order.add(n);
            for (var e : outgoing.get(n)) {
                if (inDegree.merge(e.to(), -1, Integer::sum) == 0) ready.add(e.to());
            }
        }
        return order;
    }

    public List<Path<T, L>> paths(T from, T to) {
        requireNode(from);
        requireNode(to);
        var result = new ArrayList<Path<T, L>>();
        // only nodes that can reach the target are worth visiting
        var relevant = traverse(to, false);
        if (relevant.contains(from)) {
            var onPath = new HashSet<T>();
            onPath.add(from);
            collectPaths(Path.of(from), to, relevant, onPath, result);
        }
        result.sort(Comparator.comparingInt(Path::length));
        return Collections.unmodifiableList(result);
    }

    private void collectPaths(Path<T, L> path, T target, Set<T> relevant, Set<T> onPath, List<Path<T, L>> result) {
        var last = path.last();
        if (last.equals(target)) {
            result.add(path);
            return;
        }
        for (var e : outgoing.get(last)) {
            var next = e.to();
            if (relevant.contains(next) && onPath.add(next)) {
                collectPaths(path.append(e), target, relevant, onPath, result);
                onPath.remove(next);
            }
        }
    }

    public Optional<Path<T, L>> shortestPath(T from, T to) {
        requireNode(from);
        requireNode(to);
        var via = new HashMap<T, Edge<T, L>>();
        var visited = new HashSet<T>();
        var queue = new ArrayDeque<T>();
        visited.add(from);
        queue.add(from);
        while (!queue.isEmpty() && !visited.contains(to)) {
            var n = queue.poll();
            for (var e : outgoing.get(n)) {
                if (visited.add(e.to())) {
                    via.put(e.to(), e);
                    queue.add(e.to());
                }
            }
        }
        return visited.contains(to) ? Optional.of(pathVia(via, from, to)) : Optional.empty();
    }

    public <W> Optional<Path<T, L>> shortestPath(
            T from, T to, Function<? super L, ? extends W> weight, Monoid<W> sum, Comparator<? super W> order) {
        requireNode(from);
        requireNode(to);
        requireNonNull(weight);
        requireNonNull(sum);
        requireNonNull(order);
        record Entry<N, V>(N node, V distance) {}
        var zero = sum.identity();
        var distance = new HashMap<T, W>();
        var via = new HashMap<T, Edge<T, L>>();
        var done = new HashSet<T>();
        var queue = new PriorityQueue<Entry<T, W>>((a, b) -> order.compare(a.distance(), b.distance()));
        distance.put(from, zero);
        queue.add(new Entry<>(from, zero));
        while (!queue.isEmpty()) {
            var current = queue.poll();
            if (!done.add(current.node())) continue; // outdated entry
            if (current.node().equals(to)) break;
            for (var e : outgoing.get(current.node())) {
                W w = requireNonNull(weight.apply(e.label()), () -> "no weight for " + e);
                W d = requireNonNull(sum.combine(current.distance(), w), "combine returned null");
                if (order.compare(d, current.distance()) < 0) {
                    throw new IllegalArgumentException("the weight " + w + " of " + e + " makes a path better: "
                                                       + current.distance() + " to " + d);
                }
                if (done.contains(e.to())) continue;
                W known = distance.get(e.to());
                if (known == null || order.compare(d, known) < 0) {
                    distance.put(e.to(), d);
                    via.put(e.to(), e);
                    queue.add(new Entry<>(e.to(), d));
                }
            }
        }
        return done.contains(to) ? Optional.of(pathVia(via, from, to)) : Optional.empty();
    }

    private Path<T, L> pathVia(Map<T, Edge<T, L>> via, T from, T to) {
        var chain = new ArrayDeque<Edge<T, L>>();
        for (T n = to; !n.equals(from); n = via.get(n).from()) {
            chain.addFirst(via.get(n));
        }
        return Path.ofChain(from, chain);
    }

    /**
     * Two graphs are equal if both are directed or both are undirected, and
     * they contain equal nodes and equal edges, regardless of mutability or
     * insertion order. Undirected edges are compared regardless of their orientation.
     */
    @Override
    public boolean equals(@Nullable Object o) {
        if (this == o) return true;
        if (!(o instanceof AbstractGraph<?, ?> g)
                || g.directed != directed
                || g.edges.size() != edges.size()
                || !g.outgoing.keySet().equals(outgoing.keySet())) {
            return false;
        }
        for (var e : g.edges) {
            if (!containsEdge(e)) return false;
        }
        return true;
    }

    @Override
    public int hashCode() {
        int h = Boolean.hashCode(directed);
        h = 31 * h + outgoing.keySet().hashCode();
        for (var e : edges) {
            h += directed ? e.hashCode() : 31 * (e.from().hashCode() + e.to().hashCode()) + Objects.hashCode(e.label());
        }
        return h;
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "[" + (directed ? "directed" : "undirected")
                + ", nodes=" + outgoing.keySet() + ", edges=" + edges + "]";
    }
}
