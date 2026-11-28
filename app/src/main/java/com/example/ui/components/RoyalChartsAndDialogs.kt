package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.Formatters
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBlueDeepAccent
import com.example.ui.theme.RoyalBluePrimary
import com.example.ui.theme.WarningAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

data class DailyInflowBar(
    val isoDate: String,
    val shortLabel: String,
    val approvedKobo: Long,
    val pendingKobo: Long
)

@Composable
fun SavingsInflowChartCard(
    title: String,
    subtitle: String,
    bars: List<DailyInflowBar>,
    hideAmounts: Boolean = false,
    modifier: Modifier = Modifier
) {
    val totalApproved = remember(bars) { bars.sumOf { it.approvedKobo } }
    val maxBarKobo = remember(bars) {
        max(1L, bars.maxOfOrNull { it.approvedKobo + it.pendingKobo } ?: 1L)
    }
    val growthFraction = remember { Animatable(0f) }
    LaunchedEffect(bars) {
        growthFraction.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, RoyalBlueAccent.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = Formatters.formatKobo(totalApproved, hidden = hideAmounts),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                        color = RoyalBlueDeepAccent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
            ) {
                val barCount = bars.size.coerceAtLeast(1)
                val chartHeight = size.height - 10.dp.toPx()
                val slotWidth = size.width / barCount
                val barWidth = (slotWidth * 0.44f).coerceAtMost(26.dp.toPx())
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // Horizontal reference grid lines
                listOf(0.25f, 0.6f, 0.95f).forEach { frac ->
                    val y = chartHeight * frac
                    drawLine(
                        color = HairlineBorder.copy(alpha = 0.65f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                bars.forEachIndexed { idx, bar ->
                    val centerX = slotWidth * idx + slotWidth / 2f
                    val leftX = centerX - barWidth / 2f
                    val total = bar.approvedKobo + bar.pendingKobo

                    if (total == 0L) {
                        val stubH = 5.dp.toPx()
                        drawRoundRect(
                            color = HairlineBorder.copy(alpha = 0.7f),
                            topLeft = Offset(leftX, chartHeight - stubH),
                            size = Size(barWidth, stubH),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                    } else {
                        val approvedRatio = (bar.approvedKobo.toFloat() / maxBarKobo.toFloat()) * growthFraction.value
                        val pendingRatio = (bar.pendingKobo.toFloat() / maxBarKobo.toFloat()) * growthFraction.value
                        val approvedH = (chartHeight * 0.88f * approvedRatio).coerceAtLeast(if (bar.approvedKobo > 0) 8.dp.toPx() * growthFraction.value else 0f)
                        val pendingH = (chartHeight * 0.88f * pendingRatio).coerceAtLeast(if (bar.pendingKobo > 0) 8.dp.toPx() * growthFraction.value else 0f)

                        if (pendingH > 0f) {
                            val pendingTop = (chartHeight - approvedH - pendingH).coerceAtLeast(2.dp.toPx())
                            drawRoundRect(
                                color = WarningAmber,
                                topLeft = Offset(leftX, pendingTop),
                                size = Size(barWidth, pendingH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                        if (approvedH > 0f) {
                            drawRoundRect(
                                color = RoyalBluePrimary,
                                topLeft = Offset(leftX, chartHeight - approvedH),
                                size = Size(barWidth, approvedH),
                                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                bars.forEach { bar ->
                    Text(
                        text = bar.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChartLegendItem(color = RoyalBluePrimary, label = "Verified Inflow")
                ChartLegendItem(color = WarningAmber, label = "Pending Clearance")
            }
        }
    }
}

@Composable
private fun ChartLegendItem(color: androidx.compose.ui.graphics.Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoyalIsoDatePickerDialog(
    initialIsoDate: String,
    onDismiss: () -> Unit,
    onDateSelected: (String) -> Unit
) {
    val initialMillis = remember(initialIsoDate) {
        Formatters.parseIsoToEpochDay(initialIsoDate)?.let { it * 86_400_000L }
            ?: System.currentTimeMillis()
    }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = datePickerState.selectedDateMillis
                    if (millis != null) {
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        onDateSelected(sdf.format(Date(millis)))
                    }
                    onDismiss()
                }
            ) {
                Text("Select", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}
