package me.cloudprint;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * A lazy operation. Each execution makes a separate attempt. Keep the client and any
 * local files or streams valid until it finishes. Cancellation cannot recall a submitted print.
 */
public final class Call<T extends @Nullable Object> {
    private final Supplier<T> operation;

    Call(Supplier<T> operation) {
        this.operation = operation;
    }

    /** Runs on the calling thread. Interruption cancels the HTTP exchange on a best-effort basis. */
    public T execute() {
        return operation.get();
    }

    /**
     * Runs on a new virtual thread. Use cancel(true) to request interruption.
     * With cancel(false) an operation already in progress may still finish.
     */
    public CompletableFuture<T> submit() {
        var result = new Submission<>(operation);
        Thread.startVirtualThread(result.worker);
        return result;
    }

    private static final class Submission<T extends @Nullable Object> extends CompletableFuture<T> {
        private final FutureTask<T> worker;

        Submission(Supplier<T> operation) {
            // FutureTask interrupts the worker before done() runs synchronous completion handlers.
            worker = new FutureTask<>(operation::get) {
                @Override
                protected void done() {
                    if (isCancelled()) {
                        Submission.super.cancel(false);
                    } else if (state() == State.FAILED) {
                        completeExceptionally(exceptionNow());
                    } else {
                        complete(resultNow());
                    }
                }
            };
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            return isDone() ? isCancelled() : worker.cancel(mayInterruptIfRunning);
        }
    }
}
