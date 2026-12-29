package com.superandroid.feature.storage

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.GlowingCircularCta
import com.superandroid.core.designsystem.components.InlineCoralConfirmationBar
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.components.MediaPreviewDialog
import com.superandroid.core.designsystem.components.MediaThumbnail
import com.superandroid.core.designsystem.components.OrbitalDualRingScanner
import com.superandroid.core.designsystem.components.SafetyBadge
import com.superandroid.core.designsystem.haptics.LocalHapticEngine
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassOrbSurface
import com.superandroid.core.liquidglass.LiquidGlassSurface
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot

private val ChartColors =
    listOf(
        Color(0xFF26D4EC),
        Color(0xFFC074FC),
        Color(0xFF5C7CFA),
        Color(0xFF26D498),
        Color(0xFFEC4EAE),
        Color(0xFFFBB040),
    )

@Composable
fun StorageLensScreen(
    contentPadding: PaddingValues,
    viewModel: StorageLensViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalSuperColors.current
    val haptics = LocalHapticEngine.current
    val context = LocalContext.current
    val (accentA, accentB) = colors.accentPair(SuperMode.STORAGE_LENS)
    var previewNode by remember { mutableStateOf<StorageNode?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.phase) {
            StorageLensPhase.HERO -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            top = contentPadding.calculateTopPadding() + 8.dp,
                            bottom = contentPadding.calculateBottomPadding() + 24.dp,
                            start = 18.dp,
                            end = 18.dp,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        Box(modifier = Modifier.size(182.dp), contentAlignment = Alignment.Center) {
                            LiquidGlassOrbSurface(
                                accentA = accentA,
                                accentB = accentB,
                                onTouchImpulse = { haptics?.tick() },
                            )
                        }
                    }
                    item {
                        Text(
                            stringResource(R.string.storage_headline),
                            style = SuperTextStyles.Hero,
                            color = colors.inkPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.storage_subtitle),
                            style = SuperTextStyles.Body,
                            color = colors.inkMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            state.volumes.forEach { vol ->
                                val selected = state.selectedVolume?.id == vol.id
                                LiquidGlassSurface(
                                    elevation = GlassElevation.Card,
                                    isDarkTheme = colors.isDark,
                                    tintColor = if (selected) accentA.copy(alpha = 0.28f) else null,
                                    accentColor = accentA,
                                    onClick = { viewModel.selectVolume(vol) },
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                        Text(vol.label, style = SuperTextStyles.BodyMedium, color = colors.inkPrimary)
                                        LtrIsolatedText(
                                            stringResource(
                                                R.string.storage_vol_free_of,
                                                ByteFormatter.format(vol.userFreeBytes),
                                                ByteFormatter.format(vol.userTotalBytes),
                                            ),
                                        )
                                        if (vol.systemReservedBytes > 0L) {
                                            Text(
                                                stringResource(
                                                    R.string.storage_system_reserved,
                                                    ByteFormatter.format(vol.systemReservedBytes),
                                                ),
                                                style = SuperTextStyles.Micro,
                                                color = colors.inkSubtle,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        GlowingCircularCta(
                            label = stringResource(R.string.action_map),
                            accentA = accentA,
                            accentB = accentB,
                            onClick = {
                                haptics?.click()
                                viewModel.startMap()
                            },
                        )
                    }
                }
            }

            StorageLensPhase.SCANNING -> {
                Box(modifier = Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
                    OrbitalDualRingScanner(
                        accentA = accentA,
                        accentB = accentB,
                        discoveredBytes = state.discoveredBytes,
                        currentPath = state.currentPath,
                        stages = state.stages,
                        stageTitleResolver = { stage ->
                            when (stage.id) {
                                "layout" -> context.getString(R.string.storage_stage_layout)
                                "folders" -> context.getString(R.string.storage_stage_folders)
                                "sizing" -> context.getString(R.string.storage_stage_sizing)
                                else -> context.getString(R.string.storage_stage_ranking)
                            }
                        },
                        onCancel = viewModel::cancelScan,
                    )
                }
            }

            StorageLensPhase.EXPLORER -> {
                Column(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(top = contentPadding.calculateTopPadding()),
                ) {
                    // Breadcrumb navigation bar.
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
                            IconButton(onClick = viewModel::navigateUp) {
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
                                onClick = { viewModel.navigateToBreadcrumb(idx) },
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

                    // View tabs.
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
                                onClick = { viewModel.selectTab(tab) },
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
                                    onToggleStyle = viewModel::toggleVisualMapStyle,
                                    onTapChild = viewModel::drillDown,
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
                                                Modifier.fillMaxWidth().height(
                                                    8.dp,
                                                ).clip(RoundedCornerShape(999.dp)).background(colors.glassRaised),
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
                                        if (node.isDirectory) {
                                            viewModel.drillDown(node)
                                        } else {
                                            previewNode = node
                                        }
                                    },
                                    onPreview = { previewNode = node },
                                    onWhitelist = { viewModel.addToWhitelist(node) },
                                    onTrash = { viewModel.requestMoveToTrash(node) },
                                )
                            }
                        }
                    }
                }
            }
        }

        state.pendingTrashNode?.let { node ->
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(contentPadding)
                        .padding(16.dp),
            ) {
                InlineCoralConfirmationBar(
                    title = stringResource(R.string.sc_confirm_title),
                    subtitle = "${node.name} · ${ByteFormatter.format(node.sizeBytes)}",
                    confirmLabel = stringResource(R.string.action_confirm),
                    isPermanentDelete = false,
                    onConfirm = viewModel::confirmMoveToTrash,
                    onCancel = viewModel::cancelTrash,
                )
            }
        }
    }

    previewNode?.let { node ->
        val canTrash = !node.isProtected && !node.isRestricted
        MediaPreviewDialog(
            path = node.path,
            displayName = node.name,
            sizeBytes = node.sizeBytes,
            isDirectory = node.isDirectory,
            primaryActionLabel = if (canTrash) stringResource(R.string.action_move_to_trash) else null,
            primaryActionIsDanger = canTrash,
            onPrimaryAction =
                if (canTrash) {
                    {
                        viewModel.requestMoveToTrash(node)
                        previewNode = null
                    }
                } else {
                    null
                },
            onDismiss = { previewNode = null },
        )
    }
}

