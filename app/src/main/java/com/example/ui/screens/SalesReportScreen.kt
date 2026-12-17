package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPermission
import com.example.data.local.MenuPhotoCatalog
import com.example.data.local.OrderWithDetails
import com.example.data.repository.SalesBucketPoint
import com.example.data.repository.SalesReportAggregator
import com.example.data.repository.SalesReportPeriod
import com.example.data.repository.SalesReportSummary
import com.example.data.repository.TopMenuSalesItem
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldBright
import com.example.ui.theme.MaroonBright
import com.example.ui.theme.MaroonDeep
import com.example.ui.theme.MaroonPrimary
import com.example.ui.theme.StatusAlertRed
import com.example.ui.theme.StatusApproachingContainer
import com.example.ui.theme.StatusApproachingOrange
import com.example.ui.theme.StatusPaidContainer
import com.example.ui.theme.StatusPaidGreen

@Composable
fun SalesReportTab(
    orders: List<OrderWithDetails>,
    permissions: Set<AppPermission>,
    modifier: Modifier = Modifier
) {
    val canViewReport = AppPermission.VIEW_SALES_REPORT in permissions
    if (!canViewReport) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Laporan Terbatas",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Laporan penjualan harian dan bulanan hanya tersedia untuk Owner dan Admin.",
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        return
    }

    var selectedPeriod by remember { mutableStateOf(SalesReportPeriod.DAILY) }
    val summary = remember(orders, selectedPeriod) {
        SalesReportAggregator.aggregate(orders = orders, period = selectedPeriod)
    }

    val defaultSelectedIndex = remember(summary) {
        val lastNonZero = summary.buckets.indexOfLast { it.revenueRupiah > 0L }
        if (lastNonZero >= 0) lastNonZero else (summary.buckets.lastIndex.coerceAtLeast(0))
    }
    var selectedBucketIndex by remember(summary) { mutableIntStateOf(defaultSelectedIndex) }
    LaunchedEffect(defaultSelectedIndex) {
        selectedBucketIndex = defaultSelectedIndex
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = selectedPeriod == SalesReportPeriod.DAILY,
                    onClick = { selectedPeriod = SalesReportPeriod.DAILY },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Today,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text("Laporan Harian", fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaroonPrimary,
                        selectedLabelColor = GoldBright,
                        selectedLeadingIconColor = GoldBright
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("period_daily_chip")
                )
                FilterChip(
                    selected = selectedPeriod == SalesReportPeriod.MONTHLY,
                    onClick = { selectedPeriod = SalesReportPeriod.MONTHLY },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    label = { Text("Laporan Bulanan", fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaroonPrimary,
                        selectedLabelColor = GoldBright,
                        selectedLeadingIconColor = GoldBright
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("period_monthly_chip")
                )
            }
        }

        item {
            SalesHeroSummaryCard(summary = summary)
        }

        item {
            SalesNativeChartCard(
                summary = summary,
                selectedIndex = selectedBucketIndex,
                onSelectIndex = { selectedBucketIndex = it }
            )
        }

        item {
            PaymentMixBreakdownCard(summary = summary)
        }

        item {
            Text(
                text = "Menu Terlaris (${summary.period.label})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (summary.topMenus.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Belum ada penjualan tercatat pada periode ini. Buat pesanan baru untuk melihat grafik performa menu.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        } else {
            val peakMenuRevenue = summary.topMenus.maxOf { it.revenueRupiah }.coerceAtLeast(1L)
            itemsIndexed(summary.topMenus, key = { _, item -> item.menuName }) { index, item ->
                TopMenuRankingRow(
                    rank = index + 1,
                    item = item,
                    peakRevenue = peakMenuRevenue
                )
            }
        }
    }
}

