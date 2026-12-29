package com.superandroid.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Immutable
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.superandroid.core.data.db.ExclusionDao
import com.superandroid.core.data.prefs.PreferencesRepository
import com.superandroid.core.data.prefs.UserPreferences
import com.superandroid.core.domain.model.AppLanguage
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.ExclusionKind
import com.superandroid.core.domain.model.ExclusionRule
import com.superandroid.core.domain.model.PrivilegePreference
import com.superandroid.core.domain.model.ThemeMode
import com.superandroid.core.liquidglass.GlassTier
import com.superandroid.core.privilege.PrivilegeCoordinator
import com.superandroid.core.privilege.PrivilegeStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val prefs: UserPreferences = UserPreferences(),
    val privilegeStatus: PrivilegeStatus = PrivilegeStatus(),
    val exclusions: ImmutableList<ExclusionRule> = persistentListOf(),
)

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val prefsRepo: PreferencesRepository,
        private val privilegeCoordinator: PrivilegeCoordinator,
        private val exclusionDao: ExclusionDao,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SettingsUiState())
        val state: StateFlow<SettingsUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                prefsRepo.preferences.collect { p ->
                    _state.update { it.copy(prefs = p) }
                }
            }
            viewModelScope.launch {
                privilegeCoordinator.status.collect { s ->
                    _state.update { it.copy(privilegeStatus = s) }
                }
            }
            viewModelScope.launch {
                exclusionDao.observeAll().collect { rows ->
                    val list =
                        rows.map {
                            ExclusionRule(
                                id = it.id,
                                kind = runCatching { ExclusionKind.valueOf(it.kind) }.getOrDefault(ExclusionKind.PATH),
                                value = it.value,
                                label = it.label,
                                createdAtMs = it.createdAtMs,
                            )
                        }.toImmutableList()
                    _state.update { it.copy(exclusions = list) }
                }
            }
        }

        fun setTheme(mode: ThemeMode) {
            viewModelScope.launch { prefsRepo.updateTheme(mode) }
        }

        fun setGlassTier(tier: GlassTier) {
            viewModelScope.launch { prefsRepo.updateGlassTier(tier) }
        }

        fun setMaterialYou(enabled: Boolean) {
            viewModelScope.launch { prefsRepo.updateMaterialYou(enabled) }
        }

        fun setHighContrast(enabled: Boolean) {
            viewModelScope.launch { prefsRepo.updateHighContrast(enabled) }
        }

        fun setDeleteMode(mode: DeleteMode) {
            viewModelScope.launch { prefsRepo.updateDeleteMode(mode) }
        }

        fun setHaptics(enabled: Boolean) {
            viewModelScope.launch { prefsRepo.updateHaptics(enabled) }
        }

        fun setReminder(enabled: Boolean) {
            viewModelScope.launch { prefsRepo.updatePeriodicReminder(enabled) }
        }

        fun setRootOptIn(enabled: Boolean) {
            val pref = if (enabled) PrivilegePreference.ROOT_OPT_IN else PrivilegePreference.AUTO_SHIZUKU
            viewModelScope.launch {
                prefsRepo.updatePrivilegePreference(pref)
                privilegeCoordinator.setPreference(pref)
            }
        }

        fun requestShizukuPermission() {
            privilegeCoordinator.requestShizukuPermission()
        }

        fun setLanguage(language: AppLanguage) {
            viewModelScope.launch {
                prefsRepo.updateLanguage(language)
                val locales =
                    if (language.tag.isEmpty()) {
                        LocaleListCompat.getEmptyLocaleList()
                    } else {
                        LocaleListCompat.forLanguageTags(language.tag)
                    }
                AppCompatDelegate.setApplicationLocales(locales)
            }
        }

        fun removeExclusion(id: String) {
            viewModelScope.launch { exclusionDao.deleteById(id) }
        }

        fun openAccessibilitySettings() {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }

        fun openExternalUrl(url: String) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
