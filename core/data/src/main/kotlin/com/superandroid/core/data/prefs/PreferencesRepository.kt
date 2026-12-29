package com.superandroid.core.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.superandroid.core.domain.model.AppLanguage
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.PrivilegePreference
import com.superandroid.core.domain.model.ThemeMode
import com.superandroid.core.liquidglass.GlassTier
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.superPrefsStore by preferencesDataStore(name = "super_android_prefs")

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK_OBSIDIAN,
    val glassTier: GlassTier = GlassTier.AUTO,
    val materialYouHarmony: Boolean = false,
    val highContrastManual: Boolean = false,
    val deleteMode: DeleteMode = DeleteMode.QUARANTINE_TRASH,
    val privilegePreference: PrivilegePreference = PrivilegePreference.AUTO_SHIZUKU,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val hapticsEnabled: Boolean = true,
    val periodicReminderEnabled: Boolean = false,
    val includeNearDuplicates: Boolean = false,
    val largeFileThresholdMb: Int = 50,
    val oldFileAgeDays: Int = 60,
    val onboardingCompleted: Boolean = false,
)

@Singleton
class PreferencesRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private object Keys {
            val THEME = stringPreferencesKey("theme_mode")
            val GLASS_TIER = stringPreferencesKey("glass_tier")
            val MATERIAL_YOU = booleanPreferencesKey("material_you_harmony")
            val HIGH_CONTRAST = booleanPreferencesKey("high_contrast_manual")
            val DELETE_MODE = stringPreferencesKey("delete_mode")
            val PRIVILEGE_PREF = stringPreferencesKey("privilege_preference")
            val LANGUAGE = stringPreferencesKey("language")
            val HAPTICS = booleanPreferencesKey("haptics_enabled")
            val REMINDER = booleanPreferencesKey("periodic_reminder_enabled")
            val NEAR_DUPLICATES = booleanPreferencesKey("include_near_duplicates")
            val LARGE_MB = intPreferencesKey("large_file_threshold_mb")
            val OLD_DAYS = intPreferencesKey("old_file_age_days")
            val ONBOARDED = booleanPreferencesKey("onboarding_completed")
        }

        val preferences: Flow<UserPreferences> =
            context.superPrefsStore.data.map { p ->
                UserPreferences(
                    themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: "") }.getOrDefault(ThemeMode.DARK_OBSIDIAN),
                    glassTier = runCatching { GlassTier.valueOf(p[Keys.GLASS_TIER] ?: "") }.getOrDefault(GlassTier.AUTO),
                    materialYouHarmony = p[Keys.MATERIAL_YOU] ?: false,
                    highContrastManual = p[Keys.HIGH_CONTRAST] ?: false,
                    deleteMode = runCatching { DeleteMode.valueOf(p[Keys.DELETE_MODE] ?: "") }.getOrDefault(DeleteMode.QUARANTINE_TRASH),
                    privilegePreference =
                        runCatching {
                            PrivilegePreference.valueOf(p[Keys.PRIVILEGE_PREF] ?: "")
                        }.getOrDefault(PrivilegePreference.AUTO_SHIZUKU),
                    language = runCatching { AppLanguage.valueOf(p[Keys.LANGUAGE] ?: "") }.getOrDefault(AppLanguage.SYSTEM),
                    hapticsEnabled = p[Keys.HAPTICS] ?: true,
                    periodicReminderEnabled = p[Keys.REMINDER] ?: false,
                    includeNearDuplicates = p[Keys.NEAR_DUPLICATES] ?: false,
                    largeFileThresholdMb = p[Keys.LARGE_MB] ?: 50,
                    oldFileAgeDays = p[Keys.OLD_DAYS] ?: 60,
                    onboardingCompleted = p[Keys.ONBOARDED] ?: false,
                )
            }

        suspend fun updateTheme(mode: ThemeMode) {
            context.superPrefsStore.edit { it[Keys.THEME] = mode.name }
        }

        suspend fun updateGlassTier(tier: GlassTier) {
            context.superPrefsStore.edit { it[Keys.GLASS_TIER] = tier.name }
        }

        suspend fun updateMaterialYou(enabled: Boolean) {
            context.superPrefsStore.edit { it[Keys.MATERIAL_YOU] = enabled }
        }

        suspend fun updateHighContrast(enabled: Boolean) {
            context.superPrefsStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
        }

        suspend fun updateDeleteMode(mode: DeleteMode) {
            context.superPrefsStore.edit { it[Keys.DELETE_MODE] = mode.name }
        }

        suspend fun updatePrivilegePreference(pref: PrivilegePreference) {
            context.superPrefsStore.edit { it[Keys.PRIVILEGE_PREF] = pref.name }
        }

        suspend fun updateLanguage(lang: AppLanguage) {
            context.superPrefsStore.edit { it[Keys.LANGUAGE] = lang.name }
        }

        suspend fun updateHaptics(enabled: Boolean) {
            context.superPrefsStore.edit { it[Keys.HAPTICS] = enabled }
        }

        suspend fun updatePeriodicReminder(enabled: Boolean) {
            context.superPrefsStore.edit { it[Keys.REMINDER] = enabled }
        }

        suspend fun updateIncludeNearDuplicates(enabled: Boolean) {
            context.superPrefsStore.edit { it[Keys.NEAR_DUPLICATES] = enabled }
        }

        suspend fun updateLargeThresholdMb(mb: Int) {
            context.superPrefsStore.edit { it[Keys.LARGE_MB] = mb }
        }

        suspend fun updateOldAgeDays(days: Int) {
            context.superPrefsStore.edit { it[Keys.OLD_DAYS] = days }
        }
    }
