package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.PatternSyntaxException;

import static java.util.Objects.requireNonNull;

/**
 * A compiled pattern of routes through a graph: a regular expression over edges,
 * in the spirit of {@link java.util.regex.Pattern}. Compile it once and
 * {@linkplain #find(Graph, Object) find} the nodes it leads to from any start node
 * in any graph whose labels it understands.
 * {@snippet :
 * var org = Graph.<String, String>directed()
 *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");
 * var p = PathPattern.compile("-[manages]->+ -[mentors]->?", LabelSyntax.<String>parsed(Function.identity()));
 * p.find(org, "ann");  // [bob, cid, dev]
 * }
 *
 * <h2>Syntax</h2>
 * <table>
 * <caption>Path patterns</caption>
 * <tr><th>Pattern</th><th>Matches</th></tr>
 * <tr><td>{@code -[a]->}</td><td>an edge labeled {@code a}, forwards</td></tr>
 * <tr><td>{@code <-[a]-}</td><td>an edge labeled {@code a}, backwards: from its end to its start</td></tr>
 * <tr><td>{@code -[a]-}</td><td>an edge labeled {@code a}, either way</td></tr>
 * <tr><td>{@code -[]->}</td><td>an edge with any label</td></tr>
 * <tr><td>{@code -[a|b]->}</td><td>an edge labeled {@code a} or {@code b}</td></tr>
 * <tr><td>{@code -[?]->}</td><td>an edge whose label satisfies the next of the predicates given to {@link #compile}</td></tr>
 * <tr><td>{@code -['a|b']->}</td><td>text in single quotes may contain {@code ]} and {@code |}; {@code ''} stands for {@code '}</td></tr>
 * <tr><td><i>x y</i></td><td><i>x</i>, then <i>y</i> from where <i>x</i> ended</td></tr>
 * <tr><td><i>x</i> {@code |} <i>y</i></td><td><i>x</i> or <i>y</i></td></tr>
 * <tr><td>{@code (}<i>x</i>{@code )}</td><td><i>x</i>, as a group</td></tr>
 * <tr><td><i>x</i>{@code *}, <i>x</i>{@code +}, <i>x</i>{@code ?}</td><td><i>x</i> any number of times, at least once, at most once</td></tr>
 * <tr><td><i>x</i>{@code {n}}, <i>x</i>{@code {n,}}, <i>x</i>{@code {n,m}}</td><td><i>x</i> exactly {@code n} times, at least {@code n} times, {@code n} to {@code m} times</td></tr>
 * </table>
 * <p>
 * Blanks between the parts of a pattern are ignored. The empty pattern matches the
 * start nodes themselves.
 * </p>
 * <p>
 * What a label such as {@code a} means is up to the {@link LabelSyntax} given to
 * {@link #compile}: it gets the text up to the next {@code ]} or {@code |} outside
 * quotes, e.g. {@code member: 'deps'}, and turns it into a predicate on labels.
 * {@link LabelSyntax#parsed} parses the text into a label and compares with
 * {@code equals}; {@link LabelSyntax#names} compares the text with a name of each label.
 * </p>
 *
 * <h2>Results</h2>
 * <p>
 * The result is the set of nodes at which a route matching the whole pattern ends,
 * in the order found: nearer ones first. Every route counts, cycles included, and
 * the search always terminates: it visits each pair of a node and a position in
 * the pattern at most once, so it takes time proportional to the size of the graph
 * times the length of the pattern. In an undirected graph, forwards, backwards and
 * either way are the same.
 * </p>
 * <p>
 * A pattern is immutable, and safe for use by several threads if its predicates
 * are. Instead of compiling text, a pattern may also be built from predicates
 * with a {@link #builder()}.
 * </p>
 *
 * @param <L> the type of the edge labels the pattern understands
 */
public final class PathPattern<L extends @Nullable Object> {

    private final String pattern;
    private final Ast<L> ast;
    private final List<List<Integer>> epsilon;
    private final List<List<Move<L>>> moves;
    private final int start;
    private final int accept;

