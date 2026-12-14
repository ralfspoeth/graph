# Java Graph Library

Directed and undirected graphs with labeled edges, for Java 25.

* `Graph<T, L>`: the sealed read-only API, with nodes of type `T` and edge labels of type `L`
  (any type, `null` allowed). It covers successors and predecessors, sources and sinks,
  reachability, induced subgraphs, connected components, cycle detection, topological order,
  all simple paths, and the shortest path by edge count or by weight.
* `MutableGraph<T, L>`: add and remove nodes, link and unlink edges, all chainable;
  it doubles as the builder of immutable graphs.
* `ImmutableGraph<T, L>`: an unmodifiable graph.
* `graph.mutable()` and `graph.immutable()` convert between the two;
  each returns `this` when the graph already has that kind.
* `Path<T, L>`: an immutable path through a graph.
* `Weights<W>`: how weights of any type add up and compare.

A graph is directed or undirected, fixed when it is created. An undirected edge is stored once
and can be traversed both ways. Nodes are compared by `equals`. Two nodes may be connected by
several edges with different labels.

Weights are not stored separately. Weighted algorithms read them from the labels:

```java
record Road(String name, BigDecimal km, Duration time) {}

var roads = MutableGraph.<String, Road>undirected()
        .link("A", "B", new Road("ab", new BigDecimal("10.5"), Duration.ofMinutes(60)))
        .link("B", "C", new Road("bc", new BigDecimal("20.25"), Duration.ofMinutes(60)))
        .link("A", "C", new Road("ac", new BigDecimal("50"), Duration.ofMinutes(45)))
        .immutable();

roads.shortestPath("A", "C", Road::km, Weights.bigDecimals());  // A - B - C
roads.shortestPath("A", "C", Road::time, Weights.durations());  // A - C
roads.shortestPath("A", "C");                                   // fewest edges: A - C

var deps = ImmutableGraph.usingUnlabeledCollection(
        List.of("app", "lib", "core"),
        n -> switch (n) { case "app" -> List.of("lib"); case "lib" -> List.of("core"); default -> List.of(); });
deps.topologicalOrder();                                       // [app, lib, core]
```
