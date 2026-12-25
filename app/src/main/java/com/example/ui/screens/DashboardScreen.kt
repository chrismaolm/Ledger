package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.MoneyUtils
import com.example.ui.DashboardUiState
import com.example.ui.components.CategoryBadgeIcon
import com.example.ui.components.PaperCard
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.TabularAmountBadgeStyle
import com.example.ui.theme.TabularAmountHeroStyle
import com.example.ui.theme.TabularAmountItemStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    isScanning: Boolean,
    onExpenseClick: (ExpenseEntity) -> Unit,
    onConfirmPending: (Long) -> Unit,
    onIgnorePending: (Long) -> Unit,
    onOpenScannerHub: () -> Unit,
    onPickScreenshots: () -> Unit,
    onManualAdd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val groupedExpenses = remember(uiState.expenses) {
        groupExpensesByDate(uiState.expenses)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                DashboardHeader(
                    autoListenActive = uiState.preferences.autoListenEnabled &&
                        !uiState.preferences.screenshotTreeUri.isNullOrBlank(),
                    onOpenScannerHub = onOpenScannerHub
                )
            }

            item(key = "scanning_indicator") {
                AnimatedVisibility(visible = isScanning) {
                    PaperCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "正在本地 OCR 解析支付截图…",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }

            item(key = "hero_budget") {
                MonthlyOverviewCard(uiState = uiState)
            }

            if (uiState.pendingExpenses.isNotEmpty()) {
                item(key = "pending_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "待确认识别 (${uiState.pendingExpenses.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "左滑忽略 · 右滑入账",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(
                    items = uiState.pendingExpenses,
                    key = { "pending_${it.id}" }
                ) { pending ->
                    PendingConfirmationCard(
                        expense = pending,
                        onClick = { onExpenseClick(pending) },
                        onConfirm = { onConfirmPending(pending.id) },
                        onIgnore = { onIgnorePending(pending.id) }
                    )
                }
            }

            if (groupedExpenses.isEmpty() && uiState.pendingExpenses.isEmpty()) {
                item(key = "empty_state") {
                    EmptyLedgerCard(
                        onPickScreenshots = onPickScreenshots,
                        onManualAdd = onManualAdd
                    )
                }
            } else {
                groupedExpenses.forEach { (dateLabel, itemsForDay) ->
                    val daySum = itemsForDay
                        .filter { it.status == ExpenseStatus.CONFIRMED }
                        .sumOf { it.amountCents }
                    item(key = "group_$dateLabel") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "支出 ${MoneyUtils.formatCents(daySum)}",
                                style = TabularAmountBadgeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    items(
                        items = itemsForDay,
                        key = { "expense_${it.id}" }
                    ) { expense ->
                        ExpenseRowCard(
                            expense = expense,
                            onClick = { onExpenseClick(expense) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(
    autoListenActive: Boolean,
    onOpenScannerHub: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "本月账单",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (autoListenActive) "端侧离线守护监听中" else "本地离线 OCR · 图片不上云",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            onClick = onOpenScannerHub,
            modifier = Modifier.testTag("scanner_hub_button"),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, LocalLedgerColors.current.hairlineBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = "打开识别中心",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "识别中心",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun MonthlyOverviewCard(uiState: DashboardUiState) {
    val ledgerColors = LocalLedgerColors.current
    val overBudget = uiState.remainingBudgetCents < 0L
    val progressColor = when {
        overBudget || uiState.budgetProgress >= 0.92f -> ledgerColors.expenseAccent
        else -> MaterialTheme.colorScheme.primary
    }

    PaperCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monthly_overview_card"),
        contentPadding = 20.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "本月总支出",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (overBudget) ledgerColors.expenseContainer else MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = if (overBudget) {
                        "已超预算 ${MoneyUtils.formatCents(-uiState.remainingBudgetCents)}"
                    } else {
                        "预算余 ${MoneyUtils.formatCents(uiState.remainingBudgetCents)}"
                    },
                    style = TabularAmountBadgeStyle,
                    color = if (overBudget) ledgerColors.expenseAccent else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedContent(
            targetState = MoneyUtils.formatCents(uiState.monthSpentCents),
            transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) + slideInVertically { it / 4 })
                    .togetherWith(fadeOut() + slideOutVertically { -it / 4 })
            },
            label = "month_spent_anim"
        ) { formatted ->
            Text(
                text = formatted,
                style = TabularAmountHeroStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        LinearProgressIndicator(
            progress = { uiState.budgetProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = progressColor,
            trackColor = ledgerColors.subtleSurface,
            strokeCap = StrokeCap.Round
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricMiniColumn(
                label = "今日消费",
                value = MoneyUtils.formatCents(uiState.todaySpentCents),
                valueColor = ledgerColors.expenseAccent
            )
            MetricMiniColumn(
                label = "日均消费",
                value = MoneyUtils.formatCents(uiState.dailyAverageCents),
                valueColor = MaterialTheme.colorScheme.onSurface
            )
            MetricMiniColumn(
                label = "月度预算",
                value = MoneyUtils.formatCents(uiState.monthlyBudgetCents),
                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MetricMiniColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TabularAmountItemStyle,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PendingConfirmationCard(
    expense: ExpenseEntity,
    onClick: () -> Unit,
    onConfirm: () -> Unit,
    onIgnore: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { target ->
            when (target) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onConfirm()
                    true
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onIgnore()
                    true
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val isConfirm = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(
                        if (isConfirm) MaterialTheme.colorScheme.primaryContainer
                        else ledgerColors.expenseContainer
                    )
                    .padding(horizontal = 20.dp),
                contentAlignment = if (isConfirm) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    text = if (isConfirm) "确认入账" else "忽略记录",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isConfirm) MaterialTheme.colorScheme.primary else ledgerColors.expenseAccent
                )
            }
        }
    ) {
        PaperCard(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pending_card_${expense.id}"),
            contentPadding = 14.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryBadgeIcon(category = expense.category)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = expense.merchant,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ledgerColors.expenseContainer
                        ) {
                            Text(
                                text = "${(expense.confidenceScore * 100).toInt()}%",
                                style = TabularAmountBadgeStyle,
                                color = ledgerColors.expenseAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${expense.paymentChannel} · ${expense.category} · 点击对照原图",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = MoneyUtils.formatCents(expense.amountCents),
                    style = TabularAmountItemStyle,
                    color = ledgerColors.expenseAccent
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onIgnore,
                    modifier = Modifier.testTag("ignore_pending_${expense.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "忽略此条识别",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.testTag("confirm_pending_${expense.id}"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("确认入账", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ExpenseRowCard(
    expense: ExpenseEntity,
    onClick: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val isRefund = expense.status == ExpenseStatus.REFUND
    val timeText = remember(expense.transactionTimeMillis) {
        SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(expense.transactionTimeMillis))
    }
    val hasReceipt = !expense.localThumbPath.isNullOrBlank() || !expense.screenshotUri.isNullOrBlank()

    PaperCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expense_item_${expense.id}"),
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryBadgeIcon(category = expense.category)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.merchant,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$timeText · ${expense.paymentChannel} · ${expense.category}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hasReceipt) {
                        Icon(
                            imageVector = Icons.Rounded.Receipt,
                            contentDescription = "附有原始支付截图",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (hasReceipt && !expense.localThumbPath.isNullOrBlank()) {
                val thumbFile = remember(expense.localThumbPath) { File(expense.localThumbPath) }
                if (thumbFile.exists()) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = "支付截图缩略图",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                }
            }

            Text(
                text = (if (isRefund) "+" else "-") + MoneyUtils.formatCents(expense.amountCents),
                style = TabularAmountItemStyle,
                color = if (isRefund) MaterialTheme.colorScheme.primary else ledgerColors.expenseAccent
            )
        }
    }
}

@Composable
private fun EmptyLedgerCard(
    onPickScreenshots: () -> Unit,
    onManualAdd: () -> Unit
) {
    PaperCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_ledger_card"),
        contentPadding = 20.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_ledger_empty_1797567572586),
                contentDescription = "空白账本插画",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "拍张截图，就能记下一笔",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "支持微信、支付宝、美团、淘宝与银行支付截图离线解析，所有文字识别均在本地完成。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPickScreenshots,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_import_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("导入支付截图")
                }
                OutlinedButton(
                    onClick = onManualAdd,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("empty_manual_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("手动记一笔")
                }
            }
        }
    }
}

private fun groupExpensesByDate(expenses: List<ExpenseEntity>): List<Pair<String, List<ExpenseEntity>>> {
    if (expenses.isEmpty()) return emptyList()
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val itemCal = Calendar.getInstance()
    val fmt = SimpleDateFormat("MM月dd日 EEEE", Locale.CHINA)

    val linked = LinkedHashMap<String, MutableList<ExpenseEntity>>()
    for (item in expenses) {
        itemCal.timeInMillis = item.transactionTimeMillis
        val key = when {
            isSameDay(itemCal, todayCal) -> "今天"
            isSameDay(itemCal, yesterdayCal) -> "昨天"
            else -> fmt.format(Date(item.transactionTimeMillis))
        }
        linked.getOrPut(key) { mutableListOf() }.add(item)
    }
    return linked.entries.map { it.key to it.value }
}

private fun isSameDay(a: Calendar, b: Calendar): Boolean {
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
        a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
