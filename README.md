# Java Graph Library

Directed graphs with labeled edges for Java 21.

* `Graph<T, L>` – the read-only API: nodes, edges, successors/predecessors,
  sources/sinks, reachability, induced subgraphs, connected components,
  cycle detection, topological order, all simple paths and shortest path.
* `MutableGraph<T, L>` – add/remove nodes, link/unlink edges.
* `ImmutableGraph<T, L>` – unmodifiable graphs built from nodes and edges or from successor functions.
* `Path<T, L>` – immutable path through a graph.

Nodes are compared by `equals`; two nodes may be connected by several edges with different labels.
Use `EquiLabel.CONSTANT` (or `ImmutableGraph.usingUnlabeledCollection`) for unlabeled edges.

```java
var g = new MutableGraph<String, Integer>();
g.link("a", "b", 1);
g.link("b", "c", 2);
g.link("a", "c", 5);

g.sources();                 // [a]
g.topologicalOrder();        // [a, b, c]
g.paths("a", "c");           // [a -[5]-> c, a -[1]-> b -[2]-> c]
g.shortestPath("a", "c");    // Optional[a -[5]-> c]

var deps = ImmutableGraph.usingUnlabeledCollection(
        List.of("app", "lib", "core"),
        n -> switch (n) { case "app" -> List.of("lib"); case "lib" -> List.of("core"); default -> List.of(); });
deps.hasCycles();            // false
```
