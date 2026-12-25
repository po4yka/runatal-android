package com.po4yka.runatal.util

import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AppIconManagerTest {
    @Test
    @Config(sdk = [34])
    fun `modern Android receives one atomic alias update`() {
        val context = RuntimeEnvironment.getApplication()
        val manager = mockk<PackageManager>(relaxed = true)
        val updates = slot<List<PackageManager.ComponentEnabledSetting>>()
        AppIconManager(context, StandardTestDispatcher()).updateAliases(manager, AppIconVariant.DARK)
        verify(exactly = 1) { manager.setComponentEnabledSettings(capture(updates)) }
        val enabled = updates.captured.filter { it.enabledState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        assertThat(enabled.map { it.componentName })
            .containsExactly(ComponentName(context, AppIconVariant.DARK.aliasClassName))
        assertThat(updates.captured).hasSize(AppIconVariant.entries.size)
        verify(exactly = 0) { manager.setComponentEnabledSetting(any(), any(), any()) }
    }

    @Test
    @Config(sdk = [30])
    fun `failed activation cannot remove the current launcher on older Android`() {
        val context = RuntimeEnvironment.getApplication()
        val manager = mockk<PackageManager>(relaxed = true)
        val next = ComponentName(context, AppIconVariant.DARK.aliasClassName)
        every { manager.setComponentEnabledSetting(next, any(), any()) } throws SecurityException()
        val result = runCatching {
            AppIconManager(context, StandardTestDispatcher()).updateAliases(manager, AppIconVariant.DARK)
        }
        assertThat(result.exceptionOrNull()).isInstanceOf(SecurityException::class.java)
        verify(exactly = 0) {
            manager.setComponentEnabledSetting(any(), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, any())
        }
    }
}
