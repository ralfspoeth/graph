package io.github.ralfspoeth.graph;

import io.github.ralfspoeth.graph.Graph.Edge;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;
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
 * var p = PathPattern.<String>compile("-[manages]->+ -[mentors]->?", Function.identity());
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
 * <tr><td>{@code -['a b']->}</td><td>a label which is not a plain word; {@code ''} stands for {@code '}</td></tr>
 * <tr><td><i>x y</i></td><td><i>x</i>, then <i>y</i> from where <i>x</i> ended</td></tr>
 * <tr><td><i>x</i> {@code |} <i>y</i></td><td><i>x</i> or <i>y</i></td></tr>
 * <tr><td>{@code (}<i>x</i>{@code )}</td><td><i>x</i>, as a group</td></tr>
 * <tr><td><i>x</i>{@code *}, <i>x</i>{@code +}, <i>x</i>{@code ?}</td><td><i>x</i> any number of times, at least once, at most once</td></tr>
 * <tr><td><i>x</i>{@code {n}}, <i>x</i>{@code {n,}}, <i>x</i>{@code {n,m}}</td><td><i>x</i> exactly {@code n} times, at least {@code n} times, {@code n} to {@code m} times</td></tr>
 * </table>
 * <p>
 * A plain word is a sequence of letters, digits and the characters {@code _ . $ -}.
 * Blanks between the parts of a pattern are ignored. The empty pattern matches the
 * start nodes themselves.
 * </p>
 * <p>
 * Names in brackets are compared with the text which the name function given to
 * {@link #compile} returns for a label; e.g. {@link Function#identity()} for string
 * labels, {@link String#valueOf(Object)} for enums, or a function picking a field
 * of a record. A label for which it returns {@code null} has no name.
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
 * A compiled pattern is immutable, and safe for use by several threads if its
 * name function and predicates are.
 * </p>
 *
 * @param <L> the type of the edge labels the pattern understands
 */
public final class PathPattern<L extends @Nullable Object> {

    private final String pattern;
    private final List<List<Integer>> epsilon;
    private final List<List<Move<L>>> moves;
    private final int start;
    private final int accept;

    private PathPattern(String pattern, Ast<L> ast) {
        this.pattern = pattern;
        var b = new Builder<L>();
        this.start = b.newState();
        this.accept = b.newState();
        b.build(ast, start, accept);
        this.epsilon = b.epsilon.stream().map(List::copyOf).toList();
        this.moves = b.moves.stream().map(List::copyOf).toList();
    }

    /**
     * Compiles a pattern.
     *
     * @param pattern    the pattern, see the syntax above
     * @param name       the name of a label, compared with the names in the pattern;
     *                   may return {@code null} for a label without a name
     * @param predicates the label predicates for the {@code ?} placeholders, in order
     * @param <L>        the type of the edge labels
     * @return the compiled pattern
     * @throws PatternSyntaxException   if the pattern is malformed
     * @throws IllegalArgumentException if there are more or fewer predicates than placeholders
     */
    @SafeVarargs
    public static <L extends @Nullable Object> PathPattern<L> compile(
            String pattern,
            Function<? super L, ? extends @Nullable String> name,
            Predicate<? super L>... predicates) {
        requireNonNull(pattern);
        requireNonNull(name);
        var args = List.of(predicates);
        var parser = new Parser<L>(pattern, name, args);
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
     * @return the pattern this was compiled from
     */
    @Override
    public String toString() {
        return pattern;
    }

    // the automaton

    private enum Direction {FORWARD, BACKWARD, EITHER}

    /** a step along an edge whose label satisfies the predicate, to the target state */
    private record Move<L extends @Nullable Object>(Direction direction, Predicate<? super L> label, int target) {}

    /** the parsed pattern */
    private sealed interface Ast<L extends @Nullable Object> {
        record Step<L extends @Nullable Object>(Direction direction, Predicate<? super L> label) implements Ast<L> {}

        record Sequence<L extends @Nullable Object>(List<Ast<L>> items) implements Ast<L> {}

        record Choice<L extends @Nullable Object>(List<Ast<L>> options) implements Ast<L> {}

        /** {@code max < 0}: unbounded */
        record Repeat<L extends @Nullable Object>(Ast<L> item, int min, int max) implements Ast<L> {}
    }

    /** Thompson's construction: each part of the pattern becomes states between {@code from} and {@code to} */
    private static final class Builder<L extends @Nullable Object> {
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
        private final Function<? super L, ? extends @Nullable String> name;
        private final List<Predicate<? super L>> predicates;
        private int pos;
        int used;

        Parser(String src, Function<? super L, ? extends @Nullable String> name, List<Predicate<? super L>> predicates) {
            this.src = src;
            this.name = name;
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
                var label = labels();
                expect("]-");
                return new Ast.Step<>(Direction.BACKWARD, label);
            }
            if (accept("-[")) {
                var label = labels();
                expect("]-");
                var direction = src.startsWith(">", pos) ? Direction.FORWARD : Direction.EITHER;
                if (direction == Direction.FORWARD) pos++;
                return new Ast.Step<>(direction, label);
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
            if (src.startsWith("]", pos)) return _ -> true;
            var options = new ArrayList<Predicate<? super L>>();
            do options.add(label()); while (accept("|"));
            if (options.size() == 1) return options.getFirst();
            return l -> {
                for (var o : options) if (o.test(l)) return true;
                return false;
            };
        }

        private Predicate<? super L> label() {
            skipBlanks();
            if (accept("?")) {
                if (used == predicates.size()) {
                    throw new IllegalArgumentException("more placeholders than the " + predicates.size()
                                                       + " predicates given in " + src);
                }
                return requireNonNull(predicates.get(used++), "predicate");
            }
            String text = src.startsWith("'", pos) ? quoted() : word();
            return l -> text.equals(name.apply(l));
        }

        private String quoted() {
            int begin = pos++;
            var sb = new StringBuilder();
            while (true) {
                if (pos == src.length()) {
                    pos = begin;
                    throw error("unterminated quote");
                }
                char c = src.charAt(pos++);
                if (c == '\'') {
                    if (src.startsWith("'", pos)) {
                        sb.append('\'');
                        pos++;
                    } else return sb.toString();
                } else sb.append(c);
            }
        }

        private String word() {
            int begin = pos;
            while (pos < src.length() && isWordChar(src.charAt(pos))) pos++;
            if (begin == pos) throw error("expected a label: a word, a quoted name, or '?'");
            return src.substring(begin, pos);
        }

        private static boolean isWordChar(char c) {
            return Character.isLetterOrDigit(c) || c == '_' || c == '.' || c == '$' || c == '-';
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
