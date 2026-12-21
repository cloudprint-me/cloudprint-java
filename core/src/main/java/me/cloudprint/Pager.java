package me.cloudprint;

import java.util.HashSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;

/**
 * Lazy, synchronous traversal. Each iterator starts a new traversal, retaining one page and
 * the previously seen cursors. Break the loop or interrupt the calling thread to stop.
 * A repeated cursor fails the traversal before the offending page can be consumed.
 */
public final class Pager<T> implements Iterable<T> {
    private final int limit;
    private final BiFunction<Integer, @Nullable String, Call<Page<T>>> fetch;

    Pager(int limit, BiFunction<Integer, @Nullable String, Call<Page<T>>> fetch) {
        Wire.checkLimit(limit);
        this.limit = limit;
        this.fetch = fetch;
    }

    /** Returns an independent traversal with a page size from 1 to 100. */
    public Pager<T> withPageSize(int size) {
        return new Pager<>(size, fetch);
    }

    /** Iterate over pages, including empty ones, without prefetching. */
    public Iterable<Page<T>> pages() {
        return () -> new Iterator<>() {
            private final Set<String> seen = new HashSet<>();
            private @Nullable String cursor;
            private boolean more = true;

            @Override
            public boolean hasNext() {
                return more;
            }

            @Override
            public Page<T> next() {
                if (!more) {
                    throw new NoSuchElementException();
                }
                more = false;
                if (Thread.currentThread().isInterrupted()) {
                    throw new CancellationException("Pagination interrupted");
                }
                var page = fetch.apply(limit, cursor).execute();
                cursor = page.nextCursor();
                if (cursor != null) {
                    if (!seen.add(cursor)) {
                        throw new InvalidResponseException();
                    }
                    more = true;
                }
                return page;
            }
        };
    }

    /** A sequential stream. Short-circuit operations such as findFirst need no subsequent pages. */
    public Stream<T> stream() {
        return StreamSupport.stream(pages().spliterator(), false).flatMap(page -> page.items().stream());
    }

    @Override
    public Iterator<T> iterator() {
        return stream().iterator();
    }
}
