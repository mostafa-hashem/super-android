package com.superandroid.feature.apps.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.components.LtrIsolatedText
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.ByteFormatter
import com.superandroid.core.domain.model.DebloatRecord
import com.superandroid.core.domain.model.LeftoverCandidate
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface

@Composable
internal fun LeftoverReviewOverlay(
    appName: String,
    candidates: List<LeftoverCandidate>,
    onToggleCandidate: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalSuperColors.current
    val selected = candidates.filter { it.isSelected }
    LiquidGlassSurface(elevation = GlassElevation.Sheet, isDarkTheme = colors.isDark, accentColor = colors.dangerCoral) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.apps_confirm_leftovers_title, appName),
                style = SuperTextStyles.Heading,
                color = colors.inkPrimary,
            )
            candidates.forEach { cand ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onToggleCandidate(cand.path) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = cand.isSelected, onCheckedChange = { onToggleCandidate(cand.path) })
                    LtrIsolatedText(cand.path, modifier = Modifier.weight(1f), maxLines = 1)
                    LtrIsolatedText(ByteFormatter.format(cand.sizeBytes))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                TextButton(
                    onClick = onConfirm,
                    enabled = selected.isNotEmpty(),
                ) { Text(stringResource(R.string.action_confirm), color = colors.dangerCoral) }
            }
        }
    }
}

@Composable
internal fun DebloatRestoreCenterDialog(
    records: List<DebloatRecord>,
    onRestore: (DebloatRecord) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.apps_debloat_restore_center)) },
        text = {
            if (records.isEmpty()) {
                Text(stringResource(R.string.apps_empty))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    records.forEach { rec ->
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.appName, style = SuperTextStyles.BodyMedium)
                                LtrIsolatedText(rec.packageName)
                            }
                            TextButton(onClick = { onRestore(rec) }) {
                                Text(stringResource(R.string.action_restore))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
        },
    )
}
