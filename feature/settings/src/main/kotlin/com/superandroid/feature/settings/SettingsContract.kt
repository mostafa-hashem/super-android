package com.superandroid.feature.settings

import androidx.compose.runtime.Immutable
import com.superandroid.core.data.prefs.UserPreferences
import com.superandroid.core.domain.model.ExclusionRule
import com.superandroid.core.privilege.PrivilegeStatus
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val privilegeStatus: PrivilegeStatus = PrivilegeStatus(),
    val exclusions: ImmutableList<ExclusionRule> = persistentListOf(),
)
