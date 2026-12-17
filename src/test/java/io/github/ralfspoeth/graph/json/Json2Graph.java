package io.github.ralfspoeth.graph.json;

import io.github.ralfspoeth.graph.Graph;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.function.Function;

public class Json2Graph {

    private Json2Graph(){}

    sealed interface L {
        record Index(int i) implements L{}
        record Member(String name) implements L{}
    }

    public static <J> Graph<Object, L> toGraph(
            J root,
            Function<J, @Nullable Iterable<J>> elements,
            Function<J, @Nullable Iterable<Map.Entry<String, J>>> members
    ) {
        return null; // @todo
    }

}
