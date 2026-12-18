package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import io.github.ralfspoeth.graph.Graph.Edge;
import io.github.ralfspoeth.graph.ImmutableGraph;
import io.github.ralfspoeth.graph.Path;
import org.jspecify.annotations.Nullable;

import java.util.*;

import static java.util.Objects.requireNonNull;

/**
 * A {@link PathPattern} applied to one graph, as {@link PathPattern#matcher(Graph)} returns
 * it: finds the nodes, edges and paths of the routes matching the pattern, from given start
 * nodes, in the spirit of {@link java.util.regex.Matcher}.
 * {@snippet :
 * var org = Graph.<String, String>directed()
 *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("bob", "eve", "manages")
 *         .link("cid", "dev", "mentors");
 * var m = PathPattern.compile("-[manages]->+ -[mentors]->").matcher(org);
 * m.nodes("ann");     // [dev]: where matching routes end
 * m.edges("ann");     // ann -> bob, bob -> cid, cid -> dev: not bob -> eve, which leads to no match
 * m.subgraph("ann");  // those nodes and edges, as a graph
 * m.paths("ann");     // [ann -> bob -> cid -> dev]: one shortest path per end node
 * }
 * <p>
 * A route matches if it starts at one of the start nodes and its edges, in order,
 * match the whole pattern, with the nodes in between meeting its node conditions. Each method searches the graph anew, so the graph may
 * change between calls; the time taken is proportional to the size of the graph
 * times the length of the pattern. "Nearer" means fewer edges from a start node.
 * </p>
 *
 * @param <T> the type of the nodes
 * @param <L> the type of the edge labels
 */
public final class Matcher<T, L extends @Nullable Object> {

    private final PathPattern<? super T, ? super L> pattern;
    private final Graph<T, L> graph;

    Matcher(PathPattern<? super T, ? super L> pattern, Graph<T, L> graph) {
        this.pattern = requireNonNull(pattern);
        this.graph = requireNonNull(graph);
    }

    /**
     * @return the pattern
     */
    public PathPattern<? super T, ? super L> pattern() {
        return pattern;
    }

    /**
     * @return the graph
     */
    public Graph<T, L> graph() {
        return graph;
    }

    /**
     * The nodes at which a matching route from the start node ends.
     *
     * @param start the start node
     * @return the end nodes, nearer ones first
     * @throws IllegalArgumentException if the start node is not part of the graph
     */
    public Set<T> nodes(T start) {
        return nodes(List.of(requireNonNull(start, "start")));
    }

    /**
     * The nodes at which a matching route from any of the start nodes ends.
     *
     * @param starts the start nodes
     * @return the end nodes, nearer ones first
     * @throws IllegalArgumentException if a start node is not part of the graph
     */
    public Set<T> nodes(Iterable<? extends T> starts) {
        var search = new Search(starts, false);
        var result = new LinkedHashSet<T>();
        for (var v : search.accepted) result.add(v.node());
        return Collections.unmodifiableSet(result);
    }

    /**
     * The edges which lie on at least one matching route from the start node;
     * edges which the search followed without reaching a match do not count.
     *
     * @param start the start node
     * @return the edges, in the order the search found them
     * @throws IllegalArgumentException if the start node is not part of the graph
     */
    public Set<Edge<T, L>> edges(T start) {
        return edges(List.of(requireNonNull(start, "start")));
    }

    /**
     * The edges which lie on at least one matching route from any of the start nodes;
     * edges which the search followed without reaching a match do not count.
     *
     * @param starts the start nodes
     * @return the edges, in the order the search found them
     * @throws IllegalArgumentException if a start node is not part of the graph
     */
    public Set<Edge<T, L>> edges(Iterable<? extends T> starts) {
        var search = new Search(starts, true);
        return Collections.unmodifiableSet(search.matchedEdges(search.coReachable()));
    }

    /**
     * The part of the graph made of the matching routes from the start node:
     * their nodes, the start node included if a route starts there, and their edges.
     *
     * @param start the start node
     * @return the subgraph, directed if and only if the graph is
     * @throws IllegalArgumentException if the start node is not part of the graph
     */
    public ImmutableGraph<T, L> subgraph(T start) {
        return subgraph(List.of(requireNonNull(start, "start")));
    }

