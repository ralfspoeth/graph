/**
 * Directed and undirected graphs with labeled edges.
 *
 * <ul>
 * <li>{@link io.github.ralfspoeth.graph.Graph} is the read-only API and the entry point:
 * {@link io.github.ralfspoeth.graph.Graph#directed()} and
 * {@link io.github.ralfspoeth.graph.Graph#undirected()} start a
 * {@link io.github.ralfspoeth.graph.MutableGraph}, which builds an
 * {@link io.github.ralfspoeth.graph.ImmutableGraph} with
 * {@link io.github.ralfspoeth.graph.MutableGraph#immutable()}.</li>
 * <li>{@link io.github.ralfspoeth.graph.Path} is a path through a graph, as found by
 * {@link io.github.ralfspoeth.graph.Graph#paths(Object, Object)} and the shortest-path methods.</li>
 * <li>{@link io.github.ralfspoeth.graph.Weights} describes how weights of any type, read from
 * the edge labels, add up and compare.</li>
 * <li>{@link io.github.ralfspoeth.graph.Traversal} walks any structure given by a successor
 * function, lazily, without building a graph.</li>
 * </ul>
 */
package io.github.ralfspoeth.graph;
