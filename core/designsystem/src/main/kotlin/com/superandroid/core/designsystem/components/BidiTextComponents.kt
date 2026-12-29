package com.superandroid.core.designsystem.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.text.BidiFormatter
import com.superandroid.core.designsystem.theme.LocalSuperColors
import com.superandroid.core.designsystem.theme.SuperTextStyles

/**
 * Renders paths, package IDs, version strings, and byte values in strict LTR isolation
 * so punctuation never scrambles inside Arabic RTL text.
 */
@Composable
fun LtrIsolatedText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalSuperColors.current.inkMuted,
    style: TextStyle = SuperTextStyles.Micro,
    maxLines: Int = 1,
    overflow: TextOverflow = TextOverflow.Ellipsis,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val formatted =
        remember(text, isRtl) {
            if (isRtl) BidiFormatter.getInstance(true).unicodeWrap(text) else text
        }
    Text(
        text = formatted,
        modifier = modifier,
        color = color,
        style = style,
        maxLines = maxLines,
        overflow = overflow,
    )
}
