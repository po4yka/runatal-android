package com.po4yka.runatal.ui.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.Flow

/** Consume transient messages only while this navigation entry can handle user input. */
@Composable
internal fun <T> CollectWhileResumed(events: Flow<T>, handle: suspend (T) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val currentHandler by rememberUpdatedState(handle)
    LaunchedEffect(events, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            events.collect { currentHandler(it) }
        }
    }
}