    private PathPattern(String pattern, Ast<L> ast) {
        this.pattern = pattern;
        this.ast = ast;
        var b = new Automaton<L>();
        this.start = b.newState();
        this.accept = b.newState();
        b.build(ast, start, accept);
        this.epsilon = b.epsilon.stream().map(List::copyOf).toList();
        this.moves = b.moves.stream().map(List::copyOf).toList();
    }

    /**
     * Compiles a pattern whose labels are written as the edge labels' {@code toString()},
     * see {@link LabelSyntax#names}; this suits labels such as strings and enums.
     * The pattern understands any label type, so it applies to any graph.
     * {@snippet :
     * var org = Graph.<String, String>directed()
     *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");
     * PathPattern.compile("-[manages]->+").find(org, "ann");               // [bob, cid]
     * PathPattern.compile("<-[mentors]- <-[manages]-*").find(org, "dev");  // [cid, bob, ann]
     * }
     *
     * @param pattern the pattern, see the syntax above
     * @param <L>     the type of the edge labels
     * @return the compiled pattern
     * @throws PatternSyntaxException   if the pattern is malformed
     * @throws IllegalArgumentException if the pattern has {@code ?} placeholders
     */
    public static <L extends @Nullable Object> PathPattern<L> compile(String pattern) {
        return compile(pattern, LabelSyntax.names(String::valueOf));
    }

    /**
     * Compiles a pattern.
     *
     * @param pattern    the pattern, see the syntax above
     * @param syntax     how the labels in the pattern are written
     * @param predicates the label predicates for the {@code ?} placeholders, in order
     * @param <L>        the type of the edge labels
     * @return the compiled pattern
     * @throws PatternSyntaxException   if the pattern is malformed, or the syntax
     *                                  fails on the text of a label
     * @throws IllegalArgumentException if there are more or fewer predicates than placeholders
     */
    @SafeVarargs
    public static <L extends @Nullable Object> PathPattern<L> compile(
            String pattern,
            LabelSyntax<L> syntax,
            Predicate<? super L>... predicates) {
        requireNonNull(pattern);
        requireNonNull(syntax);
        var args = List.of(predicates);
        var parser = new Parser<L>(pattern, syntax, args);
        var ast = parser.parse();
        if (parser.used < args.size()) {
            throw new IllegalArgumentException(
                    args.size() + " predicates given, but only " + parser.used + " placeholders in " + pattern);
        }
        return new PathPattern<>(pattern, ast);
    }

    /**
     * Finds the nodes at which a route matching this pattern ends, starting from
     * the given node.
     *
     * @param graph the graph
     * @param start the start node
     * @param <T>   the type of the nodes
     * @return the end nodes, nearer ones first
     * @throws IllegalArgumentException if the start node is not part of the graph
     */
    public <T> Set<T> find(Graph<T, ? extends L> graph, T start) {
        return find(graph, List.of(requireNonNull(start, "start")));
    }

    /**
     * Finds the nodes at which a route matching this pattern ends, starting from
     * any of the given nodes.
     *
     * @param graph  the graph
     * @param starts the start nodes
     * @param <T>    the type of the nodes
     * @return the end nodes, nearer ones first
     * @throws IllegalArgumentException if a start node is not part of the graph
     */
    public <T> Set<T> find(Graph<T, ? extends L> graph, Iterable<? extends T> starts) {
        requireNonNull(graph);
        record Visit<T>(T node, int state) {}
        var result = new LinkedHashSet<T>();
        var seen = new HashSet<Visit<T>>();
        var queue = new ArrayDeque<Visit<T>>();
        for (T s : starts) {
            if (!graph.contains(requireNonNull(s, "start"))) {
                throw new IllegalArgumentException("not a node of this graph: " + s);
            }
            var v = new Visit<T>(s, start);
            if (seen.add(v)) queue.add(v);
        }
        while (!queue.isEmpty()) {
            var v = queue.poll();
            if (v.state() == accept) result.add(v.node());
            for (int target : epsilon.get(v.state())) {
                var w = new Visit<>(v.node(), target);
                if (seen.add(w)) queue.add(w);
            }
            for (var move : moves.get(v.state())) {
                if (move.direction() != Direction.BACKWARD) {
                    for (var e : graph.successorsOf(v.node())) {
                        if (move.label().test(e.label())) {
                            var w = new Visit<>(e.to(), move.target());
                            if (seen.add(w)) queue.add(w);
                        }
                    }
                }
                if (move.direction() != Direction.FORWARD) {
                    for (var e : graph.predecessorsOf(v.node())) {
                        if (move.label().test(e.label())) {
                            var w = new Visit<>(e.from(), move.target());
                            if (seen.add(w)) queue.add(w);
                        }
                    }
                }
            }
        }
        return Collections.unmodifiableSet(result);
    }

