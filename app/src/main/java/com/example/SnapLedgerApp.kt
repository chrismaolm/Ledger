package com.example

import android.app.Application
import android.content.Context
import com.example.data.local.SnapLedgerDatabase
import com.example.data.local.UserPreferencesDataStore
import com.example.data.repository.LedgerRepository
import com.example.ocr.MlKitOcrEngine
import com.example.scanner.ScreenshotNotificationHelper
import com.example.scanner.ScreenshotPipeline

class AppContainer(context: Context) {
    private val database = SnapLedgerDatabase.getInstance(context)
    private val prefsDataStore = UserPreferencesDataStore(context)
    val repository = LedgerRepository(
        context = context,
        expenseDao = database.expenseDao(),
        scanLogDao = database.scanLogDao(),
        categoryRuleDao = database.categoryRuleDao(),
        prefsDataStore = prefsDataStore
    )
    private val ocrEngine = MlKitOcrEngine(context)
    val pipeline = ScreenshotPipeline(
        context = context,
        repository = repository,
        ocrEngine = ocrEngine
    )
}

class SnapLedgerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ScreenshotNotificationHelper.ensureChannels(this)
    }
}
