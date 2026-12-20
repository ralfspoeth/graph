# Java Graph Library

Directed and undirected graphs with labeled edges for Java 25: mutable and immutable graphs, the
usual graph algorithms, lazy traversals, and path patterns, a small query language over routes.

```java
var deps = Graph.<String, String>directed()
        .link("app", "lib", "compile")
        .link("app", "junit", "test")
        .link("lib", "core", "compile")
        .immutable();

deps.topologicalOrder();                                  // [app, lib, junit, core]
PathPattern.compile("-[compile]->+").find(deps, "app");   // [lib, core]: everything app needs to compile
deps.transpose().reachableFrom("core");                   // [core, lib, app]: everything that depends on core
```

```xml
<dependency>
    <groupId>io.github.ralfspoeth</groupId>
    <artifactId>graph</artifactId>
    <version>0.3</version>
</dependency>
```

The module is `io.github.ralfspoeth.graph`. Its only dependency is [JSpecify](https://jspecify.dev)
for the nullness annotations, which is not needed at run time.

> **Until version 1.0, the API may change in any release**, also in incompatible ways. The
> [changelog](CHANGELOG.md) lists every change.

**Contents:** [Overview](#overview) · [Building graphs](#building-graphs) · [Weights](#weights) ·
[Algorithms](#algorithms) · [Traversals](#traversals) · [Path patterns](#path-patterns) ·
[Pictures](#pictures) · [Example: JSON](#example-json) · [Compared with Guava](#compared-with-guavas-commongraph) ·
[Path patterns and Cypher](#path-patterns-and-cypher)

## Overview

* `Graph<T, L>`: the sealed read-only API, with nodes of type `T` and edge labels of type `L`,
  and the entry point for creating graphs.
* `MutableGraph<T, L>`: add and remove nodes, link and unlink edges, all chainable. It doubles
  as the builder of immutable graphs.
* `ImmutableGraph<T, L>`: an unmodifiable graph.
* `Graph.Edge<T, L>`: an edge, a record of its two nodes and its label.
* `Path<T, L>`: an immutable path through a graph.
* `Weights<W>`: how weights of any type add up, and which is better.
* `Traversal<T>`: lazy breadth-first and depth-first traversals of any structure given by a
  successor function, with no graph built first.

In the package `io.github.ralfspoeth.graph.query`:

* `PathPattern<T, L>`, `LabelSyntax<L>` and `NodeSyntax<T>`: compiled patterns of routes through a
  graph, such as `-[manages]->+ (dev)`, and how the labels and node conditions in them are written; `Matcher<T, L>`, a pattern applied to
  a graph, for the nodes, edges and paths of the matches. The query package uses the graphs;
  the graphs know nothing of it.

In the package `io.github.ralfspoeth.graph.algorithms`:

* `StrongComponents` and `SpanningForest`: algorithms beyond those every graph has.

In the package `io.github.ralfspoeth.graph.dot`:

* `Dot`: a graph as text in the DOT language of [Graphviz](https://graphviz.org), for a picture.

A graph is directed or undirected, fixed when it is created. An undirected edge is stored once and
can be traversed both ways. Nodes are compared by `equals`. Two nodes may be connected by several
edges with different labels, and a node may have an edge to itself. Nodes and edges keep the order
in which they were added. The collections a graph returns are unmodifiable snapshots, so a graph
may change while one of them is in use.

The module is null-marked: nothing is `null` unless declared `@Nullable`. Edge labels may be
`null` where the label type admits it, e.g. in a graph without labels, `Graph<T, @Nullable Void>`.
Methods which look a node up, such as `contains` or `unlink`, accept `null` and find nothing.

## Building graphs

`Graph.directed()` and `Graph.undirected()` start a `MutableGraph`; `immutable()` takes an
immutable snapshot, and `mutable()` a mutable copy. Each returns the graph itself when it already
has that kind. `Graph.empty()` is an empty immutable graph.

```java
var g = Graph.<String, Integer>directed()
        .link("a", "b", 1)
        .link("b", "c", 2)
        .immutable();
```

Graphs can also be grown from a function returning each node's direct successors. `addAll` takes
the nodes up front, `discover` starts from roots and follows the successors; an optional second
function computes each edge's label from its two ends:

```java
Map<String, List<String>> deps = Map.of("app", List.of("lib", "core"), "lib", List.of("core"));

Graph.<String, Void>directed()
        .addAll(List.of("app", "lib", "core"), deps::get)   // successors must be among the nodes
        .topologicalOrder();                                // [app, lib, core]

Graph.<String, Void>directed()
        .discover(List.of("app"), deps::get);               // start from roots, follow successors

Graph.<Integer, Integer>directed()                          // labels computed from both ends
        .discover(List.of(1), n -> n < 8 ? List.of(2 * n) : null, (from, to) -> to - from);

Graph.<String, Integer>directed()                           // or plain nodes and edges
        .addAll(List.of("a", "b"), List.of(new Graph.Edge<>("a", "b", 1)));
```

The most general way is `unfold`: start from roots with a single function returning each node's
outgoing edges, label and successor together. `discover` is `unfold` with labels computed from both
ends:

```java
// a finite automaton, edges labeled with the input that leads to the next state
Map<String, Map<Character, String>> transitions = Map.of(
        "start", Map.of('a', "s1"),
        "s1", Map.of('b', "s2", 'c', "start"));

Graph.<String, Character>directed()
        .unfold(List.of("start"), s -> transitions.getOrDefault(s, Map.of()).entrySet());
```

## Weights

Weights are not stored separately. Weighted algorithms read them from the labels, so one graph can
be searched by distance today and by travel time tomorrow:

```java
record Road(String name, BigDecimal km, Duration time) {}

var roads = Graph.<String, Road>undirected()
        .link("A", "B", new Road("ab", new BigDecimal("10.5"), Duration.ofMinutes(60)))
        .link("B", "C", new Road("bc", new BigDecimal("20.25"), Duration.ofMinutes(60)))
        .link("A", "C", new Road("ac", new BigDecimal("50"), Duration.ofMinutes(45)))
        .immutable();

roads.shortestPath("A", "C", Road::km, Weights.bigDecimals());   // A - B - C
roads.shortestPath("A", "C", Road::time, Weights.durations());   // A - C
roads.shortestPath("A", "C");                                    // fewest edges: A - C
```

A `Weights<W>` says how weights add up and which is better: an associative `combine` with a
neutral `identity`, as for `Stream.reduce`, and, being a `Comparator<W>`, an order in which the
lesser weight is the better. There are ready-made ones for adding `int`, `long`, `double`,
`BigDecimal` and `Duration`, and `Weights.of(identity, combine[, order])` makes any other.
`reversed()` makes the greater weight the better:

```java
record Lane(int width) {}
var narrowest = Weights.of(Integer.MAX_VALUE, Math::min);      // a path is as wide as its narrowest lane
lanes.shortestPath("A", "C", Lane::width, narrowest.reversed());  // the widest path

path.weight(Road::km, Weights.bigDecimals());                   // a path's length
path.labels().stream().map(Road::name).toList();                // other folds: streams
```

Adding an edge must never make a path better; for sums, that means no negative weights.
`shortestPath` rejects an edge which does.

## Algorithms

Besides successors and predecessors, sources and sinks (and `source()` and `sink()`, the only one
if there is exactly one), and the edges between two nodes whatever their label (`edgesBetween`,
`isLinked`), a graph offers:

* reachability (`reachableFrom`, `reaching`), induced subgraphs (`subgraph`, `subgraphFrom`,
  `subgraphTo`), and connected components (`subgraphs`);
* cycle detection (`hasCycles`) and topological order (`topologicalOrder`);
* all simple paths between two nodes (`paths`), and the shortest path by edge count or by weight
  (`shortestPath`);
* `transpose()`, which reverses every edge and keeps its label: sources become sinks, and
  `deps.transpose().reachableFrom("core")` finds everything that depends on `core`;
* `transitiveClosure()`, an unlabeled edge for every pair of nodes connected by a route:
  `deps.transitiveClosure().isLinked("app", "core")` tells whether `app` depends on `core`,
  directly or not. A node gets an edge to itself only if it lies on a cycle;
* `layers()`, which splits a directed acyclic graph into rounds: first the sources, then the
  nodes whose predecessors all lie in earlier rounds, and so on. Nodes in the same layer don't
  depend on each other:

```java
for (var layer : graph.layers()) {
    layer.parallelStream().forEach(this::build);
}
```

More algorithms are in the package `io.github.ralfspoeth.graph.algorithms`, as static methods
over any graph:

* `StrongComponents.of(graph)`: the strongly connected components, the largest sets of nodes in
  which each reaches each other, in topological order. `StrongComponents.condensation(graph)` is
  the graph of those components, which has no cycles, so `topologicalOrder()` and `layers()`
  apply to any directed graph through it, e.g. dependencies with cycles:

```java
var deps = Graph.<String, @Nullable Void>directed()
        .link("app", "web").link("web", "core").link("core", "web").link("core", "util");
StrongComponents.of(deps);                             // [[app], [web, core], [util]]
StrongComponents.condensation(deps).layers();          // build web and core together
```

* `SpanningForest.minimum(graph, order)`: the fewest edges of an undirected graph which keep its
  components connected, least in an order of the labels; it compares edges but never adds them
  up, so a `Comparator` is all it takes:

```java
SpanningForest.minimum(roads, Comparator.comparing(Road::km));                 // the shortest network
SpanningForest.minimum(roads, Comparator.comparingInt(Road::lanes).reversed()); // the widest
```

## Traversals

`Traversal` walks any structure given by a successor function, lazily: the stream computes nodes
on demand, so a search can stop early, and the structure may even be infinite.
`Traversal.of` visits each node once; `Traversal.ofTree` keeps no record of visited nodes, and so
visits equal nodes on different routes separately:

```java
Traversal.<File>ofTree(f -> f.isDirectory() ? List.of(f.listFiles()) : List.of())
        .breadthFirst(new File("."))
        .filter(f -> f.getName().equals("pom.xml"))
        .findFirst();

graph.traversal().depthFirstPostOrder("app");    // [core, lib, app]: dependencies first
```

## Path patterns

A path pattern, in the package `io.github.ralfspoeth.graph.query`, is a regular expression over
edges, with conditions on the nodes in between. Like a `java.util.regex.Pattern`, it is compiled once and can then be used on any number of
graphs. `find` returns the nodes where a matching route ends, nearer ones first. Cycles are fine:
the search visits each node at most once per position in the pattern.

```java
var org = Graph.<String, String>directed()
        .link("ann", "bob", "manages").link("bob", "cid", "manages").link("cid", "dev", "mentors");

PathPattern.compile("-[manages]->+").find(org, "ann");               // [bob, cid]: everyone ann manages
PathPattern.compile("<-[mentors]- <-[manages]-*").find(org, "dev");  // [cid, bob, ann]: dev's mentor and their managers
PathPattern.compile("-[]->").find(org, List.of("bob", "cid"));       // [cid, dev]: one step along any edge
PathPattern.compile("-[]->+ (dev)").find(org, "ann");                // [dev]: if ann leads to dev at all
PathPattern.compile("(ann|bob) -[manages]->").find(org, org.nodes());  // [bob, cid]: whom ann or bob manage
```

| Pattern | Matches |
|---|---|
| `-[a]->`, `<-[a]-`, `-[a]-` | an edge labeled `a`: forwards, backwards, either way |
| `-[]->`, `-[a\|b]->`, `-['a\|b']->` | any label; `a` or `b`; quotes for text with `]` or `\|` |
| `-[?]->` | a label satisfying the next predicate given to `compile` |
| `(n)`, `(n\|m)` | no edge, but the node reached so far is named `n`, or `n` or `m` |
| `x y`, `x \| y`, `(x)` | `x` then `y`; `x` or `y`; a group |
| `x*`, `x+`, `x?`, `x{n}`, `x{n,}`, `x{n,m}` | repetitions, as in regular expressions |

Parentheses hold a group if what's inside starts with an edge, `(` or `|`, or is empty, and a node
condition otherwise. A node condition consumes no edge: at the start it selects start nodes, at the
end end nodes, in between the nodes passed through. By default the text is compared with the
node's `toString()`; a `NodeSyntax` gives it another meaning, as a `LabelSyntax` does for labels
(next). A condition in the middle of a pattern is no mere filter on the results: it decides which
routes go on.

What a label means is up to a `LabelSyntax`, which turns the text in the brackets into a predicate
on labels. `PathPattern.compile(pattern)` compares the text with the labels' `toString()`, which
suits strings and enums. For other labels, compile a pattern with one of these:

* `LabelSyntax.parsed(text -> label)`: the text is parsed into a label, compared with `equals`;
* `LabelSyntax.names(label -> name)`: the text is compared with a name of each label;
* `LabelSyntax.predicates(text -> predicate)`, or any lambda: a syntax of one's own, e.g. `[km < 40]`.

```java
record Leg(String road, int km) {}

var legs = Graph.<String, Leg>directed()
        .link("A", "B", new Leg("A1", 30)).link("B", "C", new Leg("A7", 50)).link("C", "D", new Leg("B2", 10));

var byRoad = LabelSyntax.names(Leg::road);
PathPattern.compile("-[A1|A7]->*", byRoad).find(legs, "A");                    // [A, B, C]: along the A1 and the A7
PathPattern.compile("-[?]->+", byRoad, leg -> leg.km() < 40).find(legs, "A");  // [B]: in legs under 40 km
```

A syntax which fails on a label's text, e.g. by a parse error, makes `compile` fail with a
`PatternSyntaxException` pointing at the label.

`NodeSyntax` has the same factories, `parsed`, `names` and `predicates`, for node conditions:

```java
record Person(String name, int age) {}

NodeSyntax<Person> people = text -> {             // "ann" for a name, "> 40" for an age
    if (text.startsWith(">")) {
        int age = Integer.parseInt(text.substring(1).strip());
        return p -> p.age() > age;
    }
    var name = LabelSyntax.unquote(text);
    return p -> p.name().equals(name);
};
var labels = LabelSyntax.<String>names(String::valueOf);
PathPattern.compile("(ann) -[manages]->+ (> 40)", people, labels);  // whom ann manages, over 40
PathPattern.compile("(-[manages]-> (> 40))+", people, labels);      // down the line, as long as all are over 40
```

`find` answers where matching routes end. A `Matcher`, a pattern applied to one graph, also tells
which edges and paths make up the matches; edges which lead to no match don't count:

```java
var m = PathPattern.compile("-[manages]->+ -[mentors]->").matcher(org);
m.nodes("ann");          // [dev]: where matching routes end, as find does
m.edges("ann");          // [ann -> bob, bob -> cid, cid -> dev]: the edges on matching routes
m.subgraph("ann");       // both, as an ImmutableGraph
m.paths("ann");          // [ann -> bob -> cid -> dev]: one shortest matching path per end node
m.matches(path);         // whether a given path matches the whole pattern
```

Patterns can also be built without text, from predicates on labels and nodes. Each method appends to the
pattern, a repetition applies to what was appended last, `or()` starts another alternative, and
`group` makes a group; `toString()` gives the equivalent text with `?` for each predicate:

```java
var above = PathPattern.<String, String>builder()
        .backward("mentors"::equals)
        .backward("manages"::equals).zeroOrMore()
        .build();                                     // <-[?]- <-[?]-*
above.find(org, "dev");                               // [cid, bob, ann]

var managedBy3 = PathPattern.<String, String>builder()
        .forward("manages"::equals).oneOrMore()
        .node(name -> name.length() == 3)             // a condition on the node reached
        .forward("manages"::equals)
        .build();                                     // -[?]->+ (?) -[?]->

PathPattern.<String, String>builder()
        .group(g -> g.backward("manages"::equals).or().forward("mentors"::equals)).oneOrMore()
        .then(PathPattern.compile("-[]->?"))          // a compiled pattern as a part
        .build();                                     // (<-[?]- | -[?]->)+ -[]->?
```

## Pictures

`Dot.of(graph)` writes a graph in the DOT language of [Graphviz](https://graphviz.org); any graph,
also the matches of a pattern:

```java
Files.writeString(Path.of("org.dot"), Dot.of(org));
Dot.of(PathPattern.compile("-[manages]->+").matcher(org).subgraph("ann"));  // just the matches
```

```
digraph {
  n0 [label="ann"];
  n1 [label="bob"];
  n2 [label="cid"];
  n3 [label="dev"];
  n0 -> n1 [label="manages"];
  n1 -> n2 [label="manages"];
  n2 -> n3 [label="mentors"];
}
```

`dot -Tsvg org.dot -o org.svg` then draws it. Nodes and labels are written as their `toString()`, or
by functions of one's own: `Dot.of(graph, node -> ..., label -> ...)`, where `null` leaves an edge
unlabeled. Nodes are numbered, so different nodes with the same text stay apart. `Dot.write`
writes to any `Appendable`, e.g. a file.

## Example: JSON

With `unfold`, a JSON document becomes a tree with one node per position and edges labeled by
member name or index. Nodes compare by identity, so equal values at different positions stay
apart. Here with the [Greyson](https://github.com/ralfspoeth/greyson) parser:

```java
sealed interface Step {
    record Member(String name) implements Step {}
    record Index(int i) implements Step {}
}

final class Node {                                    // a class, not a record: identity, not value
    final JsonValue value;
    Node(JsonValue value) { this.value = value; }
}

var g = Graph.<Node, Step>directed().unfold(List.of(new Node(json)), n -> switch (n.value) {
    case JsonArray a -> IntStream.range(0, a.elements().size())
            .mapToObj(i -> Map.entry((Step) new Step.Index(i), new Node(a.elements().get(i))))
            .toList();
    case JsonObject o -> o.members().entrySet().stream()
            .map(m -> Map.entry((Step) new Step.Member(m.getKey()), new Node(m.getValue())))
            .toList();
    default -> null;                                  // a leaf
});
```

The graph itself answers the usual questions about a document:

```java
var root = g.source().orElseThrow();                  // the only source
g.successorsOf(node);                                 // the members or elements, in document order
g.predecessorsOf(node);                               // the parent, and the step from it
g.shortestPath(root, node).orElseThrow().labels();    // the steps from the root: [Member[name=deps], Index[i=1]]
g.layers();                                           // the document level by level
```

With a label syntax for steps, `member: 'name'` and `index: 5`, path patterns work like a small
JSONPath:

```java
LabelSyntax<Step> steps = text -> {
    var kindAndValue = text.split(":", 2);
    var value = kindAndValue[1].strip();
    return switch (kindAndValue[0].strip()) {
        case "member" -> value.equals("*") ? s -> s instanceof Member : new Member(LabelSyntax.unquote(value))::equals;
        case "index" -> value.equals("*") ? s -> s instanceof Index : new Index(Integer.parseInt(value))::equals;
        default -> throw new IllegalArgumentException("expected member: 'name' or index: n");
    };
};
PathPattern.compile("-[member: 'deps']-> -[index: *]-> -[member: 'name']->", steps).find(g, root);
PathPattern.compile("-[member: *|index: *]->* -[member: name]->", steps).find(g, root);  // $..name
```

[greyson-competition](https://github.com/ralfspoeth/greyson-competition) has `JsonTree`, the same
for any parser given just how to get an array's elements and an object's members, run with Greyson,
Jackson and Gson, and node conditions such as `(= 6)` or `(array)`
(see its [`graph`](https://github.com/ralfspoeth/greyson-competition/tree/main/src/test/java/io/github/ralfspoeth/greyson/comparison/graph)
package). JSON is an example here, not part of the library, which has no JSON dependency.

## Compared with Guava's `common.graph`

[Guava's graph library](https://github.com/google/guava/wiki/GraphsExplained) is the best-known
graph API for Java. The two differ mostly in how many graph types they have and in how much they
compute:

| | Guava `common.graph` | this library |
|---|---|---|
| Graph types | three: `Graph<N>` (edges without data), `ValueGraph<N, V>` (one value per pair of nodes), `Network<N, E>` (edges as unique objects) | one: `Graph<T, L>`, edges labeled with any type |
| Several edges between two nodes | in a `Network` only | yes, with different labels |
| Edges from a node to itself | off by default; `allowsSelfLoops(true)` | always allowed |
| Order of nodes and edges | configurable (`ElementOrder`) | the order in which they were added |
| Returned collections | live views, which follow later changes | unmodifiable snapshots |
| Mutable and immutable | `MutableGraph` etc., `ImmutableGraph.copyOf` | `MutableGraph` and `ImmutableGraph`, `mutable()`, `immutable()` |
| Traversals | `Traverser`: lazy `Iterable`s, for graphs or trees, over a `SuccessorsFunction` | `Traversal`: lazy `Stream`s, for graphs or trees, over a successor function |
| Building from a successor function | — | `addAll`, `discover`, `unfold` |
| Cycles, reachability, induced subgraphs, transpose, transitive closure | yes | yes |
| Topological order, layers, connected components | — | yes |
| Strongly connected components, minimum spanning trees | — | yes |
| Paths, shortest paths | — | all simple paths; fewest edges; by weight of any type |
| Queries | — | path patterns: `-[manages]->+` |
| Export | — | DOT, for Graphviz |
| `null` | not allowed for nodes, edges or values | not allowed for nodes; allowed for labels where their type admits it |
| Java | 8 and later | 25 and later |
| Dependencies | part of Guava | none at run time |

Guava keeps its graph algorithms to a minimum by design and leaves them to other libraries; it is
mature, widely used, and the right choice where Guava is used already or where its live views,
element orders or `Network`s with unique edge objects are needed. This library is young, and
aims for a single small type with the common algorithms built in.

## Path patterns and Cypher

Path patterns borrow their arrows from [Cypher](https://neo4j.com/docs/cypher-manual/current/), the
query language of Neo4j, but they are far smaller: a path pattern answers one question, where routes
of a given shape lead. In their meaning they are closer to
[SPARQL property paths](https://www.w3.org/TR/sparql11-query/#propertypaths).

| Path pattern | Cypher |
|---|---|
| `-[manages]->`, `<-[manages]-`, `-[manages]-` | `-[:MANAGES]->`, `<-[:MANAGES]-`, `-[:MANAGES]-` |
| `-[manages\|mentors]->`, `-[]->` | `-[:MANAGES\|MENTORS]->`, `-->` |
| `-[manages]->+`, `*`, `{2,3}` | `-[:MANAGES]->+`, `*`, `{2,3}` |
| `(-[a]-> -[b]->)+` | `(()-[:A]->()-[:B]->())+` |
| `-[a]-> \| -[b]->` | `UNION` of two queries |
| `(ann) -[manages]->`; `(> 40)` with a `NodeSyntax`, or `.node(p -> p.age() > 40)` | `(:Person {name: 'ann'})-[:MANAGES]->`, `(p WHERE p.age > 40)` |
| `-[?]->` with a Java predicate | `WHERE`, or a `$parameter` |
| `PathPattern.compile("-[manages]->+").find(org, "ann")` | `MATCH (:Person {name: 'ann'})-[:MANAGES]->+(x) RETURN DISTINCT x` |

Cypher has much that path patterns don't: labels and properties on nodes, variables for the
nodes and edges in between, several patterns joined in one query, results as rows with aggregation
and ordering, path selectors such as `ALL SHORTEST`, changing data, and a database with indexes
and a query planner.

The two also differ in what a match is. Cypher returns every match as a row of its own, with no
edge used twice in one match; on a large graph, `-[:MANAGES]->+` can produce exponentially many
rows. A path pattern asks only which nodes, edges or shortest paths the matching routes give,
as SPARQL property paths do; its search visits each node at most once per position in the pattern,
so the time it takes is bounded by the size of the graph times the length of the pattern, even
with `*` on a graph with cycles.

In return, path patterns run in-process on any `Graph`, with labels of any type, Java predicates
or a label syntax of one's own, and a typed builder in place of text; their results are Java
collections and graphs which the other algorithms take as they are.

## License

MIT, see [LICENSE](LICENSE).
