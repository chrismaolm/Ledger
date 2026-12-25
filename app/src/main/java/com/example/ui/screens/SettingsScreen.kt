package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.MoneyUtils
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.ui.components.PaperCard
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.TabularAmountItemStyle

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    onToggleAutoListen: (Boolean) -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onSelectScreenshotFolder: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenScannerHub: () -> Unit,
    onBudgetChanged: (Long) -> Unit,
    onDedupWindowChanged: (Int) -> Unit,
    onThemeModeChanged: (ThemeMode) -> Unit,
    onExportCsv: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val notifGranted = remember(refreshTick) { isNotificationPermissionGranted(context) }
    val batteryUnrestricted = remember(refreshTick) { isBatteryOptimizationIgnored(context) }
    val folderBound = !preferences.screenshotTreeUri.isNullOrBlank()

    var showBudgetDialog by remember { mutableStateOf(false) }
    var showKeepAliveGuide by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("settings_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "settings_header") {
                Column {
                    Text(
                        text = "设置与隐私中心",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "纯端侧离线 OCR · 零云端上传 · 自由导出账单",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "auto_listen_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Text("智能截图识别", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(12.dp))

                    SettingSwitchRow(
                        title = "后台截图自动监听",
                        subtitle = if (folderBound) {
                            "已绑定截图目录，新支付截图自动入队解析"
                        } else {
                            "开启前请先授权 Screenshots 文件夹访问"
                        },
                        checked = preferences.autoListenEnabled,
                        onCheckedChange = onToggleAutoListen,
                        testTag = "switch_auto_listen"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    SettingSwitchRow(
                        title = "高置信度直接入账",
                        subtitle = "关闭后所有截图识别结果均进入首页「待确认」队列",
                        checked = preferences.autoRecordHighConfidence,
                        onCheckedChange = onToggleAutoRecord,
                        testTag = "switch_auto_record"
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "重复账单防重窗口 (${preferences.dedupWindowMinutes} 分钟内同金额同商户拦截)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(3, 5, 10, 30).forEach { min ->
                            FilterChip(
                                selected = preferences.dedupWindowMinutes == min,
                                onClick = { onDedupWindowChanged(min) },
                                label = { Text("${min}分钟") },
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onOpenScannerHub,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("管理识别日志与自动分类规则")
                    }
                }
            }

            item(key = "permission_health_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Text("权限健康度与后台守护", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(12.dp))

                    PermissionHealthItem(
                        icon = Icons.Rounded.FolderOpen,
                        title = "截图目录授权 (SAF 零相册权限)",
                        description = if (folderBound) {
                            "已授权访问指定的 Screenshots 文件夹"
                        } else {
                            "建议选择 DCIM/Screenshots 或 Pictures/Screenshots"
                        },
                        isHealthy = folderBound,
                        actionLabel = if (folderBound) "更换目录" else "立即授权",
                        onAction = onSelectScreenshotFolder,
                        testTag = "btn_authorize_folder"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    PermissionHealthItem(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "通知提醒权限 (Android 13+)",
                        description = if (notifGranted) {
                            "已允许推送记账确认与后台监听通知"
                        } else {
                            "未开启通知，后台识别成功将无法弹窗提醒"
                        },
                        isHealthy = notifGranted,
                        actionLabel = if (notifGranted) "已开启" else "去开启",
                        onAction = {
                            if (!notifGranted) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    onRequestNotificationPermission()
                                } else {
                                    openAppSettings(context)
                                }
                            }
                        },
                        testTag = "btn_request_notif"
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    PermissionHealthItem(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "电池优化白名单",
                        description = if (batteryUnrestricted) {
                            "已设为不受限制，后台监听更稳定"
                        } else {
                            "建议在系统电池设置中设为「无限制」"
                        },
                        isHealthy = batteryUnrestricted,
                        actionLabel = if (batteryUnrestricted) "已优化" else "去设置",
                        onAction = { openBatterySettings(context) },
                        testTag = "btn_battery_settings"
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        onClick = { showKeepAliveGuide = !showKeepAliveGuide },
                        shape = RoundedCornerShape(12.dp),
                        color = LocalLedgerColors.current.subtleSurface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "小米 / 华为 / OPPO / vivo 后台保活指南",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = if (showKeepAliveGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "展开或收起保活指南"
                                )
                            }
                            AnimatedVisibility(visible = showKeepAliveGuide) {
                                Column(
                                    modifier = Modifier.padding(top = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "• 小米 MIUI/HyperOS：长按应用图标 → 应用信息 → 省电策略选「无限制」，并开启「自启动」。",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "• 华为 HarmonyOS：设置 → 应用和服务 → 应用启动管理 → 关闭「自动管理」，全选允许后台活动。",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "• OPPO / vivo：最近任务页下拉锁定本应用卡片，并在电池设置中允许「后台高耗电 / 后台运行」。",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "budget_theme_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Text("预算与界面外观", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("月度消费预算", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                text = MoneyUtils.formatCents(preferences.monthlyBudgetCents),
                                style = TabularAmountItemStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(
                            onClick = { showBudgetDialog = true },
                            modifier = Modifier.testTag("btn_edit_budget"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("调整预算")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("主题风格", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            val label = when (mode) {
                                ThemeMode.SYSTEM -> "跟随系统"
                                ThemeMode.LIGHT -> "暖纸浅色"
                                ThemeMode.DARK -> "炭黑深色"
                            }
                            SegmentedButton(
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeModeChanged(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThemeMode.entries.size
                                )
                            ) {
                                Text(label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            item(key = "export_backup_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Text("数据导出与本地备份", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "导出带 UTF-8 BOM 的 CSV 表格（Excel 直接打开无乱码），或保存 JSON 全量备份。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onExportCsv,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_export_csv"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("导出 CSV / Excel 账单")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_export_backup"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("导出备份")
                        }
                        OutlinedButton(
                            onClick = onRestoreBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_restore_backup"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("本地恢复")
                        }
                    }
                }
            }

            item(key = "privacy_card") {
                PaperCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("端侧隐私承诺", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "本应用集成 Google ML Kit 中文离线 OCR 引擎并移除了网络权限，所有账单数据与支付截图均仅保存在本机 Room 数据库中，绝不上传至任何服务器。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showBudgetDialog) {
        BudgetEditDialog(
            currentBudgetCents = preferences.monthlyBudgetCents,
            onDismiss = { showBudgetDialog = false },
            onConfirm = { newCents ->
                onBudgetChanged(newCents)
                showBudgetDialog = false
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PermissionHealthItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    isHealthy: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    val ledgerColors = LocalLedgerColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (isHealthy) MaterialTheme.colorScheme.primary else ledgerColors.expenseAccent,
                modifier = Modifier.padding(top = 2.dp).size(20.dp)
            )
            Column {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        OutlinedButton(
            onClick = onAction,
            modifier = Modifier.testTag(testTag),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(actionLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun BudgetEditDialog(
    currentBudgetCents: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var input by remember {
        mutableStateOf(MoneyUtils.formatCents(currentBudgetCents, withSymbol = false))
    }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置月度预算") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    error = false
                },
                label = { Text("预算金额 (元)") },
                prefix = { Text("¥ ") },
                isError = error,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = MoneyUtils.parseYuanToCents(input)
                    if (cents == null || cents <= 0L) {
                        error = true
                    } else {
                        onConfirm(cents)
                    }
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun isNotificationPermissionGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun isBatteryOptimizationIgnored(context: Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

private fun openAppSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { openAppSettings(context) }
}
