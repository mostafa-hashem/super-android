package com.superandroid.feature.smartclean.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.MediaThumbnail
import com.superandroid.core.designsystem.components.SafetyBadge
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface
import com.superandroid.feature.smartclean.SmartCleanUiState

@Composable
internal fun SmartCleanResultsSection(
    state: SmartCleanUiState,
    accentA: Color,
    accentB: Color,
    contentPadding: PaddingValues,
    isCleaning: Boolean,
    onToggleCategory: (CleanCategory) -> Unit,
    onToggleCandidate: (String) -> Unit,
    onPreviewCandidate: (CleanCandidate) -> Unit,
    onRequestClean: () -> Unit,
    onRescan: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val listAlpha by animateFloatAsState(
        targetValue = if (isCleaning) 0.56f else 1f,
        animationSpec = tween(220),
        label = "resultsCleaningAlpha",
    )

    if (state.candidates.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().padding(contentPadding).padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.successEmerald,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(stringResource(R.string.sc_all_clean_title), style = SuperTextStyles.Title, color = colors.inkPrimary)
                    Text(
                        stringResource(R.string.sc_all_clean_body),
                        style = SuperTextStyles.Body,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = onRescan) { Text(stringResource(R.string.action_scan)) }
                }
            }
        }
        return
    }

    val grouped = state.candidates.groupBy { it.category }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = listAlpha },
            contentPadding =
                PaddingValues(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 92.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.restrictedPathsCount > 0) {
                item {
                    LiquidGlassSurface(elevation = GlassElevation.Card, isDarkTheme = colors.isDark, accentColor = colors.warningAmber) {
                        Text(
                            text = stringResource(R.string.sc_partial_warning, state.restrictedPathsCount),
                            style = SuperTextStyles.Micro,
                            color = colors.warningAmber,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }
            items(grouped.entries.toList(), key = { it.key.name }) { (category, list) ->
                val isExpanded = category in state.expandedCategories
                val totalBytes = list.sumOf { it.sizeBytes }
                val safetyTag = if (list.all { it.safetyTag == SafetyTag.SAFE }) SafetyTag.SAFE else SafetyTag.REVIEW

                LiquidGlassSurface(
                    modifier = Modifier.fillMaxWidth().animateItem(),
                    elevation = GlassElevation.Card,
                    isDarkTheme = colors.isDark,
                    cornerRadius = 18.dp,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isCleaning) { onToggleCategory(category) }
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accentA, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(categoryTitle(category), style = SuperTextStyles.Heading, color = colors.inkPrimary)
                                Text(
                                    text = "${list.count { it.isSelected }} / ${list.size}",
                                    style = SuperTextStyles.Micro,
                                    color = colors.inkMuted,
                                )
                            }
                            SafetyBadge(tag = safetyTag)
                            Spacer(modifier = Modifier.width(8.dp))
                            LtrIsolatedText(
                                text = ByteFormatter.format(totalBytes),
                                style = SuperTextStyles.BodyMedium.copy(fontFeatureSettings = SuperTextStyles.TabularFeature),
                                color = colors.inkPrimary,
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = colors.inkMuted,
                            )
                        }
                        if (isExpanded) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                                list.take(50).forEach { candidate ->
                                    CandidateRow(
                                        candidate = candidate,
                                        enabled = !isCleaning,
                                        onToggle = { onToggleCandidate(candidate.id) },
                                        onPreview = { onPreviewCandidate(candidate) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.pendingConfirmationPlan == null && !isCleaning) {
            LiquidGlassSurface(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .fillMaxWidth(),
                elevation = GlassElevation.Bar,
                isDarkTheme = colors.isDark,
                accentColor = accentA,
                cornerRadius = 24.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text =
                                stringResource(
                                    R.string.sc_selected_summary,
                                    state.selectedCandidates.size,
                                    ByteFormatter.format(state.selectedTotalBytes),
                                ),
                            style = SuperTextStyles.BodyMedium.copy(fontFeatureSettings = SuperTextStyles.TabularFeature),
                            color = colors.inkPrimary,
                        )
                    }
                    Box(
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (state.selectedCandidates.isNotEmpty()) accentB else colors.inkSubtle)
                                .clickable(enabled = state.selectedCandidates.isNotEmpty(), onClick = onRequestClean)
                                .padding(horizontal = 22.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.action_clean),
                            style = SuperTextStyles.BodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(
    candidate: CleanCandidate,
    enabled: Boolean,
    onToggle: () -> Unit,
    onPreview: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val canPreview = candidate.category != CleanCategory.APP_CACHES
    val isDir = candidate.category == CleanCategory.EMPTY_FOLDERS || candidate.category == CleanCategory.ORPHAN_CORPSES
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, onClick = onToggle)
                .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = candidate.isSelected, enabled = enabled, onCheckedChange = { onToggle() })
        if (canPreview) {
            MediaThumbnail(
                path = candidate.path,
                isDirectory = isDir,
                size = 40.dp,
                modifier = Modifier.clickable(enabled = enabled, onClick = onPreview),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.displayName,
                style = SuperTextStyles.Body,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LtrIsolatedText(
                text = candidate.detailHint.ifEmpty { candidate.path },
                style = SuperTextStyles.Micro,
                color = colors.inkSubtle,
                maxLines = 1,
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        LtrIsolatedText(
            text = ByteFormatter.format(candidate.sizeBytes),
            style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = SuperTextStyles.TabularFeature),
            color = colors.inkMuted,
        )
        if (canPreview) {
            IconButton(
                onClick = onPreview,
                enabled = enabled,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Visibility,
                    contentDescription = stringResource(R.string.action_preview),
                    tint = colors.inkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun categoryTitle(category: CleanCategory): String =
    stringResource(
        when (category) {
            CleanCategory.APP_CACHES -> R.string.sc_cat_app_caches
            CleanCategory.LOGS_AND_TEMP -> R.string.sc_cat_logs_temp
            CleanCategory.THUMBNAILS -> R.string.sc_cat_thumbnails
            CleanCategory.EMPTY_FOLDERS -> R.string.sc_cat_empty_dirs
            CleanCategory.ORPHAN_CORPSES -> R.string.sc_cat_corpses
            CleanCategory.MESSENGER_CACHE -> R.string.sc_cat_messenger_cache
            CleanCategory.MESSENGER_MEDIA -> R.string.sc_cat_messenger_media
            CleanCategory.OBSOLETE_APKS -> R.string.sc_cat_obsolete_apks
            CleanCategory.EXACT_DUPLICATES -> R.string.sc_cat_duplicates
            CleanCategory.NEAR_DUPLICATE_PHOTOS -> R.string.sc_cat_near_duplicates
            CleanCategory.DUPLICATE_ARCHIVES -> R.string.sc_cat_archives
            CleanCategory.LARGE_OLD_FILES -> R.string.sc_cat_large_old
        },
    )
