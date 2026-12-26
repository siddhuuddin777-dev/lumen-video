package com.lumen.video.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.lumen.video.theme.LumenColors

@Composable
fun SpecBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(0xCC000000),
    contentColor: Color = LumenColors.TextPrimary,
    borderColor: Color = LumenColors.BorderSubtle
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1,
        modifier = modifier
            .background(containerColor, RoundedCornerShape(6.dp))
            .border(0.5.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.5.dp)
    )
}

@Composable
fun HdrBadge(text: String = "HDR", modifier: Modifier = Modifier) {
    SpecBadge(
        text = text,
        containerColor = Color(0xCC1E1608),
        contentColor = LumenColors.AccentHdr,
        borderColor = LumenColors.AccentHdr.copy(alpha = 0.4f),
        modifier = modifier
    )
}

@Composable
fun HindiBadge(text: String = "HINDI", modifier: Modifier = Modifier) {
    SpecBadge(
        text = text,
        containerColor = Color(0x33D71921),
        contentColor = Color(0xFFFF7A80),
        borderColor = LumenColors.AccentRed.copy(alpha = 0.5f),
        modifier = modifier
    )
}
