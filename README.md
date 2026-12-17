# Java Graph Library

Directed and undirected graphs with labeled edges, for Java 25.

* `Graph<T, L>`: the sealed read-only API, with nodes of type `T` and edge labels of type `L`
  (any type; `null` where the type admits it, e.g. `@Nullable Void`). It covers successors and predecessors, sources and sinks,
  reachability, induced subgraphs, connected components, cycle detection, topological order,
  all simple paths, and the shortest path by edge count or by weight.
* `MutableGraph<T, L>`: add and remove nodes, link and unlink edges, all chainable;
  it doubles as the builder of immutable graphs. Start one with `Graph.directed()` or
  `Graph.undirected()`; `Graph.empty()` is an empty immutable graph.
* `ImmutableGraph<T, L>`: an unmodifiable graph, built with a `MutableGraph` and `immutable()`.
* `graph.mutable()` and `graph.immutable()` convert between the two;
  each returns `this` when the graph already has that kind.
* `Path<T, L>`: an immutable path through a graph.
* `Traversal<T>`: lazy breadth-first and depth-first traversals of any structure given by a
  successor function, with no graph built first.
* `Weights<W>`: how weights of any type add up and compare.
* `JsonTree<J>` (package `json`): a JSON document of any parser as a graph.

A graph is directed or undirected, fixed when it is created. An undirected edge is stored once
and can be traversed both ways. Nodes are compared by `equals`. Two nodes may be connected by
several edges with different labels.

Weights are not stored separately. Weighted algorithms read them from the labels:

```java
record Road(String name, BigDecimal km, Duration time) {}

var roads = Graph.<String, Road>undirected()
        .link("A", "B", new Road("ab", new BigDecimal("10.5"), Duration.ofMinutes(60)))
        .link("B", "C", new Road("bc", new BigDecimal("20.25"), Duration.ofMinutes(60)))
        .link("A", "C", new Road("ac", new BigDecimal("50"), Duration.ofMinutes(45)))
        .immutable();

roads.shortestPath("A", "C", Road::km, Weights.bigDecimals());  // A - B - C
roads.shortestPath("A", "C", Road::time, Weights.durations());  // A - C
roads.shortestPath("A", "C");                                   // fewest edges: A - C

```

Graphs can also be built from nodes and a function that returns each node's direct successors.
An optional second function labels each edge from its two ends:

```java
Map<String, List<String>> deps = Map.of("app", List.of("lib", "core"), "lib", List.of("core"));

Graph.<String, Void>directed()
        .addAll(List.of("app", "lib", "core"), deps::get)         // successors must be among the nodes
        .topologicalOrder();                                      // [app, lib, core]

Graph.<String, Void>directed()
        .discover(List.of("app"), deps::get);                     // start from roots, follow successors

Graph.<Integer, Integer>directed()                                // label computed from both ends
        .addAll(List.of(1, 2, 3, 4), n -> n < 3 ? List.of(2 * n) : List.of(), (from, to) -> to - from);

Graph.<String, Void>undirected().addAll(nodes, neighbours);       // also undirected

Graph.<String, Integer>directed()                                 // or plain nodes and edges
        .addAll(List.of("a", "b"), List.of(new Graph.Edge<>("a", "b", 1)));
```

`transpose()` reverses every edge and keeps its label, so sources become sinks, and
`deps.transpose().reachableFrom("core")` finds everything that depends on `core`.

`layers()` splits a directed acyclic graph into rounds: first the sources, then the nodes whose
predecessors all lie in earlier rounds, and so on. It gives the same result as repeatedly removing
all sources, without destroying the graph. Nodes in the same layer don't depend on each other:

```java
Graph.<String, Void>directed().discover(List.of("app"), deps::get).layers(); // [[app], [lib], [core]]

for (var layer : graph.layers()) {
    layer.parallelStream().forEach(this::build);
}
```

`Traversal` walks any structure given by a successor function, lazily: the stream computes nodes
on demand, so a search can stop early, and the structure may even be infinite.
`Traversal.of` visits each node once; `Traversal.ofTree` keeps no record of visited nodes and so
visits equal nodes on different routes separately:

```java
Traversal.<File>ofTree(f -> f.isDirectory() ? List.of(f.listFiles()) : List.of())
        .breadthFirst(new File("."))
        .filter(f -> f.getName().equals("pom.xml"))
        .findFirst();

Traversal.ofTree((JsonValue v) -> v.children().toList()).depthFirstPreOrder(json);

graph.traversal().depthFirstPostOrder("app");    // [core, lib, app]: dependencies first
```

`JsonTree` turns the document of any JSON parser into a graph, given just how to get an array's
elements and an object's members. There is one node per position, so equal values at different
places stay apart, and each node keeps the parser's own node. Edges are labeled with a `Step`:
`Member(name)` or `Index(i)`.

```java
JsonTree<JsonValue> tree = JsonTree.of(json,                       // Greyson
        v -> v instanceof JsonArray a ? a.elements() : null,
        v -> v instanceof JsonObject o ? o.members().entrySet() : null);

JsonTree<JsonNode> tree = JsonTree.of(jacksonRoot,                 // Jackson
        n -> n.isArray() ? n : null,
        n -> n.isObject() ? n.properties() : null);

tree.at(new Step.Member("deps"), new Step.Index(1));               // down
tree.stepsTo(node);                                                // up: [Member[deps], Index[1]]
tree.leaves(v -> v.equals(target));                                // by value
tree.graph().layers();                                             // and everything a Graph offers
```
