package io.github.ralfspoeth.graph;

import java.util.Collections;
import java.util.List;

public class Path<D, L> {

    private final D anchor;

    private final List<Arc<D, L>> pathElements;

    public Path(D anchor, List<Arc<D, L>> pathElements) {
        this.anchor = anchor;
        this.pathElements = Collections.unmodifiableList(pathElements);
    }

    public boolean isEndPoint() {
        return pathElements.isEmpty();
    }
}
