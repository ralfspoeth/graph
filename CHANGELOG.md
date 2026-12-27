# Changelog

All notable changes to this library are documented in this file. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

**Until version 1.0, the API may change in any release**, including in incompatible ways. Such
changes are listed here under *Changed* or *Removed*.

## [Unreleased]

## [0.4] - 2026-12-27

An algorithms package, with strongly connected components and minimum spanning forests, and
DOT output for pictures with Graphviz. Nothing changed incompatibly.

### Added

- The package `io.github.ralfspoeth.graph.algorithms`, for algorithms beyond those every graph
  has: `StrongComponents.of(graph)` and `condensation(graph)`, the strongly connected components
  (Tarjan) and the graph of them, which has no cycles; and `SpanningForest.minimum(graph, order)`,
  a minimum spanning forest of an undirected graph (Kruskal) in any order of the edge labels.
- `Dot`, in the new package `io.github.ralfspoeth.graph.dot`: a graph as text in the DOT language of
  Graphviz, for a picture, with nodes and labels as their `toString()` or written by functions.

## [0.3] - 2026-12-20

Weights for more than sums: `identity()` and `combine()`, `reversed()` for the widest path, and
a check that fits them. The JSON example moved to
[greyson-competition](https://github.com/ralfspoeth/greyson-competition).

### Added

- `Weights.reversed()`, for weights where the greater is the better, e.g. the widest path with
  `Weights.of(Integer.MAX_VALUE, Math::min).reversed()`.

### Changed

- `Weights<W>` has `identity()` and `combine(a, b)` in place of `zero()` and `add(a, b)`, as for
  `Stream.reduce`; these also fit weights which are not sums, such as `Math::max`.
- `shortestPath` with weights rejects any edge which makes a path better, not only edges whose
  weight is less than zero; for sums, that is the same.

## [0.2] - 2026-12-19

Path patterns get their own package, node conditions, and a `Matcher` for edges and paths.

### Changed

- `PathPattern` and `LabelSyntax` moved to the new package `io.github.ralfspoeth.graph.query`.
  The graphs in `io.github.ralfspoeth.graph` no longer refer to the query language; the
  dependency runs one way only.
- `PathPattern<L>` became `PathPattern<T, L>`, and its `Builder<L>` became `Builder<T, L>`: a
  pattern now knows the type of the nodes, for its node conditions. Write
  `PathPattern.<T, L>builder()` where it was `PathPattern.<L>builder()`; compiled patterns
  take any node type.

### Added

- Node conditions in path patterns: `(n)` and `(n|m)` in text, comparing with the nodes'
  `toString()`, and `Builder.node(predicate)`. A condition consumes no edge: `(ann) -[manages]->+`
  starts at `ann` only, `-[]->+ (dev)` ends at `dev` only.
- `NodeSyntax<T>`, how node conditions are written, like `LabelSyntax<L>` for labels, with
  `parsed`, `names` and `predicates`; and `PathPattern.compile(pattern, nodes, labels, predicates...)`
  to use one, e.g. `(age > 40)`.
- `Matcher<T, L>`, from `PathPattern.matcher(graph)`: the nodes, edges, subgraph and shortest
  paths of the routes matching a pattern, and whether a given path matches it.
- `PathPattern.compile(String pattern)`, which compares the labels in the pattern with the edge
  labels' `toString()`, like `Graph.find` did.

### Removed

- `Graph.find(start, pattern)` and `Graph.find(starts, pattern)`. Use
  `PathPattern.compile(pattern).find(graph, start)` instead.

## [0.1] - 2026-12-18

The initial release.

### Added

- `Graph<T, L>`, a sealed read-only API for directed and undirected graphs with nodes of type `T`
  and edge labels of any type `L`, including `null` where the label type admits it; several edges
  with different labels between the same two nodes, and edges from a node to itself.
- `MutableGraph<T, L>` and `ImmutableGraph<T, L>`, with `mutable()` and `immutable()` to convert
  between them; `Graph.directed()`, `Graph.undirected()` and `Graph.empty()` to start one.
- Building graphs from nodes and edges, or grown from a successor function: `addAll`, `discover`
  and `unfold`.
- Queries: successors, predecessors, sources, sinks, `source()`, `sink()`, `edgesBetween`,
  `isLinked`, `reachableFrom`, `reaching`.
- Algorithms: induced subgraphs, connected components, cycle detection, topological order,
  `layers()`, all simple paths, shortest paths by edge count or by weight, `transpose()` and
  `transitiveClosure()`.
- `Path<T, L>`, an immutable path through a graph.
- `Weights<W>`, weights of any type read from the labels, with instances for `int`, `long`,
  `double`, `BigDecimal` and `Duration`.
- `Traversal<T>`, lazy breadth-first and depth-first traversals of graphs, trees, or any
  structure given by a successor function.
- `PathPattern<L>`, patterns of routes through a graph such as `-[manages]->+`, compiled from
  text or built with `PathPattern.builder()`; `LabelSyntax<L>` for how labels are written in
  them; and `Graph.find` as a shortcut.

[Unreleased]: https://github.com/ralfspoeth/graph/compare/graph-0.4...HEAD
[0.4]: https://github.com/ralfspoeth/graph/compare/graph-0.3...graph-0.4
[0.3]: https://github.com/ralfspoeth/graph/compare/graph-0.2...graph-0.3
[0.2]: https://github.com/ralfspoeth/graph/compare/graph-0.1...graph-0.2
[0.1]: https://github.com/ralfspoeth/graph/releases/tag/graph-0.1
