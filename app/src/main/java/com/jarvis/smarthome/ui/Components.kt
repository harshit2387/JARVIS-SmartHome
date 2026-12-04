package com.jarvis.smarthome.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.smarthome.model.LinkStatus

@Composable
fun JarvisMark() {
    Column {
        Text(
            text = "JARVIS",
            style = androidx.compose.material3.MaterialTheme.typography.headlineMedium,
            color = GoldSoft
        )
        Text(
            text = "SMART HOME INTELLIGENCE",
            color = Gold,
            fontSize = 11.sp,
            letterSpacing = 1.4.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun LinkPill(status: LinkStatus) {
    val (label, color) = when (status) {
        LinkStatus.SIMULATION -> "SIMULATION" to Gold
        LinkStatus.CHECKING -> "CHECKING" to GoldSoft
        LinkStatus.ONLINE -> "ONLINE" to Live
        LinkStatus.OFFLINE -> "OFFLINE" to Danger
    }
    Text(
        text = label,
        color = color,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .border(1.dp, CardEdge, RoundedCornerShape(18.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = { content() }
    )
}

@Composable
fun Banner(text: String) {
    Text(
        text = text,
        color = Cream,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ColorCopy)
            .padding(12.dp)
    )
}

private val ColorCopy = androidx.compose.ui.graphics.Color(0xFF1A2438)

@Composable
fun DeviceGlyph(deviceId: String, active: Boolean, modifier: Modifier = Modifier) {
    val ink = if (active) GoldSoft else Muted
    Canvas(modifier.size(28.dp)) {
        val stroke = Stroke(width = 2.dp.toPx())
        when (deviceId) {
            "fan" -> {
                drawCircle(ink, radius = size.minDimension * 0.42f, style = stroke)
                drawLine(ink, Offset(size.width / 2f, size.height * 0.2f), Offset(size.width / 2f, size.height * 0.8f), strokeWidth = 2.dp.toPx())
                drawLine(ink, Offset(size.width * 0.22f, size.height * 0.62f), Offset(size.width * 0.78f, size.height * 0.38f), strokeWidth = 2.dp.toPx())
                drawLine(ink, Offset(size.width * 0.22f, size.height * 0.38f), Offset(size.width * 0.78f, size.height * 0.62f), strokeWidth = 2.dp.toPx())
            }
            "tv_power" -> {
                drawRoundRect(ink, topLeft = Offset(size.width * 0.12f, size.height * 0.18f), size = Size(size.width * 0.76f, size.height * 0.5f), cornerRadius = CornerRadius(4.dp.toPx()), style = stroke)
                drawLine(ink, Offset(size.width * 0.38f, size.height * 0.78f), Offset(size.width * 0.62f, size.height * 0.78f), strokeWidth = 2.dp.toPx())
            }
            "water_pump" -> {
                val path = Path().apply {
                    moveTo(size.width * 0.5f, size.height * 0.12f)
                    cubicTo(size.width * 0.9f, size.height * 0.4f, size.width * 0.82f, size.height * 0.9f, size.width * 0.5f, size.height * 0.9f)
                    cubicTo(size.width * 0.18f, size.height * 0.9f, size.width * 0.1f, size.height * 0.4f, size.width * 0.5f, size.height * 0.12f)
                }
                drawPath(path, ink, style = stroke)
            }
            else -> {
                drawCircle(ink, radius = 4.dp.toPx(), center = Offset(size.width / 2f, size.height * 0.28f))
                drawLine(ink, Offset(size.width / 2f, size.height * 0.4f), Offset(size.width / 2f, size.height * 0.72f), strokeWidth = 2.dp.toPx())
                drawLine(ink, Offset(size.width * 0.32f, size.height * 0.5f), Offset(size.width * 0.68f, size.height * 0.5f), strokeWidth = 2.dp.toPx())
            }
        }
    }
}

@Composable
fun TabBar(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf("Home", "Devices", "Scenes", "Sensors", "System")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NavyDeep)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(index) }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 18.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (active) Gold else androidx.compose.ui.graphics.Color.Transparent)
                )
                Text(
                    text = label,
                    color = if (active) GoldSoft else Muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}
