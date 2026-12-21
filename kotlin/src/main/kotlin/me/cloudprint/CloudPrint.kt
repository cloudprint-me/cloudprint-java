@file:JvmName("CloudPrintCoroutines")

package me.cloudprint

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runInterruptible

/**
 * Executes this call off the caller's dispatcher. Cancelling the coroutine interrupts
 * the exchange. A server may already have accepted the print, so retain its key.
 */
public suspend fun <T> Call<T>.await(): T = runInterruptible(Dispatchers.IO) { execute() }

/** Builds immutable print settings with the Java builder as receiver. */
public inline fun printOptions(configure: PrintOptions.Builder.() -> Unit): PrintOptions =
    PrintOptions.builder().apply(configure).build()

/**
 * A cold flow. Each collection starts at the first page and fetches the next page only
 * after the current one is consumed. Cancellation interrupts an in-flight HTTP exchange.
 */
public fun <T : Any> Pager<T>.asFlow(): Flow<T> = flow {
    val pages = pages().iterator()
    while (pages.hasNext()) {
        val page = runInterruptible(Dispatchers.IO) { pages.next() }
        for (item in page) emit(item)
    }
}