@Composable
private fun SalesHeroSummaryCard(summary: SalesReportSummary) {
    Card(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(colors = listOf(MaroonDeep, MaroonPrimary)))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Total Omzet • ${summary.period.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = formatRupiah(summary.totalRevenueRupiah),
                            style = MaterialTheme.typography.headlineMedium,
                            color = GoldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        color = GoldBright.copy(alpha = 0.16f),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TrendingUp,
                                contentDescription = null,
                                tint = GoldBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${summary.totalOrders} Pesanan",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryMiniPill(
                        label = "Terbayar Masuk",
                        value = formatRupiah(summary.totalPaidRupiah),
                        color = StatusPaidGreen,
                        container = StatusPaidContainer,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMiniPill(
                        label = "Piutang / Sisa",
                        value = formatRupiah(summary.totalOutstandingRupiah),
                        color = StatusApproachingOrange,
                        container = StatusApproachingContainer,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Rata-rata nilai transaksi: ${formatRupiah(summary.averageOrderRupiah)} (WIB)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun SummaryMiniPill(
    label: String,
    value: String,
    color: Color,
    container: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = container.copy(alpha = 0.94f),
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SalesNativeChartCard(
    summary: SalesReportSummary,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit
) {
    val buckets = summary.buckets
    val maxRevenue = (buckets.maxOfOrNull { it.revenueRupiah } ?: 0L).coerceAtLeast(1L)
    val selectedPoint = buckets.getOrNull(selectedIndex)

    var animateTrigger by remember(summary.period, buckets.size) { mutableStateOf(false) }
    LaunchedEffect(summary.period, buckets) {
        animateTrigger = true
    }
    val progress by animateFloatAsState(
        targetValue = if (animateTrigger) 1f else 0f,
        animationSpec = tween(durationMillis = 480),
        label = "chart_bar_progress"
    )

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val unselectedBarBrush = Brush.verticalGradient(listOf(MaroonBright, MaroonPrimary))
    val selectedBarBrush = Brush.verticalGradient(listOf(GoldBright, GoldAccent))

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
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
                Column {
                    Text(
                        text = if (summary.period == SalesReportPeriod.DAILY) {
                            "Grafik Omzet Harian"
                        } else {
                            "Grafik Omzet Bulanan"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ketuk batang grafik untuk rincian tanggal",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Maks ${formatCompactRupiah(maxRevenue)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            selectedPoint?.let { point ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = point.fullLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${point.orderCount} pesanan • Terbayar ${formatRupiah(point.paidRupiah)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatRupiah(point.revenueRupiah),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaroonPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (buckets.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("sales_chart_canvas")
                            .pointerInput(buckets) {
                                detectTapGestures { offset ->
                                    val count = buckets.size
                                    if (count > 0 && size.width > 0) {
                                        val tapped = ((offset.x / size.width.toFloat()) * count)
                                            .toInt()
                                            .coerceIn(0, count - 1)
                                        onSelectIndex(tapped)
                                    }
                                }
                            }
                    ) {
                        val topPad = 14.dp.toPx()
                        val bottomPad = 10.dp.toPx()
                        val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                        val stepCount = 3
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)

                        for (i in 0..stepCount) {
                            val y = topPad + (chartHeight / stepCount) * i
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = if (i == stepCount) null else dashEffect
                            )
                        }

                        val slotWidth = size.width / buckets.size.toFloat()
                        val barWidth = (slotWidth * 0.48f).coerceIn(14.dp.toPx(), 40.dp.toPx())
                        val linePath = Path()
                        val nodeCenters = mutableListOf<Offset>()

                        buckets.forEachIndexed { idx, bucket ->
                            val ratio = if (summary.totalRevenueRupiah == 0L) {
                                0f
                            } else {
                                (bucket.revenueRupiah.toFloat() / maxRevenue.toFloat()).coerceIn(0f, 1f)
                            }
                            val animatedHeight = (chartHeight * ratio * progress)
                            val barHeight = if (bucket.revenueRupiah > 0L) {
                                animatedHeight.coerceAtLeast(6.dp.toPx())
                            } else {
                                3.dp.toPx()
                            }
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            val top = topPad + chartHeight - barHeight
                            val isSelected = idx == selectedIndex

                            drawRoundRect(
                                brush = if (isSelected) selectedBarBrush else unselectedBarBrush,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )

                            val center = Offset(left + barWidth / 2f, top)
                            nodeCenters.add(center)
                            if (idx == 0) {
                                linePath.moveTo(center.x, center.y)
                            } else {
                                linePath.lineTo(center.x, center.y)
                            }
                        }

                        if (nodeCenters.size > 1 && summary.totalRevenueRupiah > 0L) {
                            drawPath(
                                path = linePath,
                                color = GoldAccent,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                            nodeCenters.forEachIndexed { idx, center ->
                                drawCircle(
                                    color = if (idx == selectedIndex) MaroonDeep else GoldBright,
                                    radius = if (idx == selectedIndex) 4.5.dp.toPx() else 3.dp.toPx(),
                                    center = center
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    buckets.forEachIndexed { idx, bucket ->
                        val isSelected = idx == selectedIndex
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (bucket.revenueRupiah > 0L) formatCompactRupiah(bucket.revenueRupiah) else "-",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaroonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bucket.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaroonPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentMixBreakdownCard(summary: SalesReportSummary) {
    val total = summary.totalOrders.coerceAtLeast(1)
    val paidRatio = summary.paidOrdersCount.toFloat() / total.toFloat()
    val dpRatio = summary.dpOrdersCount.toFloat() / total.toFloat()
    val unpaidRatio = summary.unpaidOrdersCount.toFloat() / total.toFloat()

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Status Pembayaran Pesanan",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (summary.totalOrders > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    if (paidRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(paidRatio)
                                .height(10.dp)
                                .background(StatusPaidGreen)
                        )
                    }
                    if (dpRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(dpRatio)
                                .height(10.dp)
                                .background(StatusApproachingOrange)
                        )
                    }
                    if (unpaidRatio > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(unpaidRatio)
                                .height(10.dp)
                                .background(StatusAlertRed)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Lunas: ${summary.paidOrdersCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusPaidGreen,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "DP: ${summary.dpOrdersCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusApproachingOrange,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Belum Bayar: ${summary.unpaidOrdersCount}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusAlertRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TopMenuRankingRow(
    rank: Int,
    item: TopMenuSalesItem,
    peakRevenue: Long
) {
    val drawableId = MenuPhotoCatalog.drawableFor("", item.menuName)
    val share = (item.revenueRupiah.toFloat() / peakRevenue.toFloat()).coerceIn(0f, 1f)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (rank == 1) GoldAccent else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (rank == 1) MaroonDeep else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Image(
                painter = painterResource(id = drawableId),
                contentDescription = item.menuName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(MaterialTheme.shapes.small)
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.menuName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatRupiah(item.revenueRupiah),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusPaidGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { share },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MaroonPrimary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    text = "${item.totalQty} porsi terjual",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatCompactRupiah(amount: Long): String = when {
    amount >= 1_000_000L -> {
        val jt = amount / 1_000_000.0
        String.format("Rp%.1fjt", jt).replace(".0jt", "jt")
    }
    amount >= 1_000L -> "Rp${amount / 1_000L}rb"
    else -> "Rp$amount"
}
