package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ExpenseEntity
import com.example.data.local.MoneyUtils
import com.example.ui.CategoryBreakdown
import com.example.ui.InsightsSnapshot
import com.example.ui.components.CategoryVisuals
import com.example.ui.components.PaperCard
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.TabularAmountBadgeStyle
import com.example.ui.theme.TabularAmountHeroStyle
import com.example.ui.theme.TabularAmountItemStyle

@Composable
fun InsightsScreen(
    snapshot: InsightsSnapshot,
    onExpenseClick: (ExpenseEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var trendMode by remember { mutableIntStateOf(0) } // 0 = 7 days, 1 = 6 months
    var animateChart by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { animateChart = true }

    val sweepProgress by animateFloatAsState(
        targetValue = if (animateChart) 1f else 0f,
        animationSpec = tween(durationMillis = 650),
        label = "donut_anim"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("insights_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "insights_header") {
                Column {
                    Text(
                        text = "消费统计",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "本月支出结构、趋势与商户排行",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "summary_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PaperCard(modifier = Modifier.weight(1f), contentPadding = 16.dp) {
                        Text(
                            text = "本月支出",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatCents(snapshot.monthTotalCents),
                            style = TabularAmountItemStyle,
                            color = LocalLedgerColors.current.expenseAccent
                        )
                    }
                    PaperCard(modifier = Modifier.weight(1f), contentPadding = 16.dp) {
                        Text(
                            text = "日均消费",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatCents(snapshot.dailyAverageCents),
                            style = TabularAmountItemStyle,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    PaperCard(modifier = Modifier.weight(1f), contentPadding = 16.dp) {
                        Text(
                            text = "本月退款",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = MoneyUtils.formatCents(snapshot.monthRefundCents),
                            style = TabularAmountItemStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            item(key = "trend_chart_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TrendingUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("支出趋势", style = MaterialTheme.typography.titleMedium)
                        }

                        SingleChoiceSegmentedButtonRow {
                            SegmentedButton(
                                selected = trendMode == 0,
                                onClick = { trendMode = 0 },
                                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                            ) {
                                Text("近7日", style = MaterialTheme.typography.labelSmall)
                            }
                            SegmentedButton(
                                selected = trendMode == 1,
                                onClick = { trendMode = 1 },
                                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                            ) {
                                Text("近6月", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val points = if (trendMode == 0) {
                        snapshot.last7DaysTrend.map { it.label to it.totalCents }
                    } else {
                        snapshot.monthly6Trend.map { it.label to it.totalCents }
                    }

                    TrendBarChart(points = points)
                }
            }

            item(key = "category_donut_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Text("消费分类占比", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(14.dp))

                    if (snapshot.categoryBreakdown.isEmpty()) {
                        Text(
                            text = "本月暂无已入账支出数据，导入支付截图或手动记一笔后将生成环形占比图。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            CategoryDonutChart(
                                breakdown = snapshot.categoryBreakdown,
                                monthTotalCents = snapshot.monthTotalCents,
                                sweepProgress = sweepProgress,
                                modifier = Modifier.size(144.dp)
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                snapshot.categoryBreakdown.take(5).forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(CategoryVisuals.colorFor(item.category))
                                            )
                                            Text(
                                                text = item.category,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                        Text(
                                            text = "${(item.percentage * 100).toInt()}%",
                                            style = TabularAmountBadgeStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            snapshot.categoryBreakdown.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.category} (${item.count}笔)",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = MoneyUtils.formatCents(item.totalCents),
                                        style = TabularAmountItemStyle,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (snapshot.maxSingleExpense != null) {
                item(key = "max_single_card") {
                    val maxItem = snapshot.maxSingleExpense
                    PaperCard(
                        onClick = { onExpenseClick(maxItem) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "本月最大单笔支出",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = maxItem.merchant,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${maxItem.category} · ${maxItem.paymentChannel} · 点击查看原图",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = MoneyUtils.formatCents(maxItem.amountCents),
                                style = TabularAmountHeroStyle.copy(
                                    fontSize = MaterialTheme.typography.headlineSmall.fontSize
                                ),
                                color = LocalLedgerColors.current.expenseAccent
                            )
                        }
                    }
                }
            }

            if (snapshot.topMerchants.isNotEmpty()) {
                item(key = "top_merchants_card") {
                    PaperCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Top 5 消费商户", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(12.dp))
                        val maxMerchantCents = snapshot.topMerchants.first().totalCents.coerceAtLeast(1L)
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            snapshot.topMerchants.forEachIndexed { index, rank ->
                                val ratio = rank.totalCents.toFloat() / maxMerchantCents.toFloat()
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (index == 0) {
                                                    LocalLedgerColors.current.expenseContainer
                                                } else {
                                                    LocalLedgerColors.current.subtleSurface
                                                }
                                            ) {
                                                Text(
                                                    text = "${index + 1}",
                                                    style = TabularAmountBadgeStyle,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (index == 0) {
                                                        LocalLedgerColors.current.expenseAccent
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = "${rank.merchant} (${rank.count}次)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = MoneyUtils.formatCents(rank.totalCents),
                                            style = TabularAmountItemStyle
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(LocalLedgerColors.current.subtleSurface)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(ratio.coerceIn(0.05f, 1f))
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendBarChart(points: List<Pair<String, Long>>) {
    val maxCents = (points.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(100L)
    val barColor = MaterialTheme.colorScheme.primary
    val trackColor = LocalLedgerColors.current.subtleSurface
    val baselineColor = LocalLedgerColors.current.hairlineBorder

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val count = points.size.coerceAtLeast(1)
            val slotWidth = size.width / count
            val barWidth = (slotWidth * 0.46f).coerceAtMost(28.dp.toPx())
            val chartBottom = size.height - 6.dp.toPx()

            drawLine(
                color = baselineColor,
                start = Offset(0f, chartBottom),
                end = Offset(size.width, chartBottom),
                strokeWidth = 1.dp.toPx()
            )

            points.forEachIndexed { idx, (_, value) ->
                val centerX = slotWidth * idx + slotWidth / 2f
                val left = centerX - barWidth / 2f
                val ratio = if (value > 0L) (value.toFloat() / maxCents.toFloat()).coerceIn(0.06f, 1f) else 0f

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 8.dp.toPx()),
                    size = Size(barWidth, chartBottom - 8.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )

                if (ratio > 0f) {
                    val barHeight = (chartBottom - 8.dp.toPx()) * ratio
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(left, chartBottom - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            points.forEach { (label, value) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (value > 0L) {
                        Text(
                            text = "${value / 100}",
                            style = TabularAmountBadgeStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryDonutChart(
    breakdown: List<CategoryBreakdown>,
    monthTotalCents: Long,
    sweepProgress: Float,
    modifier: Modifier = Modifier
) {
    val trackColor = LocalLedgerColors.current.subtleSurface
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 18.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx)
            )

            var startAngle = -90f
            val gapDegrees = if (breakdown.size > 1) 3f else 0f
            breakdown.forEach { item ->
                val rawSweep = item.percentage * 360f * sweepProgress
                val sweep = (rawSweep - gapDegrees).coerceAtLeast(1.5f)
                drawArc(
                    color = CategoryVisuals.colorFor(item.category),
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                )
                startAngle += rawSweep
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "共 ${breakdown.sumOf { it.count }} 笔",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = MoneyUtils.formatCents(monthTotalCents),
                style = TabularAmountBadgeStyle,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
