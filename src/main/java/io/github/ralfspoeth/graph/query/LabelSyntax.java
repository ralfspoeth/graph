package io.github.ralfspoeth.graph.query;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

import static java.util.Objects.requireNonNull;

/**
 * How the labels in a {@link PathPattern} are written: turns the text between
 * the brackets of {@code -[...]->} into a predicate on edge labels.
 * <p>
 * The pattern hands over the text up to the next {@code ]} or {@code |} outside
 * single quotes, without surrounding blanks and with any quotes still in it;
 * e.g. {@code member: 'a|b'} for {@code -[member: 'a|b']->}. {@code []} for any
 * label and {@code [?]} for a placeholder are handled by the pattern itself.
 * A syntax may throw an exception for text it does not understand; compiling
 * the pattern then fails with a {@link java.util.regex.PatternSyntaxException}
 * which says where.
 * </p>
 * {@snippet :
 * sealed interface Step { record Member(String name) implements Step {} record Index(int i) implements Step {} }
 *
 * // "member: 'deps'" and "index: 1", compared with equals
 * LabelSyntax<Step> steps = LabelSyntax.parsed(text -> {
 *     var kindAndValue = text.split(":", 2);
 *     return switch (kindAndValue[0].strip()) {
 *         case "member" -> new Step.Member(LabelSyntax.unquote(kindAndValue[1]));
 *         case "index" -> new Step.Index(Integer.parseInt(kindAndValue[1].strip()));
 *         default -> throw new IllegalArgumentException("expected member: 'name' or index: n");
 *     };
 * });
 * PathPattern.compile("-[member: deps]-> -[index: 1]->", steps);
 * }
 *
 * @param <L> the type of the edge labels
 */
@FunctionalInterface
public interface LabelSyntax<L extends @Nullable Object> {

    /**
     * Turns the text of a label in a pattern into a predicate on edge labels.
     *
     * @param text the text between the brackets, or between {@code |}s; never blank
     * @return the predicate an edge's label must satisfy
     * @throws RuntimeException if the text is not a label of this syntax
     */
    Predicate<? super L> matcher(String text);

    /**
     * Labels written as themselves: the text is parsed into a label, which the
     * edge labels are compared with by {@link Object#equals(Object)}.
     *
     * @param parser turns the text into a label; may return {@code null} where
     *               the label type admits it
     * @param <L>    the type of the edge labels
     * @return the syntax
     */
    static <L extends @Nullable Object> LabelSyntax<L> parsed(Function<? super String, ? extends L> parser) {
        requireNonNull(parser);
        return text -> {
            L label = parser.apply(text);
            return l -> Objects.equals(l, label);
        };
    }

    /**
     * Labels written as their names: the text, {@linkplain #unquote(String) unquoted},
     * is compared with the name of each edge label.
     *
     * @param name the name of a label; may return {@code null} for a label without a name
     * @param <L>  the type of the edge labels
     * @return the syntax
     */
    static <L extends @Nullable Object> LabelSyntax<L> names(Function<? super L, ? extends @Nullable String> name) {
        requireNonNull(name);
        return text -> {
            var n = unquote(text);
            return l -> n.equals(name.apply(l));
        };
    }

    /**
     * Labels written in a syntax of one's own, each text turned into a predicate;
     * e.g. {@code [member: *]} for any member, or {@code [km < 40]}.
     *
     * @param matcher turns the text into a predicate on edge labels
     * @param <L>     the type of the edge labels
     * @return the syntax
     */
    static <L extends @Nullable Object> LabelSyntax<L> predicates(
            Function<? super String, ? extends Predicate<? super L>> matcher) {
        requireNonNull(matcher);
        return matcher::apply;
    }

    /**
     * Removes the single quotes around a text, and undoubles the quotes within;
     * a text not in quotes is returned without surrounding blanks.
     * {@snippet :
     * LabelSyntax.unquote(" 'it''s' ");  // it's
     * LabelSyntax.unquote(" deps ");     // deps
     * }
     *
     * @param text the text
     * @return the text unquoted
     */
    static String unquote(String text) {
        var t = text.strip();
        if (t.length() >= 2 && t.startsWith("'") && t.endsWith("'")) {
            return t.substring(1, t.length() - 1).replace("''", "'");
        }
        return t;
    }
}
