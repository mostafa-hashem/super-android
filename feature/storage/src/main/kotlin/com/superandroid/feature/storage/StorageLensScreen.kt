package com.superandroid.feature.storage

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.InlineCoralConfirmationBar
import com.superandroid.core.designsystem.components.MediaPreviewDialog
import com.superandroid.core.designsystem.components.OrbitalDualRingScanner
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.StorageNode
import com.superandroid.core.domain.model.SuperMode
import com.superandroid.feature.storage.ui.StorageExplorerSection
import com.superandroid.feature.storage.ui.StorageHeroSection

@Composable
fun StorageLensScreen(
    contentPadding: PaddingValues,
    viewModel: StorageLensViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = LocalSuperColors.current
    val context = LocalContext.current
    val (accentA, accentB) = colors.accentPair(SuperMode.STORAGE_LENS)
    var previewNode by remember { mutableStateOf<StorageNode?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        when (state.phase) {
            StorageLensPhase.HERO -> {
                StorageHeroSection(
                    state = state,
                    accentA = accentA,
                    accentB = accentB,
                    contentPadding = contentPadding,
                    onSelectVolume = viewModel::selectVolume,
                    onStartMap = viewModel::startMap,
                )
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
                StorageExplorerSection(
                    state = state,
                    accentA = accentA,
                    contentPadding = contentPadding,
                    onNavigateUp = viewModel::navigateUp,
                    onNavigateToBreadcrumb = viewModel::navigateToBreadcrumb,
                    onSelectTab = viewModel::selectTab,
                    onToggleVisualMapStyle = viewModel::toggleVisualMapStyle,
                    onDrillDown = viewModel::drillDown,
                    onPreviewNode = { previewNode = it },
                    onWhitelist = viewModel::addToWhitelist,
                    onTrash = viewModel::requestMoveToTrash,
                )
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
