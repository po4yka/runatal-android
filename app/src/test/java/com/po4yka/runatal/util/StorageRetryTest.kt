package com.po4yka.runatal.util

import com.google.common.truth.Truth.assertThat
import java.io.IOException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class StorageRetryTest {
    @Test
    fun `readers can show a storage error and recover on the same subscription`() = runTest {
        var attempts = 0
        val states = flow {
            if (++attempts == 1) throw IOException("Storage unavailable")
            emit("Ready")
        }.retryStorageFailures { emit("Retrying") }.toList()
        assertThat(states).containsExactly("Retrying", "Ready").inOrder()
    }
}
