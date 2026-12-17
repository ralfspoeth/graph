/**
 * JSON documents of any parser as graphs.
 *
 * <p>
 * {@link io.github.ralfspoeth.graph.json.JsonTree#of(Object, java.util.function.Function, java.util.function.Function)}
 * builds a graph of {@link io.github.ralfspoeth.graph.json.JsonNode}s, one per position in the
 * document, with edges labeled by {@link io.github.ralfspoeth.graph.json.Step}s. No JSON parser is
 * needed by this package itself.
 * </p>
 */
package io.github.ralfspoeth.graph.json;
