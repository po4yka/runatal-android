package com.po4yka.runatal.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.po4yka.runatal.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Applies only committed icon choices, outside the main thread. */
@Singleton
internal class AppIconManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher
) {
    private val changes = Mutex()

    suspend fun apply(variant: AppIconVariant) = changes.withLock {
        withContext(dispatcher) {
            try {
                updateAliases(context.packageManager, variant)
            } catch (exception: IllegalArgumentException) {
                Log.w("AppIconManager", "Launcher alias unavailable", exception)
            } catch (exception: SecurityException) {
                Log.w("AppIconManager", "Launcher alias update denied", exception)
            }
        }
    }

    internal fun updateAliases(manager: PackageManager, variant: AppIconVariant) {
        // Before API 33 enable the new launcher first. A failed activation must leave the old alias intact.
        val updates = AppIconVariant.entries.sortedBy { it != variant }.mapNotNull { candidate ->
            val name = ComponentName(context, candidate.aliasClassName)
            val state = if (candidate == variant) candidate.enabledState else
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            if (manager.getComponentEnabledSetting(name) == state) null else name to state
        }
        if (updates.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            manager.setComponentEnabledSettings(updates.map { (name, state) ->
                PackageManager.ComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP)
            })
        } else {
            updates.forEach { (name, state) ->
                manager.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
