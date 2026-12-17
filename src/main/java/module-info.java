import org.jspecify.annotations.NullMarked;

/**
 * Graphs: directed and undirected, mutable and immutable, with labeled edges,
 * the usual algorithms, lazy traversals, and JSON documents as graphs.
 *
 * <p>The whole module is null-marked: nothing is {@code null} unless declared
 * {@code @Nullable}. Edge labels may be {@code null} where the label type admits it.</p>
 *
 * @see io.github.ralfspoeth.graph.Graph the entry point
 */
@NullMarked
module io.github.ralfspoeth.graph {
    exports io.github.ralfspoeth.graph;
    exports io.github.ralfspoeth.graph.json;
    requires static org.jspecify;
}