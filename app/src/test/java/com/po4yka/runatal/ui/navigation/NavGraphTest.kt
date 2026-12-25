package com.po4yka.runatal.ui.navigation

import androidx.navigation3.runtime.NavKey
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NavGraphTest {
    @Test
    fun `startup waits for completion and preserves restored destinations`() {
        assertThat(startupRoot(QuoteRoute, false)).isEqualTo(OnboardingRoute)
        assertThat(startupRoot(OnboardingRoute, false)).isNull()
        assertThat(startupRoot(OnboardingRoute, true)).isEqualTo(QuoteRoute)
        assertThat(startupRoot(null, true)).isEqualTo(QuoteRoute)
        assertThat(startupRoot(ShareRoute(42), true)).isNull()
        assertThat(startupRoot(SettingsRoute, true)).isNull()
    }

    @Test
    fun `rapid taps cannot duplicate a detail or pop the underlying screen`() {
        val stack = mutableListOf<NavKey>(SettingsRoute)
        repeat(2) { stack.pushDetail(PacksRoute) }
        repeat(2) { stack.pushDetail(PackDetailRoute(3)) }
        assertThat(stack).containsExactly(SettingsRoute, PacksRoute, PackDetailRoute(3)).inOrder()
        repeat(2) { stack.popDetail(PackDetailRoute(3)) }
        assertThat(stack).containsExactly(SettingsRoute, PacksRoute).inOrder()
        stack.popDetail(PacksRoute)
        stack.popDetail(SettingsRoute)
        assertThat(stack).containsExactly(SettingsRoute)
    }
}
