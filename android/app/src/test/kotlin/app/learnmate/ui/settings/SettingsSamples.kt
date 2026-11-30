package app.learnmate.ui.settings

import app.learnmate.data.api.FamilyDto

internal val SAMPLE_TYPED = "correct horse"
internal val SAMPLE_NEW = "brand new one"
internal val SAMPLE_SHORT = "short"

internal fun sampleFamily(
    telegram: Boolean = true,
    fallback: Boolean = true,
) = FamilyDto(
    childName = "Omar",
    grade = 7,
    outsideBooksAllowed = true,
    inactivityWarnS = 240,
    inactivityLockS = 300,
    telegramConnected = telegram,
    fallbackSet = fallback,
    telegramHandle = if (telegram) "omars_parent" else null,
    fallbackSetAt = if (fallback) "2026-11-02T10:00:00" else null,
)

internal fun sampleState(
    family: FamilyDto? = sampleFamily(),
    dialog: SettingsDialog? = null,
) = SettingsUiState(loading = false, family = family, dialog = dialog)
