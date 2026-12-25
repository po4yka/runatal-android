package com.po4yka.runatal.ui.screens.about

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AboutLinksTest {
    @Test
    fun `show a copyable address if Android cannot open the project link`() {
        for (failure in listOf(ActivityNotFoundException(), SecurityException())) {
            val context = object : ContextWrapper(RuntimeEnvironment.getApplication()) {
                override fun startActivity(intent: Intent) {
                    assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
                    assertThat(intent.dataString).isEqualTo("https://github.com/po4yka/runatal-android")
                    throw failure
                }
            }
            assertThat(openSourceRepository(context)).isFalse()
        }
    }
}
