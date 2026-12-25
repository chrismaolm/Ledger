package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.SnapLedgerApp
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.MoneyUtils
import com.example.data.local.ScanLogEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.ocr.ReceiptParser
import com.example.scanner.BatchScanSummary
import com.example.scanner.ScreenshotMonitorService
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryBreakdown(
    val category: String,
    val totalCents: Long,
    val percentage: Float,
    val count: Int
)

data class MerchantRank(
    val merchant: String,
    val totalCents: Long,
    val count: Int
)

data class DailyBarPoint(
    val label: String,
    val totalCents: Long
)

data class MonthlyBarPoint(
    val label: String,
    val totalCents: Long
)

data class InsightsSnapshot(
    val monthTotalCents: Long = 0L,
    val monthRefundCents: Long = 0L,
    val dailyAverageCents: Long = 0L,
    val maxSingleExpense: ExpenseEntity? = null,
    val categoryBreakdown: List<CategoryBreakdown> = emptyList(),
    val topMerchants: List<MerchantRank> = emptyList(),
    val last7DaysTrend: List<DailyBarPoint> = emptyList(),
    val monthly6Trend: List<MonthlyBarPoint> = emptyList()
)

data class DashboardUiState(
    val expenses: List<ExpenseEntity> = emptyList(),
    val pendingExpenses: List<ExpenseEntity> = emptyList(),
    val monthSpentCents: Long = 0L,
    val todaySpentCents: Long = 0L,
    val dailyAverageCents: Long = 0L,
    val monthlyBudgetCents: Long = 300000L,
    val remainingBudgetCents: Long = 300000L,
    val budgetProgress: Float = 0f,
    val preferences: UserPreferences = UserPreferences()
)

class LedgerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SnapLedgerApp
    private val repository = app.container.repository
    private val pipeline = app.container.pipeline

    private val _selectedExpense = MutableStateFlow<ExpenseEntity?>(null)
    val selectedExpense: StateFlow<ExpenseEntity?> = _selectedExpense.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _lastBatchSummary = MutableStateFlow<BatchScanSummary?>(null)
    val lastBatchSummary: StateFlow<BatchScanSummary?> = _lastBatchSummary.asStateFlow()

    val scanLogs: StateFlow<List<ScanLogEntity>> = repository.recentScanLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categoryRules: StateFlow<List<CategoryRuleEntity>> = repository.categoryRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserPreferences> = repository.userPreferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val dashboardState: StateFlow<DashboardUiState> = combine(
        repository.activeExpenses,
        repository.pendingExpenses,
        repository.userPreferences
    ) { allActive, pending, prefs ->
        val confirmed = allActive.filter { it.status == ExpenseStatus.CONFIRMED }
        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        val currentMonth = now.get(Calendar.MONTH)
        val currentDay = now.get(Calendar.DAY_OF_MONTH)

        var monthSpent = 0L
        var todaySpent = 0L
        val cal = Calendar.getInstance()

        for (item in confirmed) {
            cal.timeInMillis = item.transactionTimeMillis
            val y = cal.get(Calendar.YEAR)
            val m = cal.get(Calendar.MONTH)
            val d = cal.get(Calendar.DAY_OF_MONTH)
            if (y == currentYear && m == currentMonth) {
                monthSpent += item.amountCents
                if (d == currentDay) {
                    todaySpent += item.amountCents
                }
            }
        }

        val elapsedDays = currentDay.coerceAtLeast(1)
        val dailyAvg = monthSpent / elapsedDays
        val budget = prefs.monthlyBudgetCents
        val remaining = budget - monthSpent
        val progress = if (budget > 0L) (monthSpent.toFloat() / budget.toFloat()).coerceAtLeast(0f) else 0f

        DashboardUiState(
            expenses = allActive.filter { it.status != ExpenseStatus.PENDING },
            pendingExpenses = pending,
            monthSpentCents = monthSpent,
            todaySpentCents = todaySpent,
            dailyAverageCents = dailyAvg,
            monthlyBudgetCents = budget,
            remainingBudgetCents = remaining,
            budgetProgress = progress,
            preferences = prefs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

    val insightsState: StateFlow<InsightsSnapshot> = repository.activeExpenses
        .combine(repository.userPreferences) { allActive, _ ->
            computeInsights(allActive)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InsightsSnapshot())

    init {
        viewModelScope.launch {
            repository.ensureDefaultRulesSeeded()
        }
    }

    fun openExpenseById(expenseId: Long) {
        viewModelScope.launch {
            val all = dashboardState.value.expenses + dashboardState.value.pendingExpenses
            _selectedExpense.value = all.firstOrNull { it.id == expenseId }
        }
    }

    fun selectExpense(expense: ExpenseEntity?) {
        _selectedExpense.value = expense
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun clearBatchSummary() {
        _lastBatchSummary.value = null
    }

    fun confirmPending(expenseId: Long) {
        viewModelScope.launch {
            repository.confirmExpense(expenseId)
            _toastMessage.value = "已确认入账"
        }
    }

    fun ignorePending(expenseId: Long) {
        viewModelScope.launch {
            repository.ignoreExpense(expenseId)
            _toastMessage.value = "已忽略该识别记录"
        }
    }

    fun updateExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.updateExpense(expense)
            _selectedExpense.value = null
            _toastMessage.value = "账单已更新"
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
            _selectedExpense.value = null
            _toastMessage.value = "已删除账单"
        }
    }

    fun addManualExpense(
        amountCents: Long,
        merchant: String,
        category: String,
        paymentChannel: String,
        note: String,
        timeMillis: Long = System.currentTimeMillis()
    ) {
        viewModelScope.launch {
            val cleanMerchant = merchant.trim().ifEmpty { "手动记账" }
            repository.insertExpense(
                ExpenseEntity(
                    amountCents = amountCents,
                    merchant = cleanMerchant,
                    category = category,
                    paymentChannel = paymentChannel,
                    transactionTimeMillis = timeMillis,
                    confidenceScore = 1.0f,
                    status = ExpenseStatus.CONFIRMED,
                    fingerprint = ReceiptParser.buildFingerprint(cleanMerchant),
                    note = note.trim()
                )
            )
            _toastMessage.value = "已记入 ${MoneyUtils.formatCents(amountCents)}"
        }
    }

    fun scanPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            val summary = pipeline.processBatch(uris, notifyEach = false)
            _lastBatchSummary.value = summary
            _isScanning.value = false
            _toastMessage.value = buildString {
                append("扫描完成：入账 ${summary.recordedCount} 笔")
                if (summary.pendingCount > 0) append("，待确认 ${summary.pendingCount} 笔")
                if (summary.duplicateCount > 0) append("，去重 ${summary.duplicateCount} 笔")
            }
        }
    }

    fun scanAuthorizedFolderNow() {
        val treeUriStr = preferences.value.screenshotTreeUri
        if (treeUriStr.isNullOrBlank()) {
            _toastMessage.value = "请先在设置中授权截图目录"
            return
        }
        viewModelScope.launch {
            _isScanning.value = true
            val summary = pipeline.scanAuthorizedFolder(Uri.parse(treeUriStr), notifyOnMatch = false)
            _lastBatchSummary.value = summary
            _isScanning.value = false
            _toastMessage.value = if (summary.total == 0) {
                "目录中暂无未处理的新截图"
            } else {
                "目录扫描完成：新增入账 ${summary.recordedCount} 笔，待确认 ${summary.pendingCount} 笔"
            }
        }
    }

    fun onScreenshotFolderSelected(treeUri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            runCatching {
                app.contentResolver.takePersistableUriPermission(treeUri, flags)
            }
            repository.setScreenshotTreeUri(treeUri.toString())
            if (preferences.value.autoListenEnabled) {
                ScreenshotMonitorService.start(app)
            }
            _toastMessage.value = "已绑定截图目录，开始监听新截图"
            scanAuthorizedFolderNow()
        }
    }

    fun setAutoListenEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoListenEnabled(enabled)
            if (enabled) {
                if (!preferences.value.screenshotTreeUri.isNullOrBlank()) {
                    ScreenshotMonitorService.start(app)
                    _toastMessage.value = "已开启后台截图监听"
                } else {
                    _toastMessage.value = "已开启开关，请绑定 Screenshots 目录以生效"
                }
            } else {
                ScreenshotMonitorService.stop(app)
                _toastMessage.value = "已暂停后台截图监听"
            }
        }
    }

    fun setAutoRecordHighConfidence(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoRecordHighConfidence(enabled)
        }
    }

    fun setMonthlyBudgetCents(cents: Long) {
        viewModelScope.launch {
            repository.setMonthlyBudgetCents(cents)
            _toastMessage.value = "月度预算已更新为 ${MoneyUtils.formatCents(cents)}"
        }
    }

    fun setDedupWindowMinutes(minutes: Int) {
        viewModelScope.launch {
            repository.setDedupWindowMinutes(minutes)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun addCustomRule(keyword: String, category: String) {
        viewModelScope.launch {
            repository.addCustomRule(keyword, category)
            _toastMessage.value = "已添加规则：$keyword → $category"
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            repository.deleteRule(id)
        }
    }

    fun clearScanLogs() {
        viewModelScope.launch {
            repository.clearScanLogs()
            _toastMessage.value = "识别日志已清空"
        }
    }

    fun exportCsv(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.exportExpensesToCsvUri() }
                .onSuccess(onReady)
                .onFailure { _toastMessage.value = "导出失败：${it.message}" }
        }
    }

    fun exportBackup(onReady: (Uri) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.exportLocalBackupUri() }
                .onSuccess(onReady)
                .onFailure { _toastMessage.value = "备份失败：${it.message}" }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.restoreFromBackupUri(uri) }
                .onSuccess { count -> _toastMessage.value = "本地恢复完成，导入 $count 条账单" }
                .onFailure { _toastMessage.value = "恢复失败：${it.message}" }
        }
    }

    private fun computeInsights(allActive: List<ExpenseEntity>): InsightsSnapshot {
        val now = Calendar.getInstance()
        val curYear = now.get(Calendar.YEAR)
        val curMonth = now.get(Calendar.MONTH)
        val curDay = now.get(Calendar.DAY_OF_MONTH).coerceAtLeast(1)

        val cal = Calendar.getInstance()
        val monthConfirmed = mutableListOf<ExpenseEntity>()
        var monthRefund = 0L

        for (item in allActive) {
            cal.timeInMillis = item.transactionTimeMillis
            if (cal.get(Calendar.YEAR) == curYear && cal.get(Calendar.MONTH) == curMonth) {
                when (item.status) {
                    ExpenseStatus.CONFIRMED -> monthConfirmed.add(item)
                    ExpenseStatus.REFUND -> monthRefund += item.amountCents
                    else -> Unit
                }
            }
        }

        val monthTotal = monthConfirmed.sumOf { it.amountCents }
        val dailyAvg = monthTotal / curDay
        val maxSingle = monthConfirmed.maxByOrNull { it.amountCents }

        val byCat = monthConfirmed.groupBy { it.category }
            .map { (cat, list) ->
                val sum = list.sumOf { it.amountCents }
                CategoryBreakdown(
                    category = cat,
                    totalCents = sum,
                    percentage = if (monthTotal > 0L) sum.toFloat() / monthTotal.toFloat() else 0f,
                    count = list.size
                )
            }
            .sortedByDescending { it.totalCents }

        val topMerchants = monthConfirmed.groupBy { it.merchant }
            .map { (merchant, list) ->
                MerchantRank(
                    merchant = merchant,
                    totalCents = list.sumOf { it.amountCents },
                    count = list.size
                )
            }
            .sortedByDescending { it.totalCents }
            .take(5)

        // Last 7 days daily bar points
        val last7 = (6 downTo 0).map { offset ->
            val targetCal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val ty = targetCal.get(Calendar.YEAR)
            val tm = targetCal.get(Calendar.MONTH)
            val td = targetCal.get(Calendar.DAY_OF_MONTH)
            val sum = allActive
                .filter { it.status == ExpenseStatus.CONFIRMED }
                .filter {
                    cal.timeInMillis = it.transactionTimeMillis
                    cal.get(Calendar.YEAR) == ty && cal.get(Calendar.MONTH) == tm && cal.get(Calendar.DAY_OF_MONTH) == td
                }
                .sumOf { it.amountCents }
            val label = if (offset == 0) "今" else "${tm + 1}/$td"
            DailyBarPoint(label = label, totalCents = sum)
        }

        // Last 6 months trend
        val last6Months = (5 downTo 0).map { offset ->
            val targetCal = Calendar.getInstance().apply {
                add(Calendar.MONTH, -offset)
            }
            val ty = targetCal.get(Calendar.YEAR)
            val tm = targetCal.get(Calendar.MONTH)
            val sum = allActive
                .filter { it.status == ExpenseStatus.CONFIRMED }
                .filter {
                    cal.timeInMillis = it.transactionTimeMillis
                    cal.get(Calendar.YEAR) == ty && cal.get(Calendar.MONTH) == tm
                }
                .sumOf { it.amountCents }
            MonthlyBarPoint(label = "${tm + 1}月", totalCents = sum)
        }

        return InsightsSnapshot(
            monthTotalCents = monthTotal,
            monthRefundCents = monthRefund,
            dailyAverageCents = dailyAvg,
            maxSingleExpense = maxSingle,
            categoryBreakdown = byCat,
            topMerchants = topMerchants,
            last7DaysTrend = last7,
            monthly6Trend = last6Months
        )
    }
}
