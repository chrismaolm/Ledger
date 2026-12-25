package com.example.scanner

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.SnapLedgerApp

class ScreenshotScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? SnapLedgerApp ?: return Result.failure()
        val pipeline = app.container.pipeline
        val treeUriString = inputData.getString(KEY_TREE_URI)
            ?: return Result.success()

        return runCatching {
            val uri = Uri.parse(treeUriString)
            pipeline.scanAuthorizedFolder(treeUri = uri, notifyOnMatch = true)
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val KEY_TREE_URI = "key_tree_uri"
        private const val UNIQUE_WORK_NAME = "snap_ledger_folder_scan"

        fun enqueueFolderScan(context: Context, treeUri: Uri) {
            val request = OneTimeWorkRequestBuilder<ScreenshotScanWorker>()
                .setInputData(workDataOf(KEY_TREE_URI to treeUri.toString()))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
