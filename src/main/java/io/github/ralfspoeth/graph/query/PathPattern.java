package io.github.ralfspoeth.graph.query;

import io.github.ralfspoeth.graph.Graph;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.PatternSyntaxException;

import static java.util.Objects.requireNonNull;

/**
 * A compiled pattern of routes through a graph: a regular expression over edges,
 * and conditions on the nodes in between, in the spirit of {@link java.util.regex.Pattern}. Compile it once and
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
 * <tr><td>{@code (n)}</td><td>no edge, but a condition on the node reached so far, e.g. that it is named {@code n}</td></tr>
 * <tr><td>{@code (n|m)}</td><td>the node meets {@code n} or {@code m}; quotes as in labels, e.g. {@code ('a b')}</td></tr>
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
 * Parentheses hold a group if what is inside starts with an edge, {@code (} or
 * {@code |}, or is empty; otherwise they hold a node condition. A node condition
 * consumes no edge: {@code (ann) -[manages]->+} starts only at {@code ann},
 * {@code -[]->+ (dev)} ends only at {@code dev}, and
 * {@code -[manages]-> (bob|cid) -[manages]->} passes through {@code bob} or {@code cid}.
 * What a node condition such as {@code n} means is up to the {@link NodeSyntax} given to
 * {@link #compile(String, NodeSyntax, LabelSyntax, Predicate[])}, much as for labels below;
 * the other ways to compile compare the text with the nodes' {@code toString()}.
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
 * @param <T> the type of the nodes the pattern understands
 * @param <L> the type of the edge labels the pattern understands
 */
public final class PathPattern<T, L extends @Nullable Object> {

    private final String pattern;
    private final Ast<T, L> ast;
    // the automaton, read by Matcher
    final List<List<Integer>> epsilon;
    final List<List<Check<T>>> checks;
    final List<List<Move<L>>> moves;
    final int start;
    final int accept;

    private PathPattern(String pattern, Ast<T, L> ast) {
        this.pattern = pattern;
        this.ast = ast;
        var b = new Automaton<T, L>();
        this.start = b.newState();
        this.accept = b.newState();
        b.build(ast, start, accept);
        this.epsilon = b.epsilon.stream().map(List::copyOf).toList();
        this.checks = b.checks.stream().map(List::copyOf).toList();
        this.moves = b.moves.stream().map(List::copyOf).toList();
    }

    /**
     * Compiles a pattern whose labels are written as the edge labels' {@code toString()},
     * see {@link LabelSyntax#names}; this suits labels such as strings and enums.
     * The pattern understands any label type, so it applies to any graph.
     * Node conditions, as in all compiled patterns, compare with the nodes' {@code toString()}.
     * {@snippet :
     * var org = Graph.<String, String>directed()
     *         .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");
     * PathPattern.compile("-[manages]->+").find(org, "ann");               // [bob, cid]
     * PathPattern.compile("<-[mentors]- <-[manages]-*").find(org, "dev");  // [cid, bob, ann]
     * PathPattern.compile("-[manages]->+ (cid)").find(org, "ann");         // [cid]
     * }
     *
     * @param pattern the pattern, see the syntax above
     * @param <T>     the type of the nodes
     * @param <L>     the type of the edge labels
     * @return the compiled pattern
     * @throws PatternSyntaxException   if the pattern is malformed
     * @throws IllegalArgumentException if the pattern has {@code ?} placeholders
     */
    public static <T, L extends @Nullable Object> PathPattern<T, L> compile(String pattern) {
        return compile(pattern, LabelSyntax.names(String::valueOf));
    }

    /**
     * Compiles a pattern. Node conditions compare with the nodes' {@code toString()},
     * see {@link NodeSyntax#names}.
     *
     * @param pattern    the pattern, see the syntax above
     * @param syntax     how the labels in the pattern are written
     * @param predicates the label predicates for the {@code ?} placeholders, in order
     * @param <T>        the type of the nodes
     * @param <L>        the type of the edge labels
     * @return the compiled pattern
     * @throws PatternSyntaxException   if the pattern is malformed, or the syntax
     *                                  fails on the text of a label
     * @throws IllegalArgumentException if there are more or fewer predicates than placeholders
     */
    @SafeVarargs
    public static <T, L extends @Nullable Object> PathPattern<T, L> compile(
            String pattern,
            LabelSyntax<L> syntax,
            Predicate<? super L>... predicates) {
        requireNonNull(pattern);
        requireNonNull(syntax);
        var args = List.of(predicates);
        return compile(pattern, NodeSyntax.names(String::valueOf), syntax, predicates);
    }

