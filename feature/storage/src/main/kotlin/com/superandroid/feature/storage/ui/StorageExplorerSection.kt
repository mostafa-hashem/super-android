package com.superandroid.feature.storage.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.MediaThumbnail
import com.superandroid.core.designsystem.components.SafetyBadge
import com.superandroid.core.designsystem.components.sharePathWithFileProvider
import com.superandroid.core.designsystem.feedback.AppFeedback
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.storage.StorageLensTab
import com.superandroid.feature.storage.StorageLensUiState

@Composable
internal fun StorageExplorerSection(
    state: StorageLensUiState,
    accentA: Color,
    contentPadding: PaddingValues,
    onNavigateUp: () -> Unit,
    onNavigateToBreadcrumb: (Int) -> Unit,
    onSelectTab: (StorageLensTab) -> Unit,
    onToggleVisualMapStyle: () -> Unit,
    onDrillDown: (StorageNode) -> Unit,
    onPreviewNode: (StorageNode) -> Unit,
    onWhitelist: (StorageNode) -> Unit,
    onTrash: (StorageNode) -> Unit,
) {
    val colors = LocalSuperColors.current

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(top = contentPadding.calculateTopPadding()),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (state.breadcrumbStack.size > 1) {
                IconButton(onClick = onNavigateUp) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_up),
                        tint = colors.inkPrimary,
                    )
                }
            }
            state.breadcrumbStack.forEachIndexed { idx, crumb ->
                LiquidGlassSurface(
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    onClick = { onNavigateToBreadcrumb(idx) },
                ) {
                    Text(
                        text = crumb.name,
                        style = SuperTextStyles.Micro,
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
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
            StorageLensTab.entries.forEach { tab ->
                val selected = state.activeTab == tab
                LiquidGlassSurface(
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    tintColor = if (selected) accentA.copy(alpha = 0.34f) else null,
                    onClick = { onSelectTab(tab) },
                ) {
                    Text(
                        text = tabLabel(tab),
                        style = SuperTextStyles.Micro.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        val nodesToShow =
            when (state.activeTab) {
                StorageLensTab.VISUAL_MAP -> state.activeNode?.children.orEmpty()
                StorageLensTab.FOLDERS -> state.activeNode?.children.orEmpty()
                StorageLensTab.LARGE_FILES -> state.largestFiles
                StorageLensTab.UNTOUCHED -> state.untouchedFiles
                StorageLensTab.FILE_TYPES -> emptyList()
            }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 80.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.activeTab == StorageLensTab.VISUAL_MAP) {
                item {
                    GlassSunburstCard(
                        activeNode = state.activeNode,
                        style = state.visualMapStyle,
                        onToggleStyle = onToggleVisualMapStyle,
                        onTapChild = onDrillDown,
                    )
                }
            }
            if (state.activeTab == StorageLensTab.FILE_TYPES) {
                val totalTypeBytes = state.typeBreakdown.values.sum().coerceAtLeast(1L).toFloat()
                items(state.typeBreakdown.entries.sortedByDescending { it.value }, key = { it.key.name }) { (cat, bytes) ->
                    LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(cat.name, style = SuperTextStyles.BodyMedium, color = colors.inkPrimary)
                                LtrIsolatedText(ByteFormatter.format(bytes), color = colors.inkPrimary)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(colors.glassRaised),
                            ) {
                                Box(
                                    modifier =
                                        Modifier
                                            .fillMaxWidth((bytes / totalTypeBytes).coerceIn(0.02f, 1f))
                                            .height(8.dp)
                                            .background(accentA),
                                )
                            }
                        }
                    }
                }
            } else if (nodesToShow.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.storage_empty_folder),
                        style = SuperTextStyles.Body,
                        color = colors.inkMuted,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            } else {
                items(nodesToShow, key = { it.path }) { node ->
                    StorageNodeRow(
                        node = node,
                        accentColor = accentA,
                        onTap = {
                            if (node.isDirectory) onDrillDown(node) else onPreviewNode(node)
                        },
                        onPreview = { onPreviewNode(node) },
                        onWhitelist = { onWhitelist(node) },
                        onTrash = { onTrash(node) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageNodeRow(
    node: StorageNode,
    accentColor: Color,
    onTap: () -> Unit,
    onPreview: () -> Unit,
    onWhitelist: () -> Unit,
    onTrash: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val context = LocalContext.current
    val unavailableMsg = stringResource(R.string.preview_unavailable)

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        cornerRadius = 16.dp,
        onClick = onTap,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (node.isDirectory) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                MediaThumbnail(
                    path = node.path,
                    isDirectory = false,
                    size = 38.dp,
                    modifier = Modifier.clickable(onClick = onPreview),
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    node.name,
                    style = SuperTextStyles.BodyMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LtrIsolatedText(node.path, maxLines = 1)
                if (node.requiresShizuku) {
                    Text(stringResource(R.string.badge_requires_shizuku), style = SuperTextStyles.Micro, color = colors.infoSky)
                } else if (node.isProtected) {
                    SafetyBadge(tag = SafetyTag.PROTECTED)
                }
            }
            LtrIsolatedText(
                ByteFormatter.format(node.sizeBytes),
                style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = SuperTextStyles.TabularFeature),
                color = colors.inkPrimary,
            )
            if (!node.isDirectory && !node.isRestricted) {
                IconButton(onClick = onPreview) {
                    Icon(
                        Icons.Rounded.Visibility,
                        contentDescription = stringResource(R.string.action_preview),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        if (!sharePathWithFileProvider(context, node.path)) {
                            AppFeedback.showToast(context, unavailableMsg)
                        }
                    },
                ) {
                    Icon(
                        Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = colors.inkMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onWhitelist) {
                Icon(
                    Icons.Rounded.Shield,
                    contentDescription = stringResource(R.string.action_whitelist),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (!node.isProtected && !node.isRestricted) {
                IconButton(onClick = onTrash) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.action_clean),
                        tint = colors.dangerCoral,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun tabLabel(tab: StorageLensTab): String =
    stringResource(
        when (tab) {
            StorageLensTab.VISUAL_MAP -> R.string.storage_tab_map
            StorageLensTab.FOLDERS -> R.string.storage_tab_folders
            StorageLensTab.LARGE_FILES -> R.string.storage_tab_large
            StorageLensTab.FILE_TYPES -> R.string.storage_tab_types
            StorageLensTab.UNTOUCHED -> R.string.storage_tab_untouched
        },
    )
