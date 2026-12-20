/**
 * Graphs as text in the DOT language of Graphviz: {@link io.github.ralfspoeth.graph.dot.Dot}.
 * {@snippet :
 * Files.writeString(Path.of("org.dot"), Dot.of(org));  // then: dot -Tsvg org.dot -o org.svg
 * }
 *
 * <p>
 * This package uses the graphs of {@link io.github.ralfspoeth.graph}; those know nothing of it.
 * </p>
 */
package io.github.ralfspoeth.graph.dot;
