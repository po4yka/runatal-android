package com.po4yka.runatal.data.preferences

import android.app.Application
import androidx.datastore.preferences.preferencesDataStoreFile
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.data.local.entity.QuoteEntity
import com.po4yka.runatal.di.DataStoreModule
import com.po4yka.runatal.di.DatabaseModule
import com.po4yka.runatal.domain.model.NotificationPreferencesSnapshot
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Give the production DataStore delegate a fresh process with an unreadable preferences file.
@Config(application = Application::class, sdk = [34], instrumentedPackages = ["com.po4yka.runatal.di"])
class PreferenceRecoveryTest {
    @Test
    fun `corrupt preferences recover without enabling reminders or deleting the Room library`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val quote = QuoteEntity(textLatin = "Keep this", author = "User", isUserCreated = true)
        val original = DatabaseModule.provideRunatalDatabase(context)
        val id = try {
            original.quoteDao().insert(quote)
        } finally {
            original.close()
        }

        val file = context.preferencesDataStoreFile("user_preferences")
        file.parentFile!!.mkdirs()
        val truncatedMessage = byteArrayOf(0x0a, 0x7f, 0x01)
        file.writeBytes(truncatedMessage)
        val manager = UserPreferencesManager(DataStoreModule.provideDataStore(context))
        val startup = manager.persistedPreferences.first()
        assertThat(startup.hasCompletedOnboarding).isFalse()
        assertThat(startup.widgetUpdateMode).isEqualTo(WidgetUpdateMode.MANUAL.persistedValue)
        assertThat(manager.notificationPreferencesFlow.first()).isEqualTo(
            NotificationPreferencesSnapshot(false, false, false, RunicScript.DEFAULT)
        )
        assertThat(file.readBytes()).isNotEqualTo(truncatedMessage)
        manager.updateHasCompletedOnboarding(true)
        assertThat(manager.persistedPreferences.first().hasCompletedOnboarding).isTrue()

        val reopened = DatabaseModule.provideRunatalDatabase(context)
        try {
            assertThat(reopened.quoteDao().getById(id)).isEqualTo(quote.copy(id = id))
        } finally {
            reopened.close()
        }
    }
}
