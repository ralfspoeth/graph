package io.github.ralfspoeth.graph;

public non-sealed class MutableGraph<T, L> implements Graph<T, L> {

    @Override
    public MutableGraph<T, L> mutable() {
        return this;
    }

    @Override
    public ImmutableGraph<T, L> immutable() {
        throw new UnsupportedOperationException();
    }
}
