package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.local.CategoryRuleDao
import com.example.data.local.CategoryRuleEntity
import com.example.data.local.ExpenseDao
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.MoneyUtils
import com.example.data.local.ScanLogDao
import com.example.data.local.ScanLogEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesDataStore
import com.example.ocr.ReceiptParser
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class LedgerRepository(
    private val context: Context,
    private val expenseDao: ExpenseDao,
    private val scanLogDao: ScanLogDao,
    private val categoryRuleDao: CategoryRuleDao,
    private val prefsDataStore: UserPreferencesDataStore
) {
    val activeExpenses: Flow<List<ExpenseEntity>> = expenseDao.observeActiveExpenses()
    val pendingExpenses: Flow<List<ExpenseEntity>> = expenseDao.observePendingExpenses()
    val recentScanLogs: Flow<List<ScanLogEntity>> = scanLogDao.observeRecentLogs()
    val categoryRules: Flow<List<CategoryRuleEntity>> = categoryRuleDao.observeAllRules()
    val userPreferences: Flow<UserPreferences> = prefsDataStore.preferencesFlow

    suspend fun ensureDefaultRulesSeeded() {
        val existing = categoryRuleDao.getAllRulesSnapshot()
        if (existing.isEmpty()) {
            categoryRuleDao.insertAll(ReceiptParser.defaultCategoryRules())
            prefsDataStore.markDefaultRulesSeeded()
        }
    }

    suspend fun getRulesSnapshot(): List<CategoryRuleEntity> {
        ensureDefaultRulesSeeded()
        return categoryRuleDao.getAllRulesSnapshot()
    }

    suspend fun addCustomRule(keyword: String, category: String) {
        val cleaned = keyword.trim()
        if (cleaned.isNotEmpty()) {
            categoryRuleDao.insert(
                CategoryRuleEntity(keyword = cleaned, category = category, isCustom = true)
            )
        }
    }

    suspend fun deleteRule(id: Long) {
        categoryRuleDao.deleteById(id)
    }

    suspend fun findDuplicateExpense(
        amountCents: Long,
        fingerprint: String,
        txTimeMillis: Long,
        windowMinutes: Int,
        imageMd5: String?
    ): ExpenseEntity? {
        val windowMillis = windowMinutes.toLong() * 60_000L
        return expenseDao.findDuplicate(
            amountCents = amountCents,
            fingerprint = fingerprint,
            txTimeMillis = txTimeMillis,
            windowMillis = windowMillis,
            imageMd5 = imageMd5
        )
    }

    suspend fun insertExpense(expense: ExpenseEntity): Long = expenseDao.insert(expense)

    suspend fun updateExpense(expense: ExpenseEntity) {
        expenseDao.update(
            expense.copy(fingerprint = ReceiptParser.buildFingerprint(expense.merchant))
        )
    }

    suspend fun confirmExpense(id: Long) {
        expenseDao.updateStatus(id, ExpenseStatus.CONFIRMED)
    }

    suspend fun ignoreExpense(id: Long) {
        expenseDao.updateStatus(id, ExpenseStatus.IGNORED)
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        expenseDao.delete(expense)
    }

    suspend fun hasScannedUriOrMd5(uri: String, md5: String?): Boolean {
        if (scanLogDao.existsByUri(uri)) return true
        if (md5 != null && scanLogDao.existsByMd5(md5)) return true
        return false
    }

    suspend fun insertScanLog(log: ScanLogEntity) {
        scanLogDao.insert(log)
    }

    suspend fun clearScanLogs() {
        scanLogDao.clearAll()
    }

    suspend fun setAutoListenEnabled(enabled: Boolean) = prefsDataStore.setAutoListenEnabled(enabled)
    suspend fun setAutoRecordHighConfidence(enabled: Boolean) =
        prefsDataStore.setAutoRecordHighConfidence(enabled)

    suspend fun setMonthlyBudgetCents(cents: Long) = prefsDataStore.setMonthlyBudgetCents(cents)
    suspend fun setDedupWindowMinutes(minutes: Int) = prefsDataStore.setDedupWindowMinutes(minutes)
    suspend fun setScreenshotTreeUri(uri: String?) = prefsDataStore.setScreenshotTreeUri(uri)
    suspend fun setThemeMode(mode: ThemeMode) = prefsDataStore.setThemeMode(mode)

    suspend fun exportExpensesToCsvUri(): Uri = withContext(Dispatchers.IO) {
        val expenses = expenseDao.getAllExpensesSnapshot()
            .filter { it.status != ExpenseStatus.IGNORED }
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val csvFile = File(exportDir, "snapledger_export_$timestamp.csv")

        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        val sb = StringBuilder()
        // UTF-8 BOM for seamless Excel compatibility on Windows/macOS
        sb.append('\uFEFF')
        sb.appendLine("交易时间,类型,商户名称,分类,支付渠道,金额(元),状态,置信度,备注")
        for (item in expenses) {
            val typeLabel = if (item.status == ExpenseStatus.REFUND) "退款/冲销" else "支出"
            val statusLabel = when (item.status) {
                ExpenseStatus.CONFIRMED -> "已入账"
                ExpenseStatus.PENDING -> "待确认"
                ExpenseStatus.REFUND -> "退款"
                ExpenseStatus.IGNORED -> "已忽略"
            }
            val row = listOf(
                dateFmt.format(Date(item.transactionTimeMillis)),
                typeLabel,
                escapeCsv(item.merchant),
                escapeCsv(item.category),
                escapeCsv(item.paymentChannel),
                MoneyUtils.formatCents(item.amountCents, withSymbol = false),
                statusLabel,
                "${(item.confidenceScore * 100).toInt()}%",
                escapeCsv(item.note)
            ).joinToString(",")
            sb.appendLine(row)
        }
        csvFile.writeText(sb.toString(), Charsets.UTF_8)

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            csvFile
        )
    }

    suspend fun exportLocalBackupUri(): Uri = withContext(Dispatchers.IO) {
        val expenses = expenseDao.getAllExpensesSnapshot()
        val rules = categoryRuleDao.getAllRulesSnapshot().filter { it.isCustom }

        val root = JSONObject().apply {
            put("version", 1)
            put("exportedAtMillis", System.currentTimeMillis())
            put("expenses", JSONArray().apply {
                expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("amountCents", e.amountCents)
                        put("merchant", e.merchant)
                        put("category", e.category)
                        put("paymentChannel", e.paymentChannel)
                        put("transactionTimeMillis", e.transactionTimeMillis)
                        put("confidenceScore", e.confidenceScore.toDouble())
                        put("status", e.status.name)
                        put("fingerprint", e.fingerprint)
                        put("imageMd5", e.imageMd5)
                        put("note", e.note)
                        put("createdAtMillis", e.createdAtMillis)
                    })
                }
            })
            put("customRules", JSONArray().apply {
                rules.forEach { r ->
                    put(JSONObject().apply {
                        put("keyword", r.keyword)
                        put("category", r.category)
                    })
                }
            })
        }

        val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
        val outFile = File(backupDir, "snapledger_backup_$timestamp.json")
        outFile.writeText(root.toString(2), Charsets.UTF_8)

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    suspend fun restoreFromBackupUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val jsonText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
            it.readText()
        } ?: throw IllegalStateException("无法读取备份文件")

        val root = JSONObject(jsonText)
        val expensesArr = root.optJSONArray("expenses") ?: JSONArray()
        var importedCount = 0

        for (i in 0 until expensesArr.length()) {
            val obj = expensesArr.getJSONObject(i)
            val amountCents = obj.optLong("amountCents", 0L)
            if (amountCents <= 0L) continue
            val merchant = obj.optString("merchant", "日常消费")
            val txTime = obj.optLong("transactionTimeMillis", System.currentTimeMillis())
            val fingerprint = obj.optString("fingerprint").ifBlank {
                ReceiptParser.buildFingerprint(merchant)
            }
            val md5 = obj.optString("imageMd5").takeIf { it.isNotBlank() && it != "null" }

            val existing = findDuplicateExpense(
                amountCents = amountCents,
                fingerprint = fingerprint,
                txTimeMillis = txTime,
                windowMinutes = 5,
                imageMd5 = md5
            )
            if (existing == null) {
                expenseDao.insert(
                    ExpenseEntity(
                        amountCents = amountCents,
                        merchant = merchant,
                        category = obj.optString("category", "其他"),
                        paymentChannel = obj.optString("paymentChannel", "其他"),
                        transactionTimeMillis = txTime,
                        confidenceScore = obj.optDouble("confidenceScore", 1.0).toFloat(),
                        status = runCatching {
                            ExpenseStatus.valueOf(obj.optString("status", ExpenseStatus.CONFIRMED.name))
                        }.getOrDefault(ExpenseStatus.CONFIRMED),
                        fingerprint = fingerprint,
                        imageMd5 = md5,
                        note = obj.optString("note", ""),
                        createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    )
                )
                importedCount++
            }
        }

        val rulesArr = root.optJSONArray("customRules")
        if (rulesArr != null) {
            for (i in 0 until rulesArr.length()) {
                val obj = rulesArr.getJSONObject(i)
                addCustomRule(obj.optString("keyword"), obj.optString("category", "其他"))
            }
        }

        importedCount
    }

    private fun escapeCsv(value: String): String {
        val cleaned = value.replace("\"", "\"\"")
        return "\"$cleaned\""
    }
}