    /**
     * The part of the graph made of the matching routes from any of the start nodes:
     * their nodes, start nodes included where a route starts, and their edges.
     *
     * @param starts the start nodes
     * @return the subgraph, directed if and only if the graph is
     * @throws IllegalArgumentException if a start node is not part of the graph
     */
    public ImmutableGraph<T, L> subgraph(Iterable<? extends T> starts) {
        var search = new Search(starts, true);
        var co = search.coReachable();
        var result = graph.isDirected() ? Graph.<T, L>directed() : Graph.<T, L>undirected();
        for (var v : search.settled) {
            if (co.contains(v)) result.add(v.node());
        }
        for (var e : search.matchedEdges(co)) result.link(e);
        return result.immutable();
    }

    /**
     * One shortest matching route from the start node to each end node, in the
     * order of {@link #nodes(Object)}. An edge which the route follows backwards
     * appears in the path {@linkplain Edge#reversed() reversed}, so that the path
     * is connected.
     *
     * @param start the start node
     * @return the paths
     * @throws IllegalArgumentException if the start node is not part of the graph
     */
    public List<Path<T, L>> paths(T start) {
        return paths(List.of(requireNonNull(start, "start")));
    }

    /**
     * One shortest matching route from any of the start nodes to each end node, in
     * the order of {@link #nodes(Iterable)}; see {@link #paths(Object)}.
     *
     * @param starts the start nodes
     * @return the paths
     * @throws IllegalArgumentException if a start node is not part of the graph
     */
    public List<Path<T, L>> paths(Iterable<? extends T> starts) {
        var search = new Search(starts, false);
        var ends = new HashSet<T>();
        var result = new ArrayList<Path<T, L>>();
        for (var end : search.accepted) {
            if (!ends.add(end.node())) continue;
            var steps = new ArrayDeque<Step<T, L>>();
            for (var step = search.parent.get(end); step != null; step = search.parent.get(step.from())) {
                if (step.edge() != null) steps.addFirst(step);
            }
            var path = Path.<T, L>of(steps.isEmpty() ? end.node() : steps.getFirst().from().node());
            for (var step : steps) {
                var e = requireNonNull(step.edge());
                path = path.append(step.backwards() ? e.reversed() : e);
            }
            result.add(path);
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Whether the given path matches the whole pattern: whether its edges, in order,
     * from its first node to its last, form a matching route through the graph,
     * its nodes meeting the pattern's node conditions.
     * Each edge may be one of the graph's own, followed forwards, or one reversed,
     * followed backwards.
     *
     * @param path the path
     * @return {@code true} if the path matches
     */
    public boolean matches(Path<T, L> path) {
        var states = closure(Set.of(pattern.start), path.first());
        for (var e : path.edges()) {
            boolean forward = graph.containsEdge(e.from(), e.to(), e.label());
            boolean backward = graph.containsEdge(e.to(), e.from(), e.label());
            var next = new HashSet<Integer>();
            for (int s : states) {
                for (var move : pattern.moves.get(s)) {
                    boolean along = switch (move.direction()) {
                        case FORWARD -> forward;
                        case BACKWARD -> backward;
                        case EITHER -> forward || backward;
                    };
                    if (along && move.label().test(e.label())) next.add(move.target());
                }
            }
            if (next.isEmpty()) return false;
            states = closure(next, e.to());
        }
        return states.contains(pattern.accept);
    }

    /** the states reachable without an edge, at the given node */
    private Set<Integer> closure(Set<Integer> states, T node) {
        var result = new HashSet<>(states);
        var stack = new ArrayDeque<>(states);
        while (!stack.isEmpty()) {
            int s = stack.pop();
            for (int t : pattern.epsilon.get(s)) {
                if (result.add(t)) stack.push(t);
            }
            for (var check : pattern.checks.get(s)) {
                if (check.node().test(node) && result.add(check.target())) stack.push(check.target());
            }
        }
        return result;
    }

    // the search

    /** a node, at a position in the pattern */
    private record Visit<T>(T node, int state) {}

    /** a step of the search: along an edge, forwards or backwards, or within the pattern only */
    private record Step<T, L extends @Nullable Object>(
            Visit<T> from, Visit<T> to, @Nullable Edge<T, L> edge, boolean backwards) {}

    /**
     * Breadth-first over pairs of node and position in the pattern, counting only
     * edges: steps within the pattern go to the front of the queue (0-1 BFS), so
     * nodes are settled in the order of the number of edges from a start node.
     */
    private final class Search {
        final List<Visit<T>> settled = new ArrayList<>();
        final List<Visit<T>> accepted = new ArrayList<>();
        final Map<Visit<T>, Step<T, L>> parent = new HashMap<>();
        final List<Step<T, L>> steps = new ArrayList<>();
        private final boolean record;

        Search(Iterable<? extends T> starts, boolean record) {
            this.record = record;
            var distance = new HashMap<Visit<T>, Integer>();
            var done = new HashSet<Visit<T>>();
            var queue = new ArrayDeque<Visit<T>>();
            for (T s : starts) {
                if (!graph.contains(requireNonNull(s, "start"))) {
                    throw new IllegalArgumentException("not a node of this graph: " + s);
                }
                var v = new Visit<T>(s, pattern.start);
                if (distance.putIfAbsent(v, 0) == null) queue.add(v);
            }
            while (!queue.isEmpty()) {
                var v = queue.pollFirst();
                if (!done.add(v)) continue;
                settled.add(v);
                if (v.state() == pattern.accept) accepted.add(v);
                int d = distance.get(v);
                for (int target : pattern.epsilon.get(v.state())) {
                    relax(new Step<>(v, new Visit<>(v.node(), target), null, false), d, distance, queue);
                }
                for (var check : pattern.checks.get(v.state())) {
                    if (check.node().test(v.node())) {
                        relax(new Step<>(v, new Visit<>(v.node(), check.target()), null, false), d, distance, queue);
                    }
                }
                for (var move : pattern.moves.get(v.state())) {
                    if (move.direction() != PathPattern.Direction.BACKWARD) {
                        for (var e : graph.successorsOf(v.node())) {
                            if (move.label().test(e.label())) {
                                relax(new Step<>(v, new Visit<>(e.to(), move.target()), e, false), d, distance, queue);
                            }
                        }
                    }
                    if (move.direction() != PathPattern.Direction.FORWARD) {
                        for (var e : graph.predecessorsOf(v.node())) {
                            if (move.label().test(e.label())) {
                                relax(new Step<>(v, new Visit<>(e.from(), move.target()), e, true), d, distance, queue);
                            }
                        }
                    }
                }
            }
        }

        private void relax(Step<T, L> step, int d, Map<Visit<T>, Integer> distance, Deque<Visit<T>> queue) {
            if (record) steps.add(step);
            int weight = step.edge() == null ? 0 : 1;
            var w = step.to();
            var known = distance.get(w);
            if (known == null || d + weight < known) {
                distance.put(w, d + weight);
                parent.put(w, step);
                if (weight == 0) queue.addFirst(w);
                else queue.addLast(w);
            }
        }

        /** the visits from which an accepting visit can be reached, by the recorded steps backwards */
        Set<Visit<T>> coReachable() {
            var into = new HashMap<Visit<T>, List<Step<T, L>>>();
            for (var s : steps) into.computeIfAbsent(s.to(), _ -> new ArrayList<>()).add(s);
            var result = new HashSet<>(accepted);
            var stack = new ArrayDeque<>(accepted);
            while (!stack.isEmpty()) {
                for (var s : into.getOrDefault(stack.pop(), List.of())) {
                    if (result.add(s.from())) stack.push(s.from());
                }
            }
            return result;
        }

        /** the edges of the steps leading to a visit from which an accepting visit can be reached */
        Set<Edge<T, L>> matchedEdges(Set<Visit<T>> co) {
            var result = new LinkedHashSet<Edge<T, L>>();
            for (var s : steps) {
                var e = s.edge();
                if (e != null && co.contains(s.to())
                    && (graph.isDirected() || !result.contains(e.reversed()))) {
                    result.add(e);
                }
            }
            return result;
        }
    }
}
