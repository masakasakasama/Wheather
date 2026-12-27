package com.example.weather.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val panelShape = RoundedCornerShape(22.dp)
private val panelTint = Brush.verticalGradient(listOf(HomeColors.PanelTop, HomeColors.PanelBottom))

internal fun Modifier.glassPanel() = clip(panelShape)
    .background(panelTint)
    .border(0.7.dp, Color.White.copy(alpha = .14f), panelShape)

@Composable
internal fun SectionCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .glassPanel()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
internal fun SectionTitle(title: String, subtitle: String? = null, trailing: String? = null, clock: Boolean = false) {
    val stackSubtitle = LocalDensity.current.fontScale > 1.2f
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (clock) {
            val iconModifier = Modifier.size(18.dp).align(Alignment.CenterVertically)
            Icon(Icons.Outlined.Schedule, null, iconModifier, tint = HomeColors.Accent)
            Spacer(Modifier.width(7.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = HomeColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            subtitle?.let { Text(it, color = HomeColors.Muted, fontSize = 11.sp) }
            if (stackSubtitle && trailing != null) Text(trailing, color = HomeColors.Muted, fontSize = 11.sp)
        }
        if (!stackSubtitle && trailing != null) Text(trailing, color = HomeColors.Muted, fontSize = 11.sp)
    }
}

/** The width that text of [sp] takes at the current font scale. */
@Composable
internal fun scaledWidth(sp: Int): Dp = with(LocalDensity.current) { sp.sp.toDp() }