    /**
     * The pattern as text: the text it was compiled from, or for a pattern
     * built with a {@link Builder}, the equivalent text with {@code ?} for each
     * predicate.
     *
     * @return the pattern as text
     */
    @Override
    public String toString() {
        return pattern;
    }

    /**
     * Starts building a pattern from predicates on labels, without any text to parse.
     * {@snippet :
     * // the names of all dependencies: -[?]-> -[]-> -[?]->
     * PathPattern<Step> depNames = PathPattern.<Step>builder()
     *         .forward(Predicate.isEqual(new Member("deps")))
     *         .forward()
     *         .forward(Predicate.isEqual(new Member("name")))
     *         .build();
     *
     * // everyone above dev: dev's mentor, then managers: <-[?]- (<-[?]-)*
     * PathPattern<String> above = PathPattern.<String>builder()
     *         .backward("mentors"::equals)
     *         .backward("manages"::equals).zeroOrMore()
     *         .build();
     * }
     *
     * @param <L> the type of the edge labels
     * @return a new, empty builder
     */
    public static <L extends @Nullable Object> Builder<L> builder() {
        return new Builder<>();
    }

    /**
     * Builds a {@link PathPattern} step by step, like writing one as text from left
     * to right: each method appends to the pattern, a repetition applies to what was
     * appended last, and {@link #or()} starts another alternative. A builder may be
     * reused; {@link #build()} takes a snapshot.
     *
     * @param <L> the type of the edge labels
     */
    public static final class Builder<L extends @Nullable Object> {

        private final List<List<Ast<L>>> alternatives = new ArrayList<>(List.of(new ArrayList<>()));

        private Builder() {}

        private List<Ast<L>> current() {
            return alternatives.getLast();
        }

        private Builder<L> step(Direction direction, Predicate<? super L> label) {
            current().add(new Ast.Step<>(direction, requireNonNull(label, "label"), label == ANY ? "" : "?"));
            return this;
        }

        /**
         * Appends an edge followed forwards, {@code -[?]->}.
         *
         * @param label the predicate the edge's label must satisfy; e.g.
         *              {@link Predicate#isEqual(Object)} for a given label
         * @return this builder
         */
        public Builder<L> forward(Predicate<? super L> label) {
            return step(Direction.FORWARD, label);
        }

        /**
         * Appends an edge with any label followed forwards, {@code -[]->}.
         *
         * @return this builder
         */
        public Builder<L> forward() {
            return step(Direction.FORWARD, ANY);
        }

        /**
         * Appends an edge followed backwards, from its end to its start, {@code <-[?]-}.
         *
         * @param label the predicate the edge's label must satisfy
         * @return this builder
         */
        public Builder<L> backward(Predicate<? super L> label) {
            return step(Direction.BACKWARD, label);
        }

        /**
         * Appends an edge with any label followed backwards, {@code <-[]-}.
         *
         * @return this builder
         */
        public Builder<L> backward() {
            return step(Direction.BACKWARD, ANY);
        }

        /**
         * Appends an edge followed either way, {@code -[?]-}.
         *
         * @param label the predicate the edge's label must satisfy
         * @return this builder
         */
        public Builder<L> either(Predicate<? super L> label) {
            return step(Direction.EITHER, label);
        }

        /**
         * Appends an edge with any label followed either way, {@code -[]-}.
         *
         * @return this builder
         */
        public Builder<L> either() {
            return step(Direction.EITHER, ANY);
        }

        /**
         * Appends a group, {@code ( ... )}, built by the given function on a fresh
         * builder; a repetition after it applies to the whole group.
         * {@snippet :
         * builder.group(g -> g.backward(manages).or().forward(mentors)).oneOrMore();  // (<-[?]- | -[?]->)+
         * }
         *
         * @param group builds the group
         * @return this builder
         */
        public Builder<L> group(Consumer<? super Builder<L>> group) {
            var inner = new Builder<L>();
            group.accept(inner);
            current().add(inner.ast());
            return this;
        }

