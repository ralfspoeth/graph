package io.github.ralfspoeth.graph;

public final class ImmutableGraph<T, L> implements Graph<T, L>  {
    @Override
    public ImmutableGraph<T, L> immutable () {
        return this;
    }

    @Override
    public MutableGraph<T, L> mutable() {
        throw new UnsupportedOperationException();
    }
}
