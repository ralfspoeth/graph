import org.jspecify.annotations.NullMarked;

/**
 * Graphs: directed and undirected, mutable and immutable, with labeled edges,
 * the usual algorithms, lazy traversals, path patterns, and DOT for pictures.
 *
 * <p>The whole module is null-marked: nothing is {@code null} unless declared
 * {@code @Nullable}. Edge labels may be {@code null} where the label type admits it.</p>
 *
 * <p><b>Until version 1.0, the API may change in any release</b>, also in
 * incompatible ways; see the
 * <a href="https://github.com/ralfspoeth/graph/blob/main/CHANGELOG.md">changelog</a>.</p>
 *
 * @see io.github.ralfspoeth.graph.Graph the entry point
 */
@NullMarked
module io.github.ralfspoeth.graph {
    exports io.github.ralfspoeth.graph;
    exports io.github.ralfspoeth.graph.query;
    exports io.github.ralfspoeth.graph.dot;
    exports io.github.ralfspoeth.graph.algorithms;
    requires static org.jspecify;
}