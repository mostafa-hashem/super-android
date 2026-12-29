package com.superandroid.feature.apps.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.SafetyBadge
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.AppInventoryItem
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.apps.AppFilter
import com.superandroid.feature.apps.AppIconImage
import com.superandroid.feature.apps.AppSort
import com.superandroid.feature.apps.AppsUiState

@Composable
internal fun AppsToolbar(
    state: AppsUiState,
    accentA: Color,
    accentB: Color,
    sortMenuExpanded: Boolean,
    onSortMenuExpandedChange: (Boolean) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectSort: (AppSort) -> Unit,
    onSelectFilter: (AppFilter) -> Unit,
    onOpenRestoreCenter: () -> Unit,
    onToggleBatchMode: () -> Unit,
) {
    val colors = LocalSuperColors.current
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(stringResource(R.string.apps_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.weight(1f),
        )
        Box {
            LiquidGlassSurface(
                elevation = GlassElevation.Pill,
                isDarkTheme = colors.isDark,
                onClick = { onSortMenuExpandedChange(true) },
            ) {
                Text(
                    text = stringResource(R.string.apps_sort_label),
                    style = SuperTextStyles.Micro,
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { onSortMenuExpandedChange(false) }) {
                AppSort.entries.forEach { sort ->
                    DropdownMenuItem(
                        text = { Text(sort.name.replace('_', ' ')) },
                        onClick = {
                            onSelectSort(sort)
                            onSortMenuExpandedChange(false)
                        },
                    )
                }
            }
        }
    }

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AppFilter.entries.forEach { filter ->
            val active = state.activeFilter == filter
            LiquidGlassSurface(
                elevation = GlassElevation.Pill,
                isDarkTheme = colors.isDark,
                tintColor = if (active) accentA.copy(alpha = 0.35f) else null,
                accentColor = accentA,
                onClick = { onSelectFilter(filter) },
            ) {
                Text(
                    text = filterLabel(filter),
                    style = SuperTextStyles.Micro.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        LiquidGlassSurface(
            elevation = GlassElevation.Pill,
            isDarkTheme = colors.isDark,
            onClick = onOpenRestoreCenter,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = null, tint = accentB, modifier = Modifier.size(14.dp))
                Text(
                    text = "${stringResource(R.string.apps_debloat_restore_center)} (${state.debloatRecords.size})",
                    style = SuperTextStyles.Micro,
                    color = colors.inkPrimary,
                )
            }
        }
        LiquidGlassSurface(
            elevation = GlassElevation.Pill,
            isDarkTheme = colors.isDark,
            onClick = onToggleBatchMode,
        ) {
            Text(
                text = stringResource(R.string.apps_batch_mode),
                style = SuperTextStyles.Micro,
                color = if (state.batchMode) accentA else colors.inkPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
    }
}

@Composable
internal fun AppListCard(
    app: AppInventoryItem,
    batchMode: Boolean,
    batchChecked: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val sizePrefix = if (app.storage.isEstimated) "~" else ""
    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        cornerRadius = 18.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (batchMode) {
                Checkbox(
                    checked = batchChecked,
                    onCheckedChange = { onClick() },
                    enabled = !app.isHardBlocked && !app.isSystemApp,
                )
            } else {
                AppIconImage(packageName = app.packageName, size = 40.dp)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    app.appName,
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LtrIsolatedText(app.packageName, maxLines = 1)
                if (app.isHardBlocked) {
                    Spacer(modifier = Modifier.height(3.dp))
                    SafetyBadge(tag = SafetyTag.CRITICAL_LOCKED)
                } else if (app.debloatTier == DebloatTier.RECOMMENDED) {
                    Spacer(modifier = Modifier.height(3.dp))
                    SafetyBadge(tag = SafetyTag.REVIEW)
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            LtrIsolatedText(
                text = "$sizePrefix${ByteFormatter.format(app.storage.totalBytes)}",
                style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = SuperTextStyles.TabularFeature),
                color = colors.inkPrimary,
            )
        }
    }
}

@Composable
internal fun AppsBatchActionBar(
    selectedCount: Int,
    progressLabel: String?,
    onUninstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        elevation = GlassElevation.Bar,
        isDarkTheme = colors.isDark,
        accentColor = colors.dangerCoral,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = progressLabel ?: stringResource(R.string.apps_selected_count, selectedCount),
                style = SuperTextStyles.BodyMedium,
                color = colors.inkPrimary,
            )
            TextButton(onClick = onUninstall) {
                Text(stringResource(R.string.apps_action_uninstall), color = colors.dangerCoral)
            }
        }
    }
}

@Composable
private fun filterLabel(filter: AppFilter): String =
    stringResource(
        when (filter) {
            AppFilter.ALL -> R.string.apps_filter_all
            AppFilter.USER -> R.string.apps_filter_user
            AppFilter.SYSTEM -> R.string.apps_filter_system
            AppFilter.BLOATWARE -> R.string.apps_filter_bloat
            AppFilter.DISABLED -> R.string.apps_filter_disabled
            AppFilter.SIDELOADED -> R.string.apps_filter_sideloaded
            AppFilter.UNUSED_30D -> R.string.apps_filter_unused_30
            AppFilter.UNUSED_90D -> R.string.apps_filter_unused_90
        },
    )
