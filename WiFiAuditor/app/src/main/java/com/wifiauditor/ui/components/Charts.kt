package com.wifiauditor.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wifiauditor.ui.theme.Navy600
import com.wifiauditor.ui.theme.scoreColor

/** Medidor semicircular da pontuação de segurança (0-100). */
@Composable
fun ScoreGauge(score: Int, grade: String, label: String, modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(score) { anim.animateTo(score.toFloat(), tween(900, easing = FastOutSlowInEasing)) }
    val color = scoreColor(score)
    Box(
        modifier = modifier.size(size, size * 0.72f).semantics { contentDescription = "Pontuação $score de 100, nota $grade" },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = this.size.width * 0.085f
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(Navy600, 160f, 220f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                brush = Brush.sweepGradient(listOf(color.copy(alpha = 0.55f), color, color.copy(alpha = 0.55f))),
                startAngle = 160f, sweepAngle = 220f * anim.value / 100f, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 6.dp)) {
            Text(anim.value.toInt().toString(), fontSize = (size.value * 0.26f).sp, fontWeight = FontWeight.Bold, color = color)
            Text("Nota $grade · $label", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

data class ChartSlice(val label: String, val value: Float, val color: Color)

@Composable
fun DonutChart(slices: List<ChartSlice>, modifier: Modifier = Modifier, size: Dp = 128.dp, centerText: String? = null) {
    val total = slices.sumOf { it.value.toDouble() }.toFloat()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size)) {
                val stroke = this.size.width * 0.16f
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                val tl = Offset(stroke / 2, stroke / 2)
                if (total <= 0f) {
                    drawArc(Navy600, 0f, 360f, false, tl, arcSize, style = Stroke(stroke))
                } else {
                    var start = -90f
                    for (s in slices.filter { it.value > 0 }) {
                        val sweep = 360f * s.value / total
                        drawArc(s.color, start, (sweep - 2f).coerceAtLeast(0.5f), false, tl, arcSize, style = Stroke(stroke))
                        start += sweep
                    }
                }
            }
            centerText?.let { Text(it, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (s in slices) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(s.color))
                    Spacer(Modifier.width(8.dp))
                    Text("${s.label}: ${s.value.toInt()}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

data class BarEntry(val label: String, val value: Float, val color: Color, val highlight: Boolean = false)

/** Gráfico de barras verticais simples, com rótulos no eixo X. */
@Composable
fun BarChart(entries: List<BarEntry>, modifier: Modifier = Modifier, height: Dp = 140.dp, valueFormatter: (Float) -> String = { it.toInt().toString() }) {
    val max = (entries.maxOfOrNull { it.value } ?: 0f).coerceAtLeast(1f)
    Row(
        modifier = modifier.fillMaxWidth().height(height),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (e in entries) {
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                // Área das barras ocupa o espaço restante; a barra mais alta usa 80% dela, deixando lugar para o valor.
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val frac = (e.value / max).coerceIn(0f, 1f)
                    val barHeight = (maxHeight * 0.8f * frac).coerceAtLeast(2.dp)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (e.value > 0) Text(valueFormatter(e.value), fontSize = 10.sp, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(barHeight)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(if (e.highlight) e.color else e.color.copy(alpha = 0.6f)),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(e.label, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Barra horizontal segmentada (ex.: distribuição de severidades). */
@Composable
fun StackedBar(parts: List<ChartSlice>, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val total = parts.sumOf { it.value.toDouble() }.toFloat()
    Row(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(Navy600)) {
        if (total > 0) for (p in parts.filter { it.value > 0 }) {
            Box(Modifier.weight(p.value / total).fillMaxHeight().background(p.color))
        }
    }
}

/** Indicador de intensidade de sinal em 4 barras. */
@Composable
fun SignalBars(quality: Int, color: Color, modifier: Modifier = Modifier) {
    val bars = when {
        quality >= 75 -> 4
        quality >= 50 -> 3
        quality >= 25 -> 2
        quality > 0 -> 1
        else -> 0
    }
    Row(modifier.height(18.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..4) {
            Box(
                Modifier.width(4.dp).fillMaxHeight(i / 4f).clip(RoundedCornerShape(1.dp))
                    .background(if (i <= bars) color else Navy600),
            )
        }
    }
}

/** Barra de progresso de força (senha, resiliência). */
@Composable
fun MeterBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(500)) }
    Box(modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Navy600)) {
        Box(Modifier.fillMaxWidth(anim.value).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
    }
}
