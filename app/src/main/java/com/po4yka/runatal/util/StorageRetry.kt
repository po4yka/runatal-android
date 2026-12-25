package com.po4yka.runatal.util

import kotlinx.coroutines.flow.FlowCollector
import android.database.SQLException
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.retryWhen

private const val INITIAL_RETRY_MS = 5_000L
private const val MAX_RETRY_MS = 60_000L

/** Retry a cold storage operation without replacing the last valid snapshot with empty data. */
internal fun <T> Flow<T>.retryStorageFailures(onFailure: suspend FlowCollector<T>.(Throwable) -> Unit): Flow<T> =
    retryWhen { failure, attempt ->
        if (failure !is IOException && failure !is SQLException) return@retryWhen false
        onFailure(failure)
        delay(minOf(MAX_RETRY_MS, INITIAL_RETRY_MS * (attempt + 1)))
        true
    }
