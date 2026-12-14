package io.github.ralfspoeth.graph;

import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

class Seq<X, L> {

    final X value;
    final L label;
    final double weight;

    Seq<X, L> next;

    Seq(X value, L label, double weight) {
        this.value = value;
        this.label = label;
        this.weight = weight;
    }

    private Seq(X value) {
        this(value, null, Double.MIN_VALUE);
    }

    public static <X> Seq<X, ?> anchor(X start) {
        return new Seq(start);
    }

    Seq<X, L> add(X nextItem, L label, double weight) {
        var s = new Seq<>(nextItem, label, weight);
        s.next = this;
        return s;
    }

    boolean isEndpoint() {
        return next==null;
    }

    Seq<X, L> remaining() {
        return next;
    }

    public List<Arc<X, L>> toList() {
        List<Arc<X, L>> tmp = new LinkedList<>();
        for(var s = this; !s.isEndpoint(); s = s.next) {
            tmp.add(new Arc(s.value, s.label, s.weight));
        }
        return Collections.unmodifiableList(tmp);
    }
}