@Composable
private fun GlassSunburstCard(
    activeNode: StorageNode?,
    style: VisualMapStyle,
    onToggleStyle: () -> Unit,
    onTapChild: (StorageNode) -> Unit,
) {
    val colors = LocalSuperColors.current
    val children = activeNode?.children?.take(6).orEmpty()
    val total = children.sumOf { it.sizeBytes }.coerceAtLeast(1L).toFloat()

    LiquidGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        elevation = GlassElevation.Card,
        isDarkTheme = colors.isDark,
        cornerRadius = 22.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(activeNode?.name ?: "", style = SuperTextStyles.Heading, color = colors.inkPrimary)
                LiquidGlassSurface(elevation = GlassElevation.Pill, isDarkTheme = colors.isDark, onClick = onToggleStyle) {
                    Text(
                        text =
                            stringResource(
                                if (style == VisualMapStyle.SUNBURST) R.string.storage_bubble_label else R.string.storage_sunburst_label,
                            ),
                        style = SuperTextStyles.Micro,
                        color = colors.inkPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Box(modifier = Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    modifier =
                        Modifier
                            .size(200.dp)
                            .pointerInput(children, style) {
                                detectTapGestures { tap ->
                                    if (children.isEmpty() || style != VisualMapStyle.SUNBURST) return@detectTapGestures
                                    val dx = tap.x - size.width / 2f
                                    val dy = tap.y - size.height / 2f
                                    val dist = hypot(dx, dy)
                                    val minDim = minOf(size.width, size.height).toFloat()
                                    val minR = minDim * 0.24f
                                    val maxR = minDim * 0.50f
                                    if (dist in minR..maxR) {
                                        // Convert touch vector to degrees clockwise from 12 o'clock (-90°).
                                        var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                                        if (angle < 0f) angle += 360f
                                        var cursor = 0f
                                        for (child in children) {
                                            val sweep = ((child.sizeBytes / total) * 360f).coerceAtLeast(4f)
                                            if (angle in cursor..(cursor + sweep)) {
                                                if (child.isDirectory) onTapChild(child)
                                                break
                                            }
                                            cursor += sweep
                                        }
                                    }
                                }
                            },
                ) {
                    if (style == VisualMapStyle.SUNBURST) {
                        val stroke = 24.dp.toPx()
                        var startAngle = -90f
                        children.forEachIndexed { i, child ->
                            val sweep = ((child.sizeBytes / total) * 360f).coerceAtLeast(4f)
                            drawArc(
                                color = ChartColors[i % ChartColors.size],
                                startAngle = startAngle,
                                sweepAngle = (sweep - 2f).coerceAtLeast(2f),
                                useCenter = false,
                                topLeft = Offset(stroke, stroke),
                                size = Size(size.width - stroke * 2f, size.height - stroke * 2f),
                                style = Stroke(width = stroke, cap = StrokeCap.Butt),
                            )
                            startAngle += sweep
                        }
                    } else {
                        children.forEachIndexed { i, child ->
                            val ratio = (child.sizeBytes / total).coerceIn(0.08f, 0.45f)
                            val radius = (size.minDimension * ratio * 0.65f).coerceIn(18f, 70f)
                            val angle = i * (Math.PI * 2.0 / children.size.coerceAtLeast(1))
                            val dist = size.minDimension * 0.28f
                            drawCircle(
                                color = ChartColors[i % ChartColors.size].copy(alpha = 0.72f),
                                radius = radius,
                                center =
                                    Offset(
                                        size.width / 2f + kotlin.math.cos(angle).toFloat() * dist,
                                        size.height / 2f + kotlin.math.sin(angle).toFloat() * dist,
                                    ),
                            )
                        }
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    LtrIsolatedText(
                        text = ByteFormatter.format(activeNode?.sizeBytes ?: 0L),
                        style = SuperTextStyles.MetricValue,
                        color = colors.inkPrimary,
                    )
                    Text(
                        stringResource(R.string.storage_files_count, activeNode?.fileCount ?: 0),
                        style = SuperTextStyles.Micro,
                        color = colors.inkMuted,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            children.forEachIndexed { idx, child ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onTapChild(child) }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(ChartColors[idx % ChartColors.size]))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        child.name,
                        style = SuperTextStyles.Micro,
                        color = colors.inkPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    LtrIsolatedText(ByteFormatter.format(child.sizeBytes))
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
                IconButton(onClick = { shareWithFileProvider(context, node.path) }) {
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

private fun shareWithFileProvider(
    context: Context,
    path: String,
) {
    runCatching {
        val file = File(path)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.action_share)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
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
