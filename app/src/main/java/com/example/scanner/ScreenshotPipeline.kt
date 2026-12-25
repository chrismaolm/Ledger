package com.example.scanner

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.local.ExpenseEntity
import com.example.data.local.ExpenseStatus
import com.example.data.local.MoneyUtils
import com.example.data.local.ScanLogEntity
import com.example.data.local.ScanOutcome
import com.example.data.repository.LedgerRepository
import com.example.ocr.MlKitOcrEngine
import com.example.ocr.ReceiptParseResult
import com.example.ocr.ReceiptParser
import kotlinx.coroutines.flow.first

data class BatchScanSummary(
    val total: Int,
    val recordedCount: Int,
    val pendingCount: Int,
    val duplicateCount: Int,
    val skippedCount: Int,
    val failedCount: Int
)

class ScreenshotPipeline(
    private val context: Context,
    private val repository: LedgerRepository,
    private val ocrEngine: MlKitOcrEngine
) {

    suspend fun processBatch(
        uris: List<Uri>,
        notifyEach: Boolean = false
    ): BatchScanSummary {
        var recorded = 0
        var pending = 0
        var duplicate = 0
        var skipped = 0
        var failed = 0

        for (uri in uris) {
            when (processSingleUri(uri, skipIfAlreadyLogged = false, sendNotification = notifyEach)) {
                ScanOutcome.AUTO_RECORDED -> recorded++
                ScanOutcome.PENDING_CONFIRM -> pending++
                ScanOutcome.DUPLICATE_BLOCKED -> duplicate++
                ScanOutcome.NON_EXPENSE_SKIPPED -> skipped++
                ScanOutcome.FAILED -> failed++
            }
        }

        return BatchScanSummary(
            total = uris.size,
            recordedCount = recorded,
            pendingCount = pending,
            duplicateCount = duplicate,
            skippedCount = skipped,
            failedCount = failed
        )
    }

    suspend fun scanAuthorizedFolder(
        treeUri: Uri,
        notifyOnMatch: Boolean
    ): BatchScanSummary {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: return BatchScanSummary(0, 0, 0, 0, 0, 0)

        val candidates = root.listFiles()
            .filter { file ->
                file.isFile &&
                    (file.type?.startsWith("image/") == true ||
                        file.name?.lowercase()?.let {
                            it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".webp")
                        } == true)
            }
            .sortedByDescending { it.lastModified() }
            .take(15)

        var recorded = 0
        var pending = 0
        var duplicate = 0
        var skipped = 0
        var failed = 0

        for (doc in candidates) {
            val uriStr = doc.uri.toString()
            if (repository.hasScannedUriOrMd5(uriStr, null)) continue
            when (
                processSingleUri(
                    uri = doc.uri,
                    skipIfAlreadyLogged = true,
                    sendNotification = notifyOnMatch,
                    fallbackTimeMillis = doc.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis(),
                    displayNameOverride = doc.name
                )
            ) {
                ScanOutcome.AUTO_RECORDED -> recorded++
                ScanOutcome.PENDING_CONFIRM -> pending++
                ScanOutcome.DUPLICATE_BLOCKED -> duplicate++
                ScanOutcome.NON_EXPENSE_SKIPPED -> skipped++
                ScanOutcome.FAILED -> failed++
            }
        }

        return BatchScanSummary(
            total = recorded + pending + duplicate + skipped + failed,
            recordedCount = recorded,
            pendingCount = pending,
            duplicateCount = duplicate,
            skippedCount = skipped,
            failedCount = failed
        )
    }

    suspend fun processSingleUri(
        uri: Uri,
        skipIfAlreadyLogged: Boolean = true,
        sendNotification: Boolean = true,
        fallbackTimeMillis: Long = System.currentTimeMillis(),
        displayNameOverride: String? = null
    ): ScanOutcome {
        val displayName = displayNameOverride ?: resolveDisplayName(uri)
        val uriString = uri.toString()

        return runCatching {
            val ocr = ocrEngine.recognizeFromUri(uri)
            if (skipIfAlreadyLogged && repository.hasScannedUriOrMd5(uriString, ocr.imageMd5)) {
                return ScanOutcome.DUPLICATE_BLOCKED
            }

            val prefs = repository.userPreferences.first()
            val rules = repository.getRulesSnapshot()
            val parsed = ReceiptParser.parse(
                rawText = ocr.text,
                fallbackTimeMillis = fallbackTimeMillis,
                rules = rules
            )

            when (parsed) {
                is ReceiptParseResult.NonExpense -> {
                    repository.insertScanLog(
                        ScanLogEntity(
                            sourceUri = uriString,
                            displayName = displayName,
                            imageMd5 = ocr.imageMd5,
                            outcome = ScanOutcome.NON_EXPENSE_SKIPPED,
                            summary = parsed.reason,
                            rawSnippet = ocr.text.take(180)
                        )
                    )
                    ScanOutcome.NON_EXPENSE_SKIPPED
                }

                is ReceiptParseResult.ExpenseDetected -> {
                    val existing = repository.findDuplicateExpense(
                        amountCents = parsed.amountCents,
                        fingerprint = parsed.fingerprint,
                        txTimeMillis = parsed.transactionTimeMillis,
                        windowMinutes = prefs.dedupWindowMinutes,
                        imageMd5 = ocr.imageMd5
                    )

                    if (existing != null) {
                        repository.insertScanLog(
                            ScanLogEntity(
                                sourceUri = uriString,
                                displayName = displayName,
                                imageMd5 = ocr.imageMd5,
                                outcome = ScanOutcome.DUPLICATE_BLOCKED,
                                summary = "已拦截重复账单 (${MoneyUtils.formatCents(parsed.amountCents)})",
                                amountCents = parsed.amountCents,
                                merchant = parsed.merchant,
                                rawSnippet = ocr.text.take(180)
                            )
                        )
                        return ScanOutcome.DUPLICATE_BLOCKED
                    }

                    val status = when {
                        parsed.isRefund -> ExpenseStatus.REFUND
                        prefs.autoRecordHighConfidence &&
                            parsed.confidenceScore >= prefs.highConfidenceThreshold -> ExpenseStatus.CONFIRMED
                        else -> ExpenseStatus.PENDING
                    }

                    val insertedId = repository.insertExpense(
                        ExpenseEntity(
                            amountCents = parsed.amountCents,
                            merchant = parsed.merchant,
                            category = parsed.category,
                            paymentChannel = parsed.paymentChannel,
                            transactionTimeMillis = parsed.transactionTimeMillis,
                            screenshotUri = uriString,
                            localThumbPath = ocr.localThumbPath,
                            ocrRawText = ocr.text,
                            confidenceScore = parsed.confidenceScore,
                            status = status,
                            fingerprint = parsed.fingerprint,
                            imageMd5 = ocr.imageMd5,
                            note = parsed.note
                        )
                    )

                    val outcome = if (status == ExpenseStatus.CONFIRMED || status == ExpenseStatus.REFUND) {
                        ScanOutcome.AUTO_RECORDED
                    } else {
                        ScanOutcome.PENDING_CONFIRM
                    }

                    val summaryText = if (outcome == ScanOutcome.AUTO_RECORDED) {
                        "已自动入账 ${MoneyUtils.formatCents(parsed.amountCents)} · ${parsed.category}"
                    } else {
                        "已加入待确认队列 ${MoneyUtils.formatCents(parsed.amountCents)}"
                    }

                    repository.insertScanLog(
                        ScanLogEntity(
                            sourceUri = uriString,
                            displayName = displayName,
                            imageMd5 = ocr.imageMd5,
                            outcome = outcome,
                            summary = summaryText,
                            amountCents = parsed.amountCents,
                            merchant = parsed.merchant,
                            rawSnippet = ocr.text.take(180)
                        )
                    )

                    if (sendNotification) {
                        ScreenshotNotificationHelper.postReceiptDetectedNotification(
                            context = context,
                            expenseId = insertedId,
                            amountCents = parsed.amountCents,
                            merchant = parsed.merchant,
                            category = parsed.category,
                            status = status
                        )
                    }

                    outcome
                }
            }
        }.getOrElse { error ->
            repository.insertScanLog(
                ScanLogEntity(
                    sourceUri = uriString,
                    displayName = displayName,
                    imageMd5 = "",
                    outcome = ScanOutcome.FAILED,
                    summary = error.message ?: "截图解析失败",
                    rawSnippet = ""
                )
            )
            ScanOutcome.FAILED
        }
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        }
        return uri.lastPathSegment ?: "screenshot.png"
    }
}
