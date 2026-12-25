package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.MoneyUtils
import com.example.data.local.ScanLogEntity
import com.example.data.local.ScanOutcome
import com.example.ocr.ReceiptParser
import com.example.scanner.BatchScanSummary
import com.example.ui.components.PaperCard
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.TabularAmountBadgeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScannerHubScreen(
    scanLogs: List<ScanLogEntity>,
    rules: List<CategoryRuleEntity>,
    hasAuthorizedFolder: Boolean,
    isScanning: Boolean,
    lastBatchSummary: BatchScanSummary?,
    onBack: () -> Unit,
    onPickScreenshots: () -> Unit,
    onScanAuthorizedFolder: () -> Unit,
    onClearLogs: () -> Unit,
    onAddRule: (keyword: String, category: String) -> Unit,
    onDeleteRule: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var newKeyword by remember { mutableStateOf("") }
    var newCategory by remember { mutableStateOf("餐饮") }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("scanner_hub_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("scanner_hub_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                    Column {
                        Text("识别中心", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "离线批量导入 · 识别日志 · 关键词分类规则",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "batch_import_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Text("批量扫描历史支付截图", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "通过系统照片选择器多选截图（零相册存储权限），内置重复指纹与金额防重保护。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onPickScreenshots,
                            enabled = !isScanning,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("batch_pick_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("多选截图扫描")
                        }
                        if (hasAuthorizedFolder) {
                            OutlinedButton(
                                onClick = onScanAuthorizedFolder,
                                enabled = !isScanning,
                                modifier = Modifier.testTag("scan_folder_now_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("扫描目录")
                            }
                        }
                    }

                    AnimatedVisibility(visible = isScanning) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }

                    if (lastBatchSummary != null && !isScanning) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "最近扫描 ${lastBatchSummary.total} 张：入账 ${lastBatchSummary.recordedCount} · 待确认 ${lastBatchSummary.pendingCount} · 去重 ${lastBatchSummary.duplicateCount} · 跳过 ${lastBatchSummary.skippedCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }

            item(key = "segmented_tabs") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("tab_scan_logs")
                    ) {
                        Text("识别日志 (${scanLogs.size})")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("tab_category_rules")
                    ) {
                        Text("分类规则 (${rules.size})")
                    }
                }
            }

            if (selectedTab == 0) {
                item(key = "logs_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("最近处理记录", style = MaterialTheme.typography.titleMedium)
                        if (scanLogs.isNotEmpty()) {
                            TextButton(onClick = onClearLogs) {
                                Text("清空日志")
                            }
                        }
                    }
                }

                if (scanLogs.isEmpty()) {
                    item(key = "logs_empty") {
                        PaperCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "暂无扫描日志。导入支付截图或开启截图目录监听后，每次拦截与识别明细都会记录在这里。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(items = scanLogs, key = { "log_${it.id}" }) { log ->
                        ScanLogRowCard(log = log)
                    }
                }
            } else {
                item(key = "add_rule_card") {
                    PaperCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Rule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("新增商户关键词规则", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = newKeyword,
                            onValueChange = { newKeyword = it },
                            label = { Text("商户/商品关键词") },
                            placeholder = { Text("例如：Manner / 物业费") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rule_keyword_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReceiptParser.allCategories.forEach { cat ->
                                FilterChip(
                                    selected = newCategory == cat,
                                    onClick = { newCategory = cat },
                                    label = { Text(cat) },
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                if (newKeyword.isNotBlank()) {
                                    onAddRule(newKeyword, newCategory)
                                    newKeyword = ""
                                }
                            },
                            enabled = newKeyword.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("add_rule_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("保存规则")
                        }
                    }
                }

                items(items = rules, key = { "rule_${it.id}" }) { rule ->
                    PaperCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = 12.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (rule.isCustom) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        LocalLedgerColors.current.subtleSurface
                                    }
                                ) {
                                    Text(
                                        text = rule.category,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (rule.isCustom) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = rule.keyword,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (rule.isCustom) {
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除自定义规则",
                                        tint = LocalLedgerColors.current.expenseAccent
                                    )
                                }
                            } else {
                                Text(
                                    text = "内置",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanLogRowCard(log: ScanLogEntity) {
    val ledgerColors = LocalLedgerColors.current
    val (badgeText, badgeBg, badgeFg) = when (log.outcome) {
        ScanOutcome.AUTO_RECORDED -> Triple(
            "已入账",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary
        )
        ScanOutcome.PENDING_CONFIRM -> Triple(
            "待确认",
            ledgerColors.expenseContainer,
            ledgerColors.expenseAccent
        )
        ScanOutcome.DUPLICATE_BLOCKED -> Triple(
            "重复拦截",
            ledgerColors.subtleSurface,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        ScanOutcome.NON_EXPENSE_SKIPPED -> Triple(
            "已跳过",
            ledgerColors.subtleSurface,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        ScanOutcome.FAILED -> Triple(
            "失败",
            ledgerColors.expenseContainer,
            ledgerColors.expenseAccent
        )
    }

    val timeStr = remember(log.scannedAtMillis) {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(log.scannedAtMillis))
    }

    PaperCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = 14.dp
    ) {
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
                Surface(shape = RoundedCornerShape(8.dp), color = badgeBg) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = log.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = timeStr,
                style = TabularAmountBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = log.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (log.amountCents != null && !log.merchant.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${log.merchant} · ${MoneyUtils.formatCents(log.amountCents)}",
                style = TabularAmountBadgeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