    /**
     * Compiles a pattern with node conditions of a syntax of one's own.
     * <p>
     * A syntax written as a lambda right in the call, followed by predicates, can leave
     * the compiler unable to tell this method from {@link #compile(String, LabelSyntax, Predicate[])};
     * a variable or a factory such as {@link NodeSyntax#names} for the syntaxes avoids that.
     * </p>
     * {@snippet :
     * record Person(String name, int age) {}
     * NodeSyntax<Person> people = text -> {
     *     if (text.startsWith(">")) {
     *         int age = Integer.parseInt(text.substring(1).strip());  // a typo fails in compile, not later in find
     *         return p -> p.age() > age;
     *     }
     *     var name = LabelSyntax.unquote(text);
     *     return p -> p.name().equals(name);
     * };
     * // whom ann manages, directly or not, who are older than 40
     * PathPattern.compile("(ann) -[manages]->+ (> 40)", people, LabelSyntax.names(String::valueOf));
     * }
     *
     * @param pattern    the pattern, see the syntax above
     * @param nodes      how the node conditions in the pattern are written
     * @param labels     how the labels in the pattern are written
     * @param predicates the label predicates for the {@code ?} placeholders, in order
     * @param <T>        the type of the nodes
     * @param <L>        the type of the edge labels
     * @return the compiled pattern
     * @throws PatternSyntaxException   if the pattern is malformed, or a syntax
     *                                  fails on the text of a node condition or label
     * @throws IllegalArgumentException if there are more or fewer predicates than placeholders
     */
    @SafeVarargs
    public static <T, L extends @Nullable Object> PathPattern<T, L> compile(
            String pattern,
            NodeSyntax<T> nodes,
            LabelSyntax<L> labels,
            Predicate<? super L>... predicates) {
        requireNonNull(pattern);
        requireNonNull(nodes);
        requireNonNull(labels);
        var args = List.of(predicates);
        var parser = new Parser<T, L>(pattern, nodes, labels, args);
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
     * @param <N>   the type of the graph's nodes, which this pattern understands
     * @return the end nodes, nearer ones first
     * @throws IllegalArgumentException if the start node is not part of the graph
     */
    public <N extends T> Set<N> find(Graph<N, ? extends L> graph, N start) {
        return find(graph, List.of(requireNonNull(start, "start")));
    }

    /**
     * Finds the nodes at which a route matching this pattern ends, starting from
     * any of the given nodes.
     *
     * @param graph  the graph
     * @param starts the start nodes
     * @param <N>    the type of the graph's nodes, which this pattern understands
     * @return the end nodes, nearer ones first
     * @throws IllegalArgumentException if a start node is not part of the graph
     * @see #matcher(Graph)
     */
    public <N extends T> Set<N> find(Graph<N, ? extends L> graph, Iterable<? extends N> starts) {
        return matcher(graph).nodes(starts);
    }

    /**
     * A matcher of this pattern on the given graph, which finds not only the nodes
     * at which matching routes end, but also their edges and paths.
     * {@snippet :
     * var m = PathPattern.compile("-[manages]->+ -[mentors]->").matcher(org);
     * m.nodes("ann");     // where matching routes end, as find does
     * m.edges("ann");     // the edges on matching routes
     * m.subgraph("ann");  // both, as a graph
     * m.paths("ann");     // one shortest matching path per end node
     * }
     *
     * @param graph the graph
     * @param <N>   the type of the graph's nodes, which this pattern understands
     * @param <M>   the type of the graph's labels, which this pattern understands
     * @return the matcher
     */
    public <N extends T, M extends L> Matcher<N, M> matcher(Graph<N, M> graph) {
        return new Matcher<>(this, graph);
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
     * Starts building a pattern from predicates on labels and nodes, without any text to parse.
     * {@snippet :
     * // the names of all dependencies: -[?]-> -[]-> -[?]->
     * PathPattern<JsonNode, Step> depNames = PathPattern.<JsonNode, Step>builder()
     *         .forward(Predicate.isEqual(new Member("deps")))
     *         .forward()
     *         .forward(Predicate.isEqual(new Member("name")))
     *         .build();
     *
     * // everyone above dev: dev's mentor, then managers: <-[?]- (<-[?]-)*
     * PathPattern<String, String> above = PathPattern.<String, String>builder()
     *         .backward("mentors"::equals)
     *         .backward("manages"::equals).zeroOrMore()
     *         .build();
     *
     * // whom ann manages through someone whose name has three letters: (?) -[?]-> (?) -[?]->
     * PathPattern<String, String> viaShortName = PathPattern.<String, String>builder()
     *         .node("ann"::equals)
     *         .forward("manages"::equals).node(name -> name.length() == 3).forward("manages"::equals)
     *         .build();
     * }
     *
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     * @return a new, empty builder
     */
    public static <T, L extends @Nullable Object> Builder<T, L> builder() {
        return new Builder<>();
    }

    /**
     * Builds a {@link PathPattern} step by step, like writing one as text from left
     * to right: each method appends to the pattern, a repetition applies to what was
     * appended last, and {@link #or()} starts another alternative. A builder may be
     * reused; {@link #build()} takes a snapshot.
     *
     * @param <T> the type of the nodes
     * @param <L> the type of the edge labels
     */
    public static final class Builder<T, L extends @Nullable Object> {

        private final List<List<Ast<T, L>>> alternatives = new ArrayList<>(List.of(new ArrayList<>()));

        private Builder() {}

        private List<Ast<T, L>> current() {
            return alternatives.getLast();
        }

        /**
         * Appends a condition on the node reached so far, {@code (?)}; it consumes no edge.
         * At the start of a pattern it selects start nodes, at the end end nodes.
         *
         * @param condition the predicate the node must satisfy
         * @return this builder
         */
        public Builder<T, L> node(Predicate<? super T> condition) {
            current().add(new Ast.Node<>(requireNonNull(condition, "condition"), "?"));
            return this;
        }

        private Builder<T, L> step(Direction direction, Predicate<? super L> label) {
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
        public Builder<T, L> forward(Predicate<? super L> label) {
            return step(Direction.FORWARD, label);
        }

        /**
         * Appends an edge with any label followed forwards, {@code -[]->}.
         *
         * @return this builder
         */
        public Builder<T, L> forward() {
            return step(Direction.FORWARD, ANY);
        }

        /**
         * Appends an edge followed backwards, from its end to its start, {@code <-[?]-}.
         *
         * @param label the predicate the edge's label must satisfy
         * @return this builder
         */
        public Builder<T, L> backward(Predicate<? super L> label) {
            return step(Direction.BACKWARD, label);
        }

        /**
         * Appends an edge with any label followed backwards, {@code <-[]-}.
         *
         * @return this builder
         */
        public Builder<T, L> backward() {
            return step(Direction.BACKWARD, ANY);
        }

        /**
         * Appends an edge followed either way, {@code -[?]-}.
         *
         * @param label the predicate the edge's label must satisfy
         * @return this builder
         */
        public Builder<T, L> either(Predicate<? super L> label) {
            return step(Direction.EITHER, label);
        }

        /**
         * Appends an edge with any label followed either way, {@code -[]-}.
         *
         * @return this builder
         */
        public Builder<T, L> either() {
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
        public Builder<T, L> group(Consumer<? super Builder<T, L>> group) {
            var inner = new Builder<T, L>();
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
        @SuppressWarnings("unchecked") // safe: the pattern only passes nodes and labels to its predicates
        public Builder<T, L> then(PathPattern<? super T, ? super L> pattern) {
            current().add((Ast<T, L>) (Ast<?, ?>) pattern.ast);
            return this;
        }

        /**
         * Starts another alternative, {@code |}: the pattern matches what was
         * appended before or what is appended after.
         *
         * @return this builder
         */
        public Builder<T, L> or() {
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
        public Builder<T, L> repeat(int min, int max) {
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
        public Builder<T, L> atLeast(int min) {
            if (min < 0) throw new IllegalArgumentException("atLeast(" + min + ")");
            return quantify(min, -1);
        }

        /**
         * Repeats what was appended last any number of times, {@code *}.
         *
         * @return this builder
         * @throws IllegalStateException if nothing was appended to the current alternative
         */
        public Builder<T, L> zeroOrMore() {
            return quantify(0, -1);
        }

        /**
         * Repeats what was appended last at least once, {@code +}.
         *
         * @return this builder
         * @throws IllegalStateException if nothing was appended to the current alternative
         */
        public Builder<T, L> oneOrMore() {
            return quantify(1, -1);
        }

        /**
         * Makes what was appended last optional, {@code ?}.
         *
         * @return this builder
         * @throws IllegalStateException if nothing was appended to the current alternative
         */
        public Builder<T, L> optional() {
            return quantify(0, 1);
        }

        private Builder<T, L> quantify(int min, int max) {
            var items = current();
            if (items.isEmpty()) throw new IllegalStateException("nothing to repeat");
            items.add(new Ast.Repeat<>(items.removeLast(), min, max));
            return this;
        }

        private Ast<T, L> ast() {
            var options = alternatives.stream()
                    .map(items -> items.size() == 1 ? items.getFirst() : new Ast.Sequence<>(List.copyOf(items)))
                    .toList();
            return options.size() == 1 ? options.getFirst() : new Ast.Choice<>(options);
        }

        /**
         * @return the pattern built so far
         */
        public PathPattern<T, L> build() {
            var ast = ast();
            return new PathPattern<>(text(ast), ast);
        }
    }

    /** the predicate for any label; also tells {@link #text} to write {@code []} */
    private static final Predicate<Object> ANY = _ -> true;

    /** writes a pattern as text */
    private static String text(Ast<?, ?> ast) {
        return switch (ast) {
            case Ast.Node<?, ?> n -> "(" + n.text() + ")";
            case Ast.Step<?, ?> s -> switch (s.direction()) {
                case FORWARD -> "-[" + s.text() + "]->";
                case BACKWARD -> "<-[" + s.text() + "]-";
                case EITHER -> "-[" + s.text() + "]-";
            };
            case Ast.Sequence<?, ?> s -> String.join(" ", s.items().stream()
                    .map(i -> i instanceof Ast.Choice<?, ?> ? "(" + text(i) + ")" : text(i)).toList());
            case Ast.Choice<?, ?> c -> String.join(" | ", c.options().stream().map(PathPattern::text).toList());
            case Ast.Repeat<?, ?> r -> {
                var inner = r.item() instanceof Ast.Step<?, ?> || r.item() instanceof Ast.Node<?, ?>
                        ? text(r.item()) : "(" + text(r.item()) + ")";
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

    enum Direction {FORWARD, BACKWARD, EITHER}

    /** a step along an edge whose label satisfies the predicate, to the target state */
    record Move<L extends @Nullable Object>(Direction direction, Predicate<? super L> label, int target) {}

    /** a step to the target state, without an edge, if the node satisfies the predicate */
    record Check<T>(Predicate<? super T> node, int target) {}

    /** the parsed pattern */
    private sealed interface Ast<T, L extends @Nullable Object> {
        /** {@code text}: how the label was written; empty for any label */
        record Step<T, L extends @Nullable Object>(Direction direction, Predicate<? super L> label, String text)
                implements Ast<T, L> {}

        /** {@code text}: how the condition was written */
        record Node<T, L extends @Nullable Object>(Predicate<? super T> condition, String text)
                implements Ast<T, L> {}

        record Sequence<T, L extends @Nullable Object>(List<Ast<T, L>> items) implements Ast<T, L> {}

        record Choice<T, L extends @Nullable Object>(List<Ast<T, L>> options) implements Ast<T, L> {}

        /** {@code max < 0}: unbounded */
        record Repeat<T, L extends @Nullable Object>(Ast<T, L> item, int min, int max) implements Ast<T, L> {}
    }

    /** Thompson's construction: each part of the pattern becomes states between {@code from} and {@code to} */
    private static final class Automaton<T, L extends @Nullable Object> {
        final List<List<Integer>> epsilon = new ArrayList<>();
        final List<List<Check<T>>> checks = new ArrayList<>();
        final List<List<Move<L>>> moves = new ArrayList<>();

        int newState() {
            epsilon.add(new ArrayList<>());
            checks.add(new ArrayList<>());
            moves.add(new ArrayList<>());
            return epsilon.size() - 1;
        }

        void build(Ast<T, L> ast, int from, int to) {
            switch (ast) {
                case Ast.Step<T, L> s -> moves.get(from).add(new Move<>(s.direction(), s.label(), to));
                case Ast.Node<T, L> n -> checks.get(from).add(new Check<>(n.condition(), to));
                case Ast.Sequence<T, L> s -> {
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
                case Ast.Choice<T, L> c -> c.options().forEach(o -> build(o, from, to));
                case Ast.Repeat<T, L> r -> {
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
    private static final class Parser<T, L extends @Nullable Object> {
        private final String src;
        private final NodeSyntax<T> nodes;
        private final LabelSyntax<L> labels;
        private final List<Predicate<? super L>> predicates;
        private int pos;
        /** where the text of the last {@link #item} began */
        private int itemStart;
        int used;

        Parser(String src, NodeSyntax<T> nodes, LabelSyntax<L> labels, List<Predicate<? super L>> predicates) {
            this.src = src;
            this.nodes = nodes;
            this.labels = labels;
            this.predicates = predicates;
        }

        Ast<T, L> parse() {
            var ast = alternatives();
            skipBlanks();
            if (pos < src.length()) throw error(src.charAt(pos) == ')' ? "unmatched ')'" : "unexpected '" + src.charAt(pos) + "'");
            return ast;
        }

        private Ast<T, L> alternatives() {
            var options = new ArrayList<Ast<T, L>>();
            options.add(sequence());
            while (accept("|")) options.add(sequence());
            return options.size() == 1 ? options.getFirst() : new Ast.Choice<>(List.copyOf(options));
        }

        private Ast<T, L> sequence() {
            var items = new ArrayList<Ast<T, L>>();
            while (true) {
                skipBlanks();
                if (pos == src.length() || src.charAt(pos) == ')' || src.charAt(pos) == '|') break;
                items.add(quantified(atom()));
            }
            return items.size() == 1 ? items.getFirst() : new Ast.Sequence<>(List.copyOf(items));
        }

        private Ast<T, L> atom() {
            skipBlanks();
            if (accept("(")) {
                skipBlanks();
                if (pos == src.length() || src.startsWith("-[", pos) || src.startsWith("<-[", pos)
                    || "()|".indexOf(src.charAt(pos)) >= 0) {
                    var inner = alternatives();
                    if (!accept(")")) throw error("missing ')'");
                    return inner;
                }
                int begin = pos;
                var condition = nodeConditions();
                var text = src.substring(begin, pos).strip();
                if (!accept(")")) throw error("missing ')'");
                return new Ast.Node<>(condition, text);
            }
            if (accept("<-[")) {
                int begin = pos;
                var label = labelConditions();
                var text = src.substring(begin, pos).strip();
                expect("]-");
                return new Ast.Step<>(Direction.BACKWARD, label, text);
            }
            if (accept("-[")) {
                int begin = pos;
                var label = labelConditions();
                var text = src.substring(begin, pos).strip();
                expect("]-");
                var direction = src.startsWith(">", pos) ? Direction.FORWARD : Direction.EITHER;
                if (direction == Direction.FORWARD) pos++;
                return new Ast.Step<>(direction, label, text);
            }
            throw error("expected an edge such as -[a]->, <-[a]- or -[a]-, a node such as (n), or '('");
        }

        private Ast<T, L> quantified(Ast<T, L> item) {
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
        private Predicate<? super L> labelConditions() {
            skipBlanks();
            if (src.startsWith("]", pos)) return ANY;
            var options = new ArrayList<Predicate<? super L>>();
            do options.add(label()); while (accept("|"));
            return anyOf(options);
        }

        /** a placeholder, or a label of the syntax */
        private Predicate<? super L> label() {
            var text = item(']', "a label");
            if (text.equals("?")) {
                if (used == predicates.size()) {
                    throw new IllegalArgumentException("more placeholders than the " + predicates.size()
                                                       + " predicates given in " + src);
                }
                return requireNonNull(predicates.get(used++), "predicate");
            }
            return parse(labels::matcher, text, "a label");
        }

        /** the inside of {@code (...)}, not a group: alternatives separated by {@code |} */
        private Predicate<? super T> nodeConditions() {
            var options = new ArrayList<Predicate<? super T>>();
            do {
                var text = item(')', "a node");
                if (text.equals("?")) {
                    pos = itemStart;
                    throw error("(?) is for patterns built with PathPattern.builder().node(...)");
                }
                options.add(parse(nodes::matcher, text, "a node"));
            } while (accept("|"));
            return anyOf(options);
        }

        /** the text up to the next {@code close} or {@code |} outside quotes, without blanks around it */
        private String item(char close, String what) {
            skipBlanks();
            itemStart = pos;
            boolean quoted = false;
            while (pos < src.length() && (quoted || (src.charAt(pos) != close && src.charAt(pos) != '|'))) {
                if (src.charAt(pos) == '\'') quoted = !quoted;
                pos++;
            }
            if (quoted) {
                pos = src.indexOf('\'', itemStart);
                throw error("unterminated quote");
            }
            var text = src.substring(itemStart, pos).strip();
            if (text.isEmpty()) {
                pos = itemStart;
                throw error("expected " + what);
            }
            return text;
        }

        private <X> Predicate<? super X> parse(
                Function<String, ? extends Predicate<? super X>> syntax, String text, String what) {
            int begin = itemStart;
            try {
                return requireNonNull(syntax.apply(text), "the syntax returned null");
            } catch (RuntimeException e) {
                pos = begin;
                var error = error("not " + what + ": " + text + (e.getMessage() == null ? "" : " (" + e.getMessage() + ")"));
                error.initCause(e);
                throw error;
            }
        }

        private static <X> Predicate<? super X> anyOf(List<Predicate<? super X>> options) {
            if (options.size() == 1) return options.getFirst();
            var copy = List.copyOf(options);
            return x -> {
                for (var o : copy) if (o.test(x)) return true;
                return false;
            };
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
