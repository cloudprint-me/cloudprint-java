package me.cloudprint;

import java.util.Iterator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A single immutable page. Pass nextCursor unchanged to fetch more until it is null. */
public record Page<T>(List<T> items, @Nullable String nextCursor) implements Iterable<T> {
    public Page {
        items = List.copyOf(items);
    }

    @Override
    public Iterator<T> iterator() {
        return items.iterator();
    }

    @Override
    public String toString() {
        return "Page[size=" + items.size() + "]";
    }
}