        /**
         * Appends another pattern as a group, e.g. one compiled from text.
         *
         * @param pattern the pattern
         * @return this builder
         */
        public Builder<L> then(PathPattern<L> pattern) {
            current().add(pattern.ast);
            return this;
        }

        /**
         * Starts another alternative, {@code |}: the pattern matches what was
         * appended before or what is appended after.
         *
         * @return this builder
         */
        public Builder<L> or() {
            alternatives.add(new ArrayList<>());
            return this;
        }

        /**
         * Repeats what was appended last, {@code {min,max}}.
         *
         * @param min the least number of times
         * @param max the greatest number of times, at least {@code min}
         * @return this builder
         * @throws IllegalArgumentException if {@code min < 0} or {@code max < min}
         * @throws IllegalStateException    if nothing was appended to the current alternative
         */
        public Builder<L> repeat(int min, int max) {
            if (min < 0 || max < min) throw new IllegalArgumentException("repeat(" + min + ", " + max + ")");
            return quantify(min, max);
        }

        /**
         * Repeats what was appended last at least {@code min} times, {@code {min,}}.
         *
         * @param min the least number of times
         * @return this builder
         * @throws IllegalArgumentException if {@code min < 0}
         * @throws IllegalStateException    if nothing was appended to the current alternative
         */
        public Builder<L> atLeast(int min) {
            if (min < 0) throw new IllegalArgumentException("atLeast(" + min + ")");
            return quantify(min, -1);
        }

        /**
         * Repeats what was appended last any number of times, {@code *}.
         *
         * @return this builder
         * @throws IllegalStateException if nothing was appended to the current alternative
         */
        public Builder<L> zeroOrMore() {
            return quantify(0, -1);
        }

        /**
         * Repeats what was appended last at least once, {@code +}.
         *
         * @return this builder
         * @throws IllegalStateException if nothing was appended to the current alternative
         */
        public Builder<L> oneOrMore() {
            return quantify(1, -1);
        }

        /**
         * Makes what was appended last optional, {@code ?}.
         *
         * @return this builder
         * @throws IllegalStateException if nothing was appended to the current alternative
         */
        public Builder<L> optional() {
            return quantify(0, 1);
        }

        private Builder<L> quantify(int min, int max) {
            var items = current();
            if (items.isEmpty()) throw new IllegalStateException("nothing to repeat");
            items.add(new Ast.Repeat<>(items.removeLast(), min, max));
            return this;
        }

        private Ast<L> ast() {
            var options = alternatives.stream()
                    .map(items -> items.size() == 1 ? items.getFirst() : new Ast.Sequence<>(List.copyOf(items)))
                    .toList();
            return options.size() == 1 ? options.getFirst() : new Ast.Choice<>(options);
        }

        /**
         * @return the pattern built so far
         */
        public PathPattern<L> build() {
            var ast = ast();
            return new PathPattern<>(text(ast), ast);
        }
    }

    /** the predicate for any label; also tells {@link #text} to write {@code []} */
    private static final Predicate<Object> ANY = _ -> true;

    /** writes a pattern as text */
    private static String text(Ast<?> ast) {
        return switch (ast) {
            case Ast.Step<?> s -> switch (s.direction()) {
                case FORWARD -> "-[" + s.text() + "]->";
                case BACKWARD -> "<-[" + s.text() + "]-";
                case EITHER -> "-[" + s.text() + "]-";
            };
            case Ast.Sequence<?> s -> String.join(" ", s.items().stream()
                    .map(i -> i instanceof Ast.Choice<?> ? "(" + text(i) + ")" : text(i)).toList());
            case Ast.Choice<?> c -> String.join(" | ", c.options().stream().map(PathPattern::text).toList());
            case Ast.Repeat<?> r -> {
                var inner = r.item() instanceof Ast.Step<?> ? text(r.item()) : "(" + text(r.item()) + ")";
                yield inner + switch (r.min() + "," + r.max()) {
                    case "0,-1" -> "*";
                    case "1,-1" -> "+";
                    case "0,1" -> "?";
                    default -> r.max() < 0 ? "{" + r.min() + ",}"
                            : r.min() == r.max() ? "{" + r.min() + "}"
                            : "{" + r.min() + "," + r.max() + "}";
                };
            }
        };
    }

