package io.github.ralfspoeth.graph;

public record Arc<D, L>(D target, L label, double weight) {
}
