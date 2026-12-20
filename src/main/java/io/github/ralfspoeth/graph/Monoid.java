package io.github.ralfspoeth.graph;

import java.util.function.BinaryOperator;

import static java.util.Objects.requireNonNull;

/**
 * How values of type {@code W} combine: an associative {@link #combine(Object, Object)}
 * with a neutral {@link #identity()}, as for {@link java.util.stream.Stream#reduce(Object, BinaryOperator)}.
 * {@link Path#weight(java.util.function.Function, Monoid)} uses it to add up the weights
 * of a path; a {@link Weight}, which adds an order, is one.
 * {@snippet :
 * path.weight(Road::km, Weights.doubles());                        // the length of the path
 * path.weight(Road::km, Monoid.of(0d, Math::max));                 // its longest road
 * path.weight(r -> List.of(r.name()), Monoid.of(List.of(), (a, b) ->
 *         Stream.concat(a.stream(), b.stream()).toList()));        // the names of its roads
 * }
 *
 * <p>
 * Implementations must satisfy, for all {@code a}, {@code b} and {@code c}:
 * {@code combine(identity(), a)} and {@code combine(a, identity())} equal {@code a}, and
 * {@code combine(combine(a, b), c)} equals {@code combine(a, combine(b, c))}.
 * </p>
 *
 * @param <W> the type of the values
 */
public interface Monoid<W> {

    /**
     * @return the neutral element of {@link #combine(Object, Object)}, e.g. the weight of an empty path
     */
    W identity();

    /**
     * @param a a value
     * @param b another value
     * @return {@code a} and {@code b} combined, e.g. the weight of a path and that of the next edge
     */
    W combine(W a, W b);

    /**
     * Creates a monoid from its parts.
     *
     * @param identity the neutral element
     * @param combine  the associative operation
     * @param <W>      the type of the values
     * @return the monoid
     */
    static <W> Monoid<W> of(W identity, BinaryOperator<W> combine) {
        requireNonNull(identity);
        requireNonNull(combine);
        return new Monoid<>() {
            @Override
            public W identity() {
                return identity;
            }

            @Override
            public W combine(W a, W b) {
                return combine.apply(a, b);
            }
        };
    }
}
