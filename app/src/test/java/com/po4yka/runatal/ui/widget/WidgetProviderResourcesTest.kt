package com.po4yka.runatal.ui.widget

import android.app.Application
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [30, 34])
class WidgetProviderResourcesTest {
    @Test
    fun `only WorkManager controls periodic updates on both sides of API 31`() {
        RuntimeEnvironment.getApplication().resources.getXml(R.xml.runatal_widget_info).use { xml ->
            xml.nextTag()
            assertThat(xml.name).isEqualTo("appwidget-provider")
            val android = "http://schemas.android.com/apk/res/android"
            assertThat(xml.getAttributeIntValue(android, "updatePeriodMillis", -1)).isEqualTo(0)
        }
    }
}
