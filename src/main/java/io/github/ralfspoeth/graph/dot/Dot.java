package io.github.ralfspoeth.graph.dot;

import io.github.ralfspoeth.graph.Graph;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.function.Function;

import static java.util.Objects.requireNonNull;

/**
 * Writes graphs in the DOT language of <a href="https://graphviz.org">Graphviz</a>,
 * for a picture of a graph.
 * {@snippet :
 * var org = Graph.<String, String>directed()
 *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");
 * Dot.of(org);
 * // digraph {
 * //   n0 [label="ann"];
 * //   n1 [label="bob"];
 * //   n2 [label="cid"];
 * //   n3 [label="dev"];
 * //   n0 -> n1 [label="manages"];
 * //   n1 -> n2 [label="manages"];
 * //   n2 -> n3 [label="mentors"];
 * // }
 * Dot.of(PathPattern.compile("-[manages]->+").matcher(org).subgraph("ann"));  // just the matches
 * }
 * <p>
 * Render the text with e.g. {@code dot -Tsvg graph.dot -o graph.svg}.
 * </p>
 * <p>
 * A directed graph becomes a {@code digraph} with {@code ->}, an undirected one a
 * {@code graph} with {@code --}, each of its edges once. The nodes are numbered
 * {@code n0}, {@code n1}, ... in the order of {@link Graph#nodes()}, and their text is
 * their {@code label}, so that different nodes with the same text stay apart. An edge
 * whose label is {@code null}, or is written as {@code null}, has no {@code label}.
 * Labels are quoted, with {@code "} and {@code \} escaped and line breaks as {@code \n}.
 * </p>
 */
public final class Dot {

    private Dot() {}

    /**
     * The graph in DOT, nodes and edge labels written as their {@code toString()}.
     *
     * @param graph the graph
     * @return the DOT text
     */
    public static String of(Graph<?, ?> graph) {
        return of(graph, String::valueOf, l -> l == null ? null : String.valueOf(l));
    }

    /**
     * The graph in DOT, nodes and edge labels written by the given functions.
     *
     * @param graph the graph
     * @param node  the text of a node
     * @param label the text of an edge label; {@code null} for an edge without one
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @return the DOT text
     */
    public static <T, L extends @Nullable Object> String of(
            Graph<T, L> graph,
            Function<? super T, String> node,
            Function<? super L, ? extends @Nullable String> label) {
        var out = new StringBuilder();
        try {
            write(out, graph, node, label);
        } catch (IOException e) {
            throw new UncheckedIOException(e); // a StringBuilder does not throw
        }
        return out.toString();
    }

    /**
     * Writes the graph in DOT, nodes and edge labels written by the given functions,
     * e.g. to a file.
     *
     * @param out   where to write
     * @param graph the graph
     * @param node  the text of a node
     * @param label the text of an edge label; {@code null} for an edge without one
     * @param <T>   the type of the nodes
     * @param <L>   the type of the edge labels
     * @throws IOException if writing fails
     */
    public static <T, L extends @Nullable Object> void write(
            Appendable out,
            Graph<T, L> graph,
            Function<? super T, String> node,
            Function<? super L, ? extends @Nullable String> label) throws IOException {
        requireNonNull(out);
        requireNonNull(node);
        requireNonNull(label);
        var ids = new HashMap<T, String>();
        out.append(graph.isDirected() ? "digraph {\n" : "graph {\n");
        for (T n : graph.nodes()) {
            var id = "n" + ids.size();
            ids.put(n, id);
            out.append("  ").append(id).append(" [label=").append(quoted(requireNonNull(node.apply(n), "node text")))
                    .append("];\n");
        }
        var arrow = graph.isDirected() ? " -> " : " -- ";
        for (var e : graph.edges()) {
            out.append("  ").append(ids.get(e.from())).append(arrow).append(ids.get(e.to()));
            var text = label.apply(e.label());
            if (text != null) out.append(" [label=").append(quoted(text)).append(']');
            out.append(";\n");
        }
        out.append("}\n");
    }

    /** a DOT string: in double quotes, with {@code "} and {@code \} escaped, line breaks as {@code \n} */
    static String quoted(String text) {
        var result = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\n' -> result.append("\\n");
                case '\r' -> {
                    result.append("\\n");
                    if (i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                }
                default -> result.append(c);
            }
        }
        return result.append('"').toString();
    }
}
