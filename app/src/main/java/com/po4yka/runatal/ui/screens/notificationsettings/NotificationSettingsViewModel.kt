package com.po4yka.runatal.ui.screens.notificationsettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.notification.NotificationKind
import com.po4yka.runatal.notification.NotificationPublisher
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Requested switches remain distinct from whether Android currently allows delivery. */
@HiltViewModel
internal class NotificationSettingsViewModel @Inject constructor(
    private val userPreferencesManager: UserPreferencesRepository,
    private val publisher: NotificationPublisher
) : ViewModel() {
    private val writeError = MutableStateFlow<String?>(null)

    val uiState: StateFlow<NotificationSettingsUiState> = combine(
        userPreferencesManager.notificationPreferencesFlow, publisher.access, writeError
    ) { prefs, access, error ->
        NotificationSettingsUiState(prefs.dailyQuote, prefs.streak, prefs.packUpdates,
            access.permissionGranted, access.appEnabled,
            access.allows(NotificationKind.DAILY), access.allows(NotificationKind.STREAK),
            access.allows(NotificationKind.PACKS), errorMessage = error)
    }.retryWhen { exception, _ ->
        if (exception !is IOException) return@retryWhen false
        emit(NotificationSettingsUiState(errorMessage = "Notification settings unavailable"))
        delay(READ_RETRY_MS)
        true
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), NotificationSettingsUiState())

    fun refreshSystemAccess() { publisher.refreshAccess() }

    fun updateDailyQuote(enabled: Boolean) = update {
        userPreferencesManager.updateDailyQuoteNotifications(enabled)
    }

    fun updateStreak(enabled: Boolean) = update {
        userPreferencesManager.updateStreakNotifications(enabled)
    }

    fun updatePackUpdates(enabled: Boolean) = update {
        userPreferencesManager.updatePackUpdateNotifications(enabled)
    }

    private fun update(action: suspend () -> Unit) {
        viewModelScope.launch {
            writeError.value = null
            try {
                action()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: IOException) {
                writeError.value = "Couldn't save notification settings. Try again."
            }
        }
    }
}

/** Desired preferences and observed system permission/channel status. */
data class NotificationSettingsUiState(
    val dailyQuote: Boolean = true,
    val streak: Boolean = true,
    val packUpdates: Boolean = true,
    val permissionGranted: Boolean = false,
    val appEnabled: Boolean = false,
    val dailyAllowed: Boolean = false,
    val streakAllowed: Boolean = false,
    val packsAllowed: Boolean = false,
    val errorMessage: String? = null
) {
    /** A system restriction applies to all reminders. Show it once above the list. */
    val deliveryNotice: String?
        get() = when {
            errorMessage != null -> errorMessage
            !permissionGranted -> "Allow notifications to receive reminders."
            !appEnabled -> "Notifications are off in Android settings."
            else -> null
        }

    /** Show channel restrictions only when Android permits notifications for the app. */
    fun reminderText(description: String, requested: Boolean, channelAllowed: Boolean): String =
        if (requested && !channelAllowed && deliveryNotice == null) {
            "$description This channel is off in Android settings."
        } else {
            description
        }
}

private const val READ_RETRY_MS = 2_000L
