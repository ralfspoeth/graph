package io.github.ralfspoeth.graph;

import java.util.*;

import static java.util.Objects.requireNonNull;

/**
 * Common implementation of {@link Graph} backed by adjacency maps.
 *
 * <p>
 * Lookups of nodes and their incident edges take constant time;
 * the iteration order of nodes and edges is the order of insertion.
 * </p>
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
abstract sealed class AbstractGraph<T, L extends Comparable<? super L>> implements Graph<T, L>
        permits ImmutableGraph, MutableGraph {

    /** outgoing edges per node; the key set is the set of nodes */
    final Map<T, Set<Edge<T, L>>> outgoing = new LinkedHashMap<>();
    /** incoming edges per node; same key set as {@link #outgoing} */
    final Map<T, Set<Edge<T, L>>> incoming = new LinkedHashMap<>();
    /** number of edges */
    int edgeCount;

    AbstractGraph() {}

    // internal mutators, used by subclasses only

    boolean addNode(T node) {
        requireNonNull(node, "node");
        if (outgoing.containsKey(node)) {
            return false;
        }
        outgoing.put(node, new LinkedHashSet<>());
        incoming.put(node, new LinkedHashSet<>());
        return true;
    }

    boolean addEdge(Edge<T, L> edge) {
        requireNonNull(edge, "edge");
        requireNode(edge.from());
        requireNode(edge.to());
        if (outgoing.get(edge.from()).add(edge)) {
            incoming.get(edge.to()).add(edge);
            edgeCount++;
            return true;
        }
        return false;
    }

    boolean removeEdge(Edge<T, L> edge) {
        var out = outgoing.get(edge.from());
        if (out != null && out.remove(edge)) {
            incoming.get(edge.to()).remove(edge);
            edgeCount--;
            return true;
        }
        return false;
    }

    boolean removeNode(T node) {
        if (!outgoing.containsKey(node)) {
            return false;
        }
        for (var e : List.copyOf(outgoing.get(node))) removeEdge(e);
        for (var e : List.copyOf(incoming.get(node))) removeEdge(e);
        outgoing.remove(node);
        incoming.remove(node);
        return true;
    }

    void clearAll() {
        outgoing.clear();
        incoming.clear();
        edgeCount = 0;
    }

    T requireNode(T node) {
        requireNonNull(node, "node");
        if (!outgoing.containsKey(node)) {
            throw new IllegalArgumentException("not a node of this graph: " + node);
        }
        return node;
    }

    // queries

    @Override
    public Set<T> nodes() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(outgoing.keySet()));
    }

    @Override
    public Set<Edge<T, L>> edges() {
        var tmp = LinkedHashSet.<Edge<T, L>>newLinkedHashSet(edgeCount);
        outgoing.values().forEach(tmp::addAll);
        return Collections.unmodifiableSet(tmp);
    }

    /**
     * @return the number of edges
     */
    public int edgeCount() {
        return edgeCount;
    }

    @Override
    public boolean contains(T node) {
        return node != null && outgoing.containsKey(node);
    }

    @Override
    public int size() {
        return outgoing.size();
    }

    @Override
    public Set<Edge<T, L>> successorsOf(T from) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(outgoing.get(requireNode(from))));
    }

    @Override
    public Set<Edge<T, L>> predecessorsOf(T to) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(incoming.get(requireNode(to))));
    }

    @Override
    public Set<T> sources() {
        return nodesWithout(incoming);
    }

    @Override
    public Set<T> sinks() {
        return nodesWithout(outgoing);
    }

    private Set<T> nodesWithout(Map<T, Set<Edge<T, L>>> adjacency) {
        var tmp = new LinkedHashSet<T>();
        adjacency.forEach((n, edges) -> {
            if (edges.isEmpty()) tmp.add(n);
        });
        return Collections.unmodifiableSet(tmp);
    }

    @Override
    public Set<T> reachableFrom(T node) {
        return Collections.unmodifiableSet(traverse(requireNode(node), true));
    }

    @Override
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

    @Override
    public ImmutableGraph<T, L> subgraph(Collection<? extends T> nodes) {
        var keep = new LinkedHashSet<T>();
        for (T n : nodes) keep.add(requireNode(n));
        var edges = new ArrayList<Edge<T, L>>();
        for (T n : keep) {
            for (var e : outgoing.get(n)) {
                if (keep.contains(e.to())) edges.add(e);
            }
        }
        return ImmutableGraph.of(keep, edges);
    }

    @Override
    public Collection<Graph<T, L>> subgraphs() {
        var result = new ArrayList<Graph<T, L>>();
        var assigned = new HashSet<T>();
        for (T start : outgoing.keySet()) {
            if (assigned.contains(start)) continue;
            // undirected traversal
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

    /**
     * Kahn's algorithm.
     *
     * @return the topologically sorted nodes; contains fewer nodes than
     * the graph if and only if the graph has cycles
     */
    private List<T> kahn() {
        var inDegree = HashMap.<T, Integer>newHashMap(size());
        var ready = new ArrayDeque<T>();
        incoming.forEach((n, edges) -> {
            inDegree.put(n, edges.size());
            if (edges.isEmpty()) ready.add(n);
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

    @Override
    public boolean hasCycles() {
        return kahn().size() < size();
    }

    @Override
    public List<T> topologicalOrder() {
        var order = kahn();
        if (order.size() < size()) {
            throw new IllegalStateException("graph has cycles");
        }
        return Collections.unmodifiableList(order);
    }

    @Override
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

    @Override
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
        if (!visited.contains(to)) {
            return Optional.empty();
        }
        var edges = new ArrayDeque<Edge<T, L>>();
        for (T n = to; !n.equals(from); n = via.get(n).from()) {
            edges.addFirst(via.get(n));
        }
        var path = Path.<T, L>of(from);
        for (var e : edges) path = path.append(e);
        return Optional.of(path);
    }

    /**
     * Two graphs are equal if they contain equal nodes and equal edges,
     * regardless of mutability or insertion order.
     */
    @Override
    public boolean equals(Object o) {
        return o instanceof Graph<?, ?> g && nodes().equals(g.nodes()) && edges().equals(g.edges());
    }

    @Override
    public int hashCode() {
        return 31 * outgoing.keySet().hashCode() + edges().hashCode();
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "[nodes=" + outgoing.keySet() + ", edges=" + edges() + "]";
    }
}
