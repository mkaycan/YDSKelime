package com.ydskelime.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ydskelime.app.domain.StatsBucket
import com.ydskelime.app.domain.StatsPeriod
import com.ydskelime.app.domain.StatsTimeline
import com.ydskelime.app.ui.theme.correctGreen

/**
 * İstatistik ekranı için hafif, dokunmatik dostu Jetpack Compose Canvas ilerleme grafiği.
 * Harici kütüphane kullanmaz; günlük (7 gün) ve haftalık (6 hafta) kelime/gramer hacmi ile
 * quiz/deneme başarı yüzdesi eğilimini gösterir.
 */
@Composable
fun ProgressChartSection(timeline: StatsTimeline) {
    var period by rememberSaveable { mutableStateOf(StatsPeriod.DAILY) }
    val buckets = remember(timeline, period) {
        if (period == StatsPeriod.DAILY) timeline.daily else timeline.weekly
    }
    var selectedIdx by remember(period, buckets.size) {
        val lastActive = buckets.indexOfLast { it.totalStudied > 0 || it.totalAnswered > 0 }
        mutableIntStateOf(if (lastActive >= 0) lastActive else (buckets.lastIndex).coerceAtLeast(0))
    }

    AppCard {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "İlerleme Grafiği",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            if (!timeline.hasEnoughData) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Grafik için henüz yeterli çalışma verisi yok",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "Kelime çalışması, gramer konusu veya sınav tamamladıkça günlük ve haftalık gelişimin burada görünecek.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                return@Column
            }

            // Günlük / Haftalık dönem seçimi
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatsPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.label) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Seçili gün/hafta özet balonu (dokunmayla güncellenir)
            val chosen = buckets.getOrNull(selectedIdx)
            if (chosen != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            chosen.fullLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        val accText = chosen.accuracyPercent?.let { "%$it (${chosen.totalCorrect}/${chosen.totalAnswered})" }
                            ?: "Sınav yok"
                        Text(
                            "Kelime: ${chosen.studiedWords}  •  Gramer: ${chosen.completedGrammar}  •  Başarı: $accText",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            // 1. Grafik: Çalışılan Kelime ve Gramer Sayısı (Çift Sütunlu Bar Grafik)
            Text(
                "Çalışılan Kelime & Gramer",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                ChartLegendItem(MaterialTheme.colorScheme.primary, "Kelime")
                ChartLegendItem(MaterialTheme.colorScheme.secondary, "Gramer")
            }
            VolumeBarChart(
                buckets = buckets,
                selectedIndex = selectedIdx,
                onSelect = { selectedIdx = it },
            )

            Spacer(Modifier.height(4.dp))

            // 2. Grafik: Quiz & Deneme Başarı Yüzdesi Eğilimi (Çizgi Grafik)
            Text(
                "Quiz & Deneme Başarı Eğilimi (%)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            AccuracyLineChart(
                buckets = buckets,
                selectedIndex = selectedIdx,
                onSelect = { selectedIdx = it },
            )
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun VolumeBarChart(
    buckets: List<StatsBucket>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val maxVal = remember(buckets) {
        buckets.maxOfOrNull { maxOf(it.studiedWords, it.completedGrammar) }?.coerceAtLeast(4) ?: 4
    }
    val wordColor = MaterialTheme.colorScheme.primary
    val grammarColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val highlightBg = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    val midVal = (maxVal / 2).coerceAtLeast(1)

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // Y Ekseni değerleri
            Column(
                Modifier.height(148.dp).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text("$maxVal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$midVal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp)
                    .pointerInput(buckets.size) {
                        detectTapGestures { offset ->
                            if (buckets.isNotEmpty() && size.width > 0) {
                                val idx = ((offset.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                                onSelect(idx)
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val topPad = 8.dp.toPx()
                val bottomPad = 6.dp.toPx()
                val chartH = (h - topPad - bottomPad).coerceAtLeast(1f)

                // Yatay kılavuz çizgileri (0, orta, üst)
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = topPad + chartH * frac
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                }

                if (buckets.isEmpty()) return@Canvas
                val slotW = w / buckets.size
                val barW = (slotW * 0.28f).coerceIn(6.dp.toPx(), 18.dp.toPx())
                val gap = 3.dp.toPx()
                val corner = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                buckets.forEachIndexed { idx, b ->
                    val centerX = slotW * idx + slotW / 2f
                    if (idx == selectedIndex) {
                        drawRoundRect(
                            color = highlightBg,
                            topLeft = Offset(slotW * idx + 2.dp.toPx(), topPad),
                            size = Size(slotW - 4.dp.toPx(), chartH),
                            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                        )
                    }
                    val wordH = if (b.studiedWords > 0) {
                        ((b.studiedWords.toFloat() / maxVal) * chartH).coerceAtLeast(4.dp.toPx())
                    } else {
                        0f
                    }
                    val gramH = if (b.completedGrammar > 0) {
                        ((b.completedGrammar.toFloat() / maxVal) * chartH).coerceAtLeast(4.dp.toPx())
                    } else {
                        0f
                    }
                    val baseY = topPad + chartH
                    if (wordH > 0f) {
                        drawRoundRect(
                            color = wordColor,
                            topLeft = Offset(centerX - barW - gap / 2f, baseY - wordH),
                            size = Size(barW, wordH),
                            cornerRadius = corner,
                        )
                    }
                    if (gramH > 0f) {
                        drawRoundRect(
                            color = grammarColor,
                            topLeft = Offset(centerX + gap / 2f, baseY - gramH),
                            size = Size(barW, gramH),
                            cornerRadius = corner,
                        )
                    }
                }
            }
        }
        // X Ekseni etiketleri
        Row(Modifier.fillMaxWidth().padding(start = 26.dp, top = 4.dp)) {
            buckets.forEachIndexed { idx, b ->
                Text(
                    text = b.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    color = if (idx == selectedIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AccuracyLineChart(
    buckets: List<StatsBucket>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val hasAccuracy = remember(buckets) { buckets.any { it.accuracyPercent != null } }
    if (!hasAccuracy) {
        Text(
            "Seçili dönemde tamamlanmış quiz veya deneme sınavı bulunmuyor.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    val lineColor = correctGreen
    val dotOutline = MaterialTheme.colorScheme.surfaceContainerLow
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val selectedColor = MaterialTheme.colorScheme.primary

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.height(136.dp).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text("%100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("%50", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("%0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(136.dp)
                    .pointerInput(buckets.size) {
                        detectTapGestures { offset ->
                            if (buckets.isNotEmpty() && size.width > 0) {
                                val idx = ((offset.x / size.width) * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
                                onSelect(idx)
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val topPad = 10.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val chartH = (h - topPad - bottomPad).coerceAtLeast(1f)

                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = topPad + chartH * frac
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                }

                if (buckets.isEmpty()) return@Canvas
                val slotW = w / buckets.size
                val coords = buckets.mapIndexedNotNull { idx, b ->
                    val pct = b.accuracyPercent ?: return@mapIndexedNotNull null
                    val x = slotW * idx + slotW / 2f
                    val y = topPad + chartH * (1f - (pct / 100f))
                    idx to Offset(x, y)
                }

                if (coords.size >= 2) {
                    val linePath = Path().apply {
                        moveTo(coords.first().second.x, coords.first().second.y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].second.x, coords[i].second.y)
                        }
                    }
                    val fillPath = Path().apply {
                        addPath(linePath)
                        lineTo(coords.last().second.x, topPad + chartH)
                        lineTo(coords.first().second.x, topPad + chartH)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f)),
                            startY = topPad,
                            endY = topPad + chartH,
                        ),
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }

                coords.forEach { (idx, pt) ->
                    val isSel = idx == selectedIndex
                    val r = if (isSel) 6.5.dp.toPx() else 4.5.dp.toPx()
                    drawCircle(color = dotOutline, radius = r + 2.dp.toPx(), center = pt)
                    drawCircle(color = if (isSel) selectedColor else lineColor, radius = r, center = pt)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 34.dp, top = 4.dp)) {
            buckets.forEachIndexed { idx, b ->
                val pctLabel = b.accuracyPercent?.let { "%$it" } ?: "—"
                Text(
                    text = pctLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    color = if (idx == selectedIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
