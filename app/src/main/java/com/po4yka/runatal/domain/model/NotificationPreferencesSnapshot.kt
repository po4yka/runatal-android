package com.po4yka.runatal.domain.model

/** Requested settings read without substituting defaults for a storage failure. */
data class NotificationPreferencesSnapshot(
    val dailyQuote: Boolean,
    val streak: Boolean,
    val packUpdates: Boolean,
    val script: RunicScript
)
