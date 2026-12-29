package com.superandroid.feature.health

import androidx.compose.runtime.Immutable
import com.superandroid.core.domain.model.BatteryTelemetry
import com.superandroid.core.domain.model.HealthDiagnosticItem
import com.superandroid.core.domain.model.SpecialAccessAppAudit
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class HealthUiState(
    val isRefreshing: Boolean = false,
    val isActionRunning: Boolean = false,
    val battery: BatteryTelemetry = BatteryTelemetry(),
    val diagnostics: ImmutableList<HealthDiagnosticItem> = persistentListOf(),
    val specialAccessApps: ImmutableList<SpecialAccessAppAudit> = persistentListOf(),
    val orphanedMediaCount: Int = 0,
    val securityPatch: String = "",
    val canCompileArt: Boolean = false,
    val canRunFstrim: Boolean = false,
    val actionStatus: String? = null,
)
