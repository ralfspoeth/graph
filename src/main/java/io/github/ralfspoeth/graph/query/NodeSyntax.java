package io.github.ralfspoeth.graph.query;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import static java.util.Objects.requireNonNull;

/**
 * How the node conditions in a {@link PathPattern} are written: turns the text between
 * the parentheses of {@code (...)} into a predicate on nodes.
 * <p>
 * The pattern hands over the text up to the next {@code )} or {@code |} outside
 * single quotes, without surrounding blanks and with any quotes still in it;
 * e.g. {@code age > 40} for {@code (age > 40)}. A syntax may throw an exception
 * for text it does not understand; compiling the pattern then fails with a
 * {@link java.util.regex.PatternSyntaxException} which says where. The text never
 * starts with an edge or {@code (}, which would make a group.
 * </p>
 * {@snippet :
 * record Person(String name, int age) {}
 *
 * // "ann" for a name, "> 40" for an age
 * NodeSyntax<Person> people = text -> {
 *     if (text.startsWith(">")) {
 *         int age = Integer.parseInt(text.substring(1).strip());  // a typo fails in compile, not later in find
 *         return p -> p.age() > age;
 *     }
 *     var name = LabelSyntax.unquote(text);
 *     return p -> p.name().equals(name);
 * };
 * PathPattern.compile("(ann) -[manages]->+ (> 40)", people, LabelSyntax.names(String::valueOf));
 * }
 *
 * @param <T> the type of the nodes
 * @see LabelSyntax
 */
@FunctionalInterface
public interface NodeSyntax<T> {

    /**
     * Turns the text of a node condition in a pattern into a predicate on nodes.
     *
     * @param text the text between the parentheses, or between {@code |}s; never blank
     * @return the predicate a node must satisfy
     * @throws RuntimeException if the text is not a node condition of this syntax
     */
    Predicate<? super T> matcher(String text);

    /**
     * Nodes written as themselves: the text is parsed into a node, which the
     * nodes are compared with by {@link Object#equals(Object)}.
     *
     * @param parser turns the text into a node
     * @param <T>    the type of the nodes
     * @return the syntax
     */
    static <T> NodeSyntax<T> parsed(Function<? super String, ? extends T> parser) {
        requireNonNull(parser);
        return text -> {
            T node = parser.apply(text);
            return n -> Objects.equals(n, node);
        };
    }

    /**
     * Nodes written as their names: the text, {@linkplain LabelSyntax#unquote(String) unquoted},
     * is compared with the name of each node. {@code names(String::valueOf)} is the syntax
     * of {@link PathPattern#compile(String)}.
     *
     * @param name the name of a node; may return {@code null} for a node without a name
     * @param <T>  the type of the nodes
     * @return the syntax
     */
    static <T> NodeSyntax<T> names(Function<? super T, ? extends @Nullable String> name) {
        requireNonNull(name);
        return text -> {
            var n = LabelSyntax.unquote(text);
            return t -> n.equals(name.apply(t));
        };
    }

    /**
     * Node conditions written in a syntax of one's own, each text turned into a predicate;
     * e.g. {@code (age > 40)}.
     *
     * @param matcher turns the text into a predicate on nodes
     * @param <T>     the type of the nodes
     * @return the syntax
     */
    static <T> NodeSyntax<T> predicates(Function<? super String, ? extends Predicate<? super T>> matcher) {
        requireNonNull(matcher);
        return matcher::apply;
    }
}
