package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import java.math.BigDecimal
import java.math.RoundingMode

enum class ExpenseStatus {
    CONFIRMED,
    PENDING,
    IGNORED,
    REFUND
}

enum class ScanOutcome {
    AUTO_RECORDED,
    PENDING_CONFIRM,
    DUPLICATE_BLOCKED,
    NON_EXPENSE_SKIPPED,
    FAILED
}

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** Stored in cents (分) to guarantee zero floating-point drift. */
    val amountCents: Long,
    val merchant: String,
    val category: String,
    val paymentChannel: String,
    val transactionTimeMillis: Long,
    val screenshotUri: String? = null,
    val localThumbPath: String? = null,
    val ocrRawText: String? = null,
    val confidenceScore: Float = 1.0f,
    val status: ExpenseStatus = ExpenseStatus.CONFIRMED,
    val fingerprint: String = "",
    val imageMd5: String? = null,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "scan_logs")
data class ScanLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceUri: String,
    val displayName: String,
    val imageMd5: String,
    val outcome: ScanOutcome,
    val summary: String,
    val amountCents: Long? = null,
    val merchant: String? = null,
    val rawSnippet: String = "",
    val scannedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "category_rules")
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val keyword: String,
    val category: String,
    val isCustom: Boolean = false
)

class LedgerTypeConverters {
    @TypeConverter
    fun fromExpenseStatus(value: ExpenseStatus): String = value.name

    @TypeConverter
    fun toExpenseStatus(value: String): ExpenseStatus =
        runCatching { ExpenseStatus.valueOf(value) }.getOrDefault(ExpenseStatus.CONFIRMED)

    @TypeConverter
    fun fromScanOutcome(value: ScanOutcome): String = value.name

    @TypeConverter
    fun toScanOutcome(value: String): ScanOutcome =
        runCatching { ScanOutcome.valueOf(value) }.getOrDefault(ScanOutcome.FAILED)
}

object MoneyUtils {
    private val hundred = BigDecimal(100)

    fun parseYuanToCents(input: String): Long? {
        val cleaned = input.trim().replace(",", "").replace("¥", "").replace("￥", "")
        if (cleaned.isEmpty()) return null
        return runCatching {
            BigDecimal(cleaned).multiply(hundred).setScale(0, RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()
    }

    fun formatCents(cents: Long, withSymbol: Boolean = true): String {
        val bd = BigDecimal.valueOf(cents).divide(hundred, 2, RoundingMode.HALF_UP)
        return if (withSymbol) "¥${bd.toPlainString()}" else bd.toPlainString()
    }
}