    // the automaton

    private enum Direction {FORWARD, BACKWARD, EITHER}

    /** a step along an edge whose label satisfies the predicate, to the target state */
    private record Move<L extends @Nullable Object>(Direction direction, Predicate<? super L> label, int target) {}

    /** the parsed pattern */
    private sealed interface Ast<L extends @Nullable Object> {
        /** {@code text}: how the label was written; empty for any label */
        record Step<L extends @Nullable Object>(Direction direction, Predicate<? super L> label, String text)
                implements Ast<L> {}

        record Sequence<L extends @Nullable Object>(List<Ast<L>> items) implements Ast<L> {}

        record Choice<L extends @Nullable Object>(List<Ast<L>> options) implements Ast<L> {}

        /** {@code max < 0}: unbounded */
        record Repeat<L extends @Nullable Object>(Ast<L> item, int min, int max) implements Ast<L> {}
    }

    /** Thompson's construction: each part of the pattern becomes states between {@code from} and {@code to} */
    private static final class Automaton<L extends @Nullable Object> {
        final List<List<Integer>> epsilon = new ArrayList<>();
        final List<List<Move<L>>> moves = new ArrayList<>();

        int newState() {
            epsilon.add(new ArrayList<>());
            moves.add(new ArrayList<>());
            return epsilon.size() - 1;
        }

        void build(Ast<L> ast, int from, int to) {
            switch (ast) {
                case Ast.Step<L> s -> moves.get(from).add(new Move<>(s.direction(), s.label(), to));
                case Ast.Sequence<L> s -> {
                    if (s.items().isEmpty()) {
                        epsilon.get(from).add(to);
                        return;
                    }
                    int current = from;
                    for (int i = 0; i < s.items().size() - 1; i++) {
                        int next = newState();
                        build(s.items().get(i), current, next);
                        current = next;
                    }
                    build(s.items().getLast(), current, to);
                }
                case Ast.Choice<L> c -> c.options().forEach(o -> build(o, from, to));
                case Ast.Repeat<L> r -> {
                    int current = from;
                    for (int i = 0; i < r.min(); i++) {
                        int next = newState();
                        build(r.item(), current, next);
                        current = next;
                    }
                    if (r.max() < 0) {
                        // a fresh state for the loop, so that it cannot be entered from elsewhere
                        int loop = newState();
                        epsilon.get(current).add(loop);
                        build(r.item(), loop, loop);
                        epsilon.get(loop).add(to);
                    } else {
                        for (int i = r.min(); i < r.max(); i++) {
                            epsilon.get(current).add(to);
                            int next = newState();
                            build(r.item(), current, next);
                            current = next;
                        }
                        epsilon.get(current).add(to);
                    }
                }
            }
        }
    }

    /** recursive descent; {@code alternatives := sequence ('|' sequence)*} */
    private static final class Parser<L extends @Nullable Object> {
        private final String src;
        private final LabelSyntax<L> syntax;
        private final List<Predicate<? super L>> predicates;
        private int pos;
        int used;

        Parser(String src, LabelSyntax<L> syntax, List<Predicate<? super L>> predicates) {
            this.src = src;
            this.syntax = syntax;
            this.predicates = predicates;
        }

        Ast<L> parse() {
            var ast = alternatives();
            skipBlanks();
            if (pos < src.length()) throw error(src.charAt(pos) == ')' ? "unmatched ')'" : "unexpected '" + src.charAt(pos) + "'");
            return ast;
        }

        private Ast<L> alternatives() {
            var options = new ArrayList<Ast<L>>();
            options.add(sequence());
            while (accept("|")) options.add(sequence());
            return options.size() == 1 ? options.getFirst() : new Ast.Choice<>(List.copyOf(options));
        }

        private Ast<L> sequence() {
            var items = new ArrayList<Ast<L>>();
            while (true) {
                skipBlanks();
                if (pos == src.length() || src.charAt(pos) == ')' || src.charAt(pos) == '|') break;
                items.add(quantified(atom()));
            }
            return items.size() == 1 ? items.getFirst() : new Ast.Sequence<>(List.copyOf(items));
        }

