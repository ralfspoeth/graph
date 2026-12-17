import org.jspecify.annotations.NullMarked;

@NullMarked
module io.github.ralfspoeth.graph {
    exports io.github.ralfspoeth.graph;
    exports io.github.ralfspoeth.graph.json;
    requires static org.jspecify;
}