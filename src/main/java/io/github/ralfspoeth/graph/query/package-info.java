/**
 * Queries over graphs: path patterns, regular expressions over edges with conditions on nodes.
 *
 * <ul>
 * <li>{@link io.github.ralfspoeth.graph.query.PathPattern} is a compiled pattern of routes
 * through a graph, such as {@code -[manages]->+}; it is compiled from text, or built with
 * {@link io.github.ralfspoeth.graph.query.PathPattern#builder()}, and
 * {@linkplain io.github.ralfspoeth.graph.query.PathPattern#find(io.github.ralfspoeth.graph.Graph, Object) finds}
 * the nodes at which matching routes end.</li>
 * <li>{@link io.github.ralfspoeth.graph.query.Matcher}, a pattern applied to one graph, also
 * finds the edges and paths of the matching routes.</li>
 * <li>{@link io.github.ralfspoeth.graph.query.LabelSyntax} and
 * {@link io.github.ralfspoeth.graph.query.NodeSyntax} say how the labels and node conditions
 * in a pattern's text are written, and what they match.</li>
 * </ul>
 * {@snippet :
 * var org = Graph.<String, String>directed()
 *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");
 * PathPattern.compile("-[manages]->+").find(org, "ann");  // [bob, cid]: everyone ann manages, directly or not
 * }
 *
 * <p>
 * This package uses the graphs of {@link io.github.ralfspoeth.graph}; those know nothing of it.
 * </p>
 */
package io.github.ralfspoeth.graph.query;