        private Ast<L> atom() {
            skipBlanks();
            if (accept("(")) {
                var inner = alternatives();
                if (!accept(")")) throw error("missing ')'");
                return inner;
            }
            if (accept("<-[")) {
                int begin = pos;
                var label = labels();
                var text = src.substring(begin, pos).strip();
                expect("]-");
                return new Ast.Step<>(Direction.BACKWARD, label, text);
            }
            if (accept("-[")) {
                int begin = pos;
                var label = labels();
                var text = src.substring(begin, pos).strip();
                expect("]-");
                var direction = src.startsWith(">", pos) ? Direction.FORWARD : Direction.EITHER;
                if (direction == Direction.FORWARD) pos++;
                return new Ast.Step<>(direction, label, text);
            }
            throw error("expected an edge such as -[a]->, <-[a]- or -[a]-, or '('");
        }

        private Ast<L> quantified(Ast<L> item) {
            while (true) {
                skipBlanks();
                if (accept("*")) item = new Ast.Repeat<>(item, 0, -1);
                else if (accept("+")) item = new Ast.Repeat<>(item, 1, -1);
                else if (accept("?")) item = new Ast.Repeat<>(item, 0, 1);
                else if (accept("{")) {
                    int min = number();
                    int max = min;
                    if (accept(",")) {
                        skipBlanks();
                        max = pos < src.length() && Character.isDigit(src.charAt(pos)) ? number() : -1;
                    }
                    if (!accept("}")) throw error("expected '}'");
                    if (max >= 0 && max < min) throw error("{" + min + "," + max + "}: the maximum is less than the minimum");
                    item = new Ast.Repeat<>(item, min, max);
                } else return item;
            }
        }

        private int number() {
            skipBlanks();
            int begin = pos;
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            if (begin == pos) throw error("expected a number");
            try {
                return Integer.parseInt(src, begin, pos, 10);
            } catch (NumberFormatException e) {
                throw error("number too large");
            }
        }

        /** the inside of {@code [...]}: nothing for any label, or alternatives separated by {@code |} */
        private Predicate<? super L> labels() {
            skipBlanks();
            if (src.startsWith("]", pos)) return ANY;
            var options = new ArrayList<Predicate<? super L>>();
            do options.add(label()); while (accept("|"));
            if (options.size() == 1) return options.getFirst();
            return l -> {
                for (var o : options) if (o.test(l)) return true;
                return false;
            };
        }

        /** a placeholder, or the text up to the next ] or | outside quotes, handed to the syntax */
        private Predicate<? super L> label() {
            skipBlanks();
            int begin = pos;
            boolean quoted = false;
            while (pos < src.length() && (quoted || (src.charAt(pos) != ']' && src.charAt(pos) != '|'))) {
                if (src.charAt(pos) == '\'') quoted = !quoted;
                pos++;
            }
            if (quoted) {
                pos = src.indexOf('\'', begin);
                throw error("unterminated quote");
            }
            var text = src.substring(begin, pos).strip();
            if (text.isEmpty()) {
                pos = begin;
                throw error("expected a label");
            }
            if (text.equals("?")) {
                if (used == predicates.size()) {
                    throw new IllegalArgumentException("more placeholders than the " + predicates.size()
                                                       + " predicates given in " + src);
                }
                return requireNonNull(predicates.get(used++), "predicate");
            }
            try {
                return requireNonNull(syntax.matcher(text), "the label syntax returned null");
            } catch (RuntimeException e) {
                pos = begin;
                var error = error("not a label: " + text + (e.getMessage() == null ? "" : " (" + e.getMessage() + ")"));
                error.initCause(e);
                throw error;
            }
        }

        private void expect(String s) {
            skipBlanks();
            if (!src.startsWith(s, pos)) throw error("expected '" + s + "'");
            pos += s.length();
        }

        private boolean accept(String s) {
            skipBlanks();
            if (src.startsWith(s, pos)) {
                pos += s.length();
                return true;
            }
            return false;
        }

        private void skipBlanks() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
        }

        private PatternSyntaxException error(String message) {
            return new PatternSyntaxException(message, src, pos);
        }
    }
}
