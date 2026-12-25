package com.example.scanner

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.DocumentsContract
import androidx.core.content.ContextCompat
import com.example.SnapLedgerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ScreenshotMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var observer: ContentObserver? = null
    private var watchedUri: Uri? = null
    private var debounceJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = ScreenshotNotificationHelper.buildMonitorNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                ScreenshotNotificationHelper.MONITOR_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(ScreenshotNotificationHelper.MONITOR_NOTIFICATION_ID, notification)
        }

        serviceScope.launch {
            val app = applicationContext as SnapLedgerApp
            val treeUriStr = app.container.repository.userPreferences.first().screenshotTreeUri
            if (treeUriStr.isNullOrBlank()) {
                stopSelf()
                return@launch
            }
            val treeUri = Uri.parse(treeUriStr)
            registerTreeObserver(treeUri)
            ScreenshotScanWorker.enqueueFolderScan(applicationContext, treeUri)
        }

        return START_STICKY
    }

    private fun registerTreeObserver(treeUri: Uri) {
        unregisterObserver()
        val childrenUri = runCatching {
            DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
        }.getOrNull() ?: treeUri

        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                scheduleScan(treeUri)
            }
        }

        runCatching {
            contentResolver.registerContentObserver(childrenUri, true, contentObserver)
            observer = contentObserver
            watchedUri = childrenUri
        }

        // Light fallback poll while active to catch OEM storage providers that suppress notifyChange
        serviceScope.launch {
            while (isActive) {
                delay(20_000L)
                ScreenshotScanWorker.enqueueFolderScan(applicationContext, treeUri)
            }
        }
    }

    private fun scheduleScan(treeUri: Uri) {
        debounceJob?.cancel()
        debounceJob = serviceScope.launch {
            delay(800L)
            ScreenshotScanWorker.enqueueFolderScan(applicationContext, treeUri)
        }
    }

    private fun unregisterObserver() {
        observer?.let {
            runCatching { contentResolver.unregisterContentObserver(it) }
        }
        observer = null
        watchedUri = null
    }

    override fun onDestroy() {
        unregisterObserver()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_STOP = "com.example.scanner.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context, ScreenshotMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenshotMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
