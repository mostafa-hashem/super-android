package com.superandroid.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.superandroid.core.designsystem.R
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles
import com.superandroid.core.domain.model.SafetyTag

/**
 * Semantic safety badge pairing color, icon, and localized text for accessibility.
 */
@Composable
fun SafetyBadge(
    tag: SafetyTag,
    modifier: Modifier = Modifier,
) {
    val colors = LocalSuperColors.current
    val (labelRes, tint, icon) =
        when (tag) {
            SafetyTag.SAFE -> Triple(R.string.badge_safe, colors.successEmerald, Icons.Rounded.Shield)
            SafetyTag.REVIEW -> Triple(R.string.badge_review, colors.warningAmber, Icons.Rounded.WarningAmber)
            SafetyTag.PROTECTED -> Triple(R.string.badge_protected, colors.infoSky, Icons.Rounded.Lock)
            SafetyTag.CRITICAL_LOCKED -> Triple(R.string.badge_critical_locked, colors.dangerCoral, Icons.Rounded.Lock)
        }
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(999.dp))
                .background(tint.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = stringResource(labelRes),
            style = SuperTextStyles.Micro.copy(fontWeight = FontWeight.SemiBold),
            color = tint,
            maxLines = 1,
        )
    }
}
