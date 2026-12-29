package com.superandroid.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.liquidglass.GlassElevation
import com.superandroid.core.liquidglass.LiquidGlassSurface

/**
 * Inline frosted coral confirmation bar for destructive workflows. Separate confirmations are
 * enforced for uninstall vs leftover cleanup and permanent delete shows an explicit warning.
 */
@Composable
fun InlineCoralConfirmationBar(
    title: String,
    subtitle: String,
    confirmLabel: String,
    isPermanentDelete: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    optionalCheckboxLabel: String? = null,
    optionalCheckboxChecked: Boolean = false,
    onOptionalCheckboxToggle: ((Boolean) -> Unit)? = null,
) {
    val colors = LocalSuperColors.current
    LiquidGlassSurface(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        elevation = GlassElevation.Bar,
        isDarkTheme = colors.isDark,
        tintColor = if (colors.isDark) Color(0xFF2B121B) else Color(0xFFFFF1F3),
        accentColor = colors.dangerCoral,
        cornerRadius = 22.dp,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = colors.dangerCoral,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = SuperTextStyles.Heading,
                        color = colors.inkPrimary,
                    )
                    Text(
                        text = subtitle,
                        style = SuperTextStyles.Micro,
                        color = colors.inkMuted,
                    )
                }
            }
            if (isPermanentDelete) {
                Text(
                    text = stringResource(R.string.warning_permanent_delete),
                    style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.dangerCoral,
                )
            }
            if (optionalCheckboxLabel != null && onOptionalCheckboxToggle != null) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOptionalCheckboxToggle(!optionalCheckboxChecked) }
                            .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = optionalCheckboxChecked,
                        onCheckedChange = onOptionalCheckboxToggle,
                    )
                    Text(
                        text = optionalCheckboxLabel,
                        style = SuperTextStyles.Body,
                        color = colors.inkPrimary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LiquidGlassSurface(
                    modifier = Modifier.weight(1f),
                    elevation = GlassElevation.Pill,
                    isDarkTheme = colors.isDark,
                    onClick = onCancel,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        style = SuperTextStyles.BodyMedium,
                        color = colors.inkPrimary,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        textAlign = TextAlign.Center,
                    )
                }
                Box(
                    modifier =
                        Modifier
                            .weight(1.3f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.dangerCoral)
                            .clickable(onClick = onConfirm)
                            .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = confirmLabel,
                        style = SuperTextStyles.BodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
