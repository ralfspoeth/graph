# Java Graph Library

Directed and undirected graphs with labeled edges for Java 25: mutable and immutable graphs, the
usual graph algorithms, lazy traversals, and JSON documents of any parser as graphs.

```xml
<dependency>
    <groupId>io.github.ralfspoeth</groupId>
    <artifactId>graph</artifactId>
    <version>0.0.1-SNAPSHOT</version> <!-- not released yet -->
</dependency>
```

## Overview

* `Graph<T, L>`: the sealed read-only API, with nodes of type `T` and edge labels of type `L`,
  and the entry point for creating graphs.
* `MutableGraph<T, L>`: add and remove nodes, link and unlink edges, all chainable. It doubles
  as the builder of immutable graphs.
* `ImmutableGraph<T, L>`: an unmodifiable graph.
* `Path<T, L>`: an immutable path through a graph.
* `Weights<W>`: how weights of any type add up and compare.
* `Traversal<T>`: lazy breadth-first and depth-first traversals of any structure given by a
  successor function, with no graph built first.
* `JsonTree<J>`, in package `io.github.ralfspoeth.graph.json`: a JSON document of any parser
  as a graph.

A graph is directed or undirected, fixed when it is created. An undirected edge is stored once and
can be traversed both ways. Nodes are compared by `equals`. Two nodes may be connected by several
edges with different labels. The collections a graph returns are unmodifiable snapshots.

The module is null-marked: nothing is `null` unless declared `@Nullable`. Edge labels may be
`null` where the label type admits it, e.g. in a graph without labels, `Graph<T, @Nullable Void>`.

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

Graphs can also be built from nodes and a function returning each node's direct successors.
An optional second function computes each edge's label from its two ends:

```java
Map<String, List<String>> deps = Map.of("app", List.of("lib", "core"), "lib", List.of("core"));

Graph.<String, Void>directed()
        .addAll(List.of("app", "lib", "core"), deps::get)   // successors must be among the nodes
        .topologicalOrder();                                // [app, lib, core]

Graph.<String, Void>directed()
        .discover(List.of("app"), deps::get);               // start from roots, follow successors

Graph.<Integer, Integer>directed()                          // label computed from both ends
        .addAll(List.of(1, 2, 3, 4), n -> n < 3 ? List.of(2 * n) : List.of(), (from, to) -> to - from);

Graph.<String, Void>undirected()                            // also undirected
        .addAll(nodes, neighbours);

Graph.<String, Integer>directed()                           // or plain nodes and edges
        .addAll(List.of("a", "b"), List.of(new Graph.Edge<>("a", "b", 1)));
```

The most general way is `unfold`: start from roots with a single function returning each node's
outgoing edges, label and successor together. `discover` is `unfold` with labels computed from both
ends, and `JsonTree` (below) is built on it as well:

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

`Weights` has ready-made instances for `int`, `long`, `double`, `BigDecimal` and `Duration`;
`Weights.of(...)` makes any other.

## Algorithms

Besides successors, predecessors, sources and sinks (and `source()` and `sink()`, the only
one if there is exactly one), a graph offers:

* reachability (`reachableFrom`, `reaching`), induced subgraphs, and connected components;
* cycle detection and topological order;
* all simple paths between two nodes, and the shortest path by edge count or by weight;
* `transpose()`, which reverses every edge and keeps its label: sources become sinks, and
  `deps.transpose().reachableFrom("core")` finds everything that depends on `core`;
* `layers()`, which splits a directed acyclic graph into rounds: first the sources, then the
  nodes whose predecessors all lie in earlier rounds, and so on. Nodes in the same layer don't
  depend on each other:

```java
for (var layer : graph.layers()) {
    layer.parallelStream().forEach(this::build);
}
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

## JSON

`JsonTree.of` turns the document of any JSON parser into a `MutableGraph`, given just how to get an
array's elements and an object's members. There is one `JsonNode` per position, so equal values at
different places stay apart, and each node keeps the parser's own node. Edges are labeled with a
`Step`: `Member(name)` or `Index(i)`. Under the hood it is an `unfold` from the root, whose function
returns each node's steps and children.

```java
// Greyson
MutableGraph<JsonNode<JsonValue>, Step> g = JsonTree.of(json,
        v -> v instanceof JsonArray a ? a.elements() : null,
        v -> v instanceof JsonObject o ? o.members().entrySet() : null);

// Jackson, whose node type is com.fasterxml.jackson.databind.JsonNode
var fromJackson = JsonTree.of(jacksonRoot,
        n -> n.isArray() ? n : null,
        n -> n.isObject() ? n.properties() : null);
```

The graph itself answers the usual questions about a document:

```java
var root = g.source().orElseThrow();                  // the only source
g.successorsOf(node);                                 // the members or elements, in document order
g.predecessorsOf(node);                               // the parent, and the step from it
g.shortestPath(root, node).orElseThrow().labels();    // the steps from the root: [Member[name=deps], Index[i=1]]
g.layers();                                           // the document level by level
```

Being mutable, the graph can be extended, e.g. by edges for references within the document,
before `immutable()` takes a snapshot.

## License

MIT, see [LICENSE](LICENSE).
