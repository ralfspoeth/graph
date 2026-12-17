package io.github.ralfspoeth.graph;

import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static java.util.Objects.requireNonNull;

/**
 * Lazy traversals of any structure given by a successor function, without
 * building a {@link Graph} first.
 *
 * <p>
 * Each traversal returns a {@link Stream} that computes its nodes on demand: the
 * successor function is called for a node only once the traversal has to move
 * beyond that node. So a search may stop early, and the structure may even be infinite:
 * </p>
 * {@snippet :
 * // the first file named "pom.xml" below the current directory
 * Optional<File> pom = Traversal.<File>ofTree(f -> f.isDirectory() ? List.of(f.listFiles()) : List.of())
 *         .breadthFirst(new File("."))
 *         .filter(f -> f.getName().equals("pom.xml"))
 *         .findFirst();
 * }
 *
 * <p>
 * A traversal made by {@link #of(Function)} visits each node once, compared by
 * {@link Object#equals(Object) equality}, and so terminates on cyclic structures
 * as long as finitely many nodes are reachable.
 * One made by {@link #ofTree(Function)} keeps no record of visited nodes: it is
 * cheaper, and visits equal nodes reachable along different routes separately,
 * but it never terminates on a cycle.
 * </p>
 *
 * <p>
 * Nodes must not be {@code null}; the successor function may return {@code null}
 * for a node without successors.
 * </p>
 *
 * @param <T> the type of the nodes
 * @see Graph#traversal()
 */
public final class Traversal<T> {

    private final Function<? super T, ? extends @Nullable Iterable<? extends T>> successors;
    private final boolean tree;

    private Traversal(Function<? super T, ? extends @Nullable Iterable<? extends T>> successors, boolean tree) {
        this.successors = requireNonNull(successors);
        this.tree = tree;
    }

    /**
     * Traverses a graph-like structure, visiting each node once.
     *
     * @param successors the direct successors of a node; may return {@code null} for none
     * @param <T>        the type of the nodes
     * @return the traversal
     */
    public static <T> Traversal<T> of(Function<? super T, ? extends @Nullable Iterable<? extends T>> successors) {
        return new Traversal<>(successors, false);
    }

    /**
     * Traverses a tree-like structure, where each node is reachable along one route
     * only. Equal nodes reachable along different routes are visited separately.
     * The structure must not contain cycles, or the traversal never ends.
     *
     * @param successors the children of a node; may return {@code null} for none
     * @param <T>        the type of the nodes
     * @return the traversal
     */
    public static <T> Traversal<T> ofTree(Function<? super T, ? extends @Nullable Iterable<? extends T>> successors) {
        return new Traversal<>(successors, true);
    }

    /**
     * @param start the node to start from
     * @return the start node, then its successors, then theirs, and so on, level by level
     */
    public Stream<T> breadthFirst(T start) {
        return breadthFirst(List.of(start));
    }

    /**
     * @param starts the nodes to start from
     * @return the start nodes, then their successors, then theirs, and so on, level by level
     */
    public Stream<T> breadthFirst(Iterable<? extends T> starts) {
        return stream(new BreadthFirst(starts));
    }

    /**
     * @param start the node to start from
     * @return the nodes depth first, each before its successors
     */
    public Stream<T> depthFirstPreOrder(T start) {
        return depthFirstPreOrder(List.of(start));
    }

    /**
     * @param starts the nodes to start from
     * @return the nodes depth first, each before its successors
     */
    public Stream<T> depthFirstPreOrder(Iterable<? extends T> starts) {
        return stream(new PreOrder(starts));
    }

    /**
     * @param start the node to start from
     * @return the nodes depth first, each after its successors
     */
    public Stream<T> depthFirstPostOrder(T start) {
        return depthFirstPostOrder(List.of(start));
    }

    /**
     * @param starts the nodes to start from
     * @return the nodes depth first, each after its successors
     */
    public Stream<T> depthFirstPostOrder(Iterable<? extends T> starts) {
        return stream(new PostOrder(starts));
    }

    // implementation

    private static <E> Stream<E> stream(Iterator<E> iterator) {
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(iterator,
                Spliterator.ORDERED | Spliterator.NONNULL), false);
    }

    private Iterator<? extends T> successorsOf(T node) {
        var result = successors.apply(node);
        return result == null ? Collections.emptyIterator() : result.iterator();
    }

    /** an iterator which computes its next element on demand; {@code null} marks the end */
    private abstract class Lazy implements Iterator<T> {
        private final @Nullable Set<T> visited = tree ? null : new HashSet<>();
        private @Nullable T next;
        private boolean computed;

        abstract @Nullable T computeNext();

        /** whether the node is to be visited, i.e. not visited before */
        boolean firstVisit(T node) {
            requireNonNull(node, "node");
            return visited == null || visited.add(node);
        }

        /** the next node of the iterator to be visited, or {@code null} */
        @Nullable T nextToVisit(Iterator<? extends T> nodes) {
            while (nodes.hasNext()) {
                T n = nodes.next();
                if (firstVisit(n)) return n;
            }
            return null;
        }

        @Override
        public boolean hasNext() {
            if (!computed) {
                next = computeNext();
                computed = true;
            }
            return next != null;
        }

        @Override
        public T next() {
            if (!hasNext()) throw new NoSuchElementException();
            computed = false;
            return requireNonNull(next);
        }
    }

    /** a queue of sibling iterators; a node's successors are fetched when moving on from it */
    private final class BreadthFirst extends Lazy {
        private final Deque<Iterator<? extends T>> queue = new ArrayDeque<>();
        private @Nullable T toExpand;

        BreadthFirst(Iterable<? extends T> starts) {
            queue.add(starts.iterator());
        }

        @Override
        @Nullable T computeNext() {
            if (toExpand != null) {
                queue.add(successorsOf(toExpand));
                toExpand = null;
            }
            while (!queue.isEmpty()) {
                T n = nextToVisit(queue.peek());
                if (n != null) return toExpand = n;
                queue.poll();
            }
            return null;
        }
    }

    /** a stack of sibling iterators; a node's successors are fetched when moving on from it */
    private final class PreOrder extends Lazy {
        private final Deque<Iterator<? extends T>> stack = new ArrayDeque<>();
        private @Nullable T toExpand;

        PreOrder(Iterable<? extends T> starts) {
            stack.push(starts.iterator());
        }

        @Override
        @Nullable T computeNext() {
            if (toExpand != null) {
                stack.push(successorsOf(toExpand));
                toExpand = null;
            }
            while (!stack.isEmpty()) {
                T n = nextToVisit(stack.peek());
                if (n != null) return toExpand = n;
                stack.pop();
            }
            return null;
        }
    }

    /** a stack of nodes with their remaining successors; a node is emitted once these are done */
    private final class PostOrder extends Lazy {
        private record Frame<N>(N node, Iterator<? extends N> successors) {}

        private final Iterator<? extends T> starts;
        private final Deque<Frame<T>> stack = new ArrayDeque<>();

        PostOrder(Iterable<? extends T> starts) {
            this.starts = starts.iterator();
        }

        @Override
        @Nullable T computeNext() {
            while (true) {
                if (stack.isEmpty()) {
                    T start = nextToVisit(starts);
                    if (start == null) return null;
                    stack.push(new Frame<>(start, successorsOf(start)));
                }
                var top = stack.peek();
                T child = nextToVisit(top.successors());
                if (child != null) {
                    stack.push(new Frame<>(child, successorsOf(child)));
                } else {
                    stack.pop();
                    return top.node();
                }
            }
        }
    }
}
