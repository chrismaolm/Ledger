package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.scanner.ScreenshotNotificationHelper
import com.example.ui.LedgerViewModel
import com.example.ui.components.ManualExpenseSheet
import com.example.ui.components.QuickAddActionSheet
import com.example.ui.components.ReceiptComparisonSheet
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.InsightsScreen
import com.example.ui.screens.ScannerHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SnapLedgerTheme

private object Routes {
    const val LEDGER = "ledger"
    const val INSIGHTS = "insights"
    const val SETTINGS = "settings"
    const val SCANNER_HUB = "scanner_hub"
}

private data class BottomTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {

    private var pendingSharedUris = mutableStateOf<List<Uri>>(emptyList())
    private var pendingDeepLinkExpenseId = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val viewModel: LedgerViewModel = viewModel()
            val prefs by viewModel.preferences.collectAsStateWithLifecycle()

            SnapLedgerTheme(themeMode = prefs.themeMode) {
                SnapLedgerRoot(
                    viewModel = viewModel,
                    sharedUris = pendingSharedUris.value,
                    onSharedUrisConsumed = { pendingSharedUris.value = emptyList() },
                    deepLinkExpenseId = pendingDeepLinkExpenseId.value,
                    onDeepLinkConsumed = { pendingDeepLinkExpenseId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val expenseId = intent.getLongExtra(ScreenshotNotificationHelper.EXTRA_EXPENSE_ID, -1L)
        if (expenseId > 0L) {
            pendingDeepLinkExpenseId.value = expenseId
        }

        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                if (uri != null) pendingSharedUris.value = listOf(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(
                    intent,
                    Intent.EXTRA_STREAM,
                    Uri::class.java
                )
                if (!uris.isNullOrEmpty()) pendingSharedUris.value = uris
            }
        }
    }
}

@Composable
private fun SnapLedgerRoot(
    viewModel: LedgerViewModel,
    sharedUris: List<Uri>,
    onSharedUrisConsumed: () -> Unit,
    deepLinkExpenseId: Long?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.LEDGER

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val insightsState by viewModel.insightsState.collectAsStateWithLifecycle()
    val scanLogs by viewModel.scanLogs.collectAsStateWithLifecycle()
    val rules by viewModel.categoryRules.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedExpense by viewModel.selectedExpense.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val lastBatchSummary by viewModel.lastBatchSummary.collectAsStateWithLifecycle()

    var showQuickAddSheet by remember { mutableStateOf(false) }
    var showManualEntrySheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.scanPickedUris(uris)
        }
    }

    val folderTreePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.onScreenshotFolderSelected(treeUri)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val restoreBackupPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreBackup(uri)
        }
    }

    LaunchedEffect(sharedUris) {
        if (sharedUris.isNotEmpty()) {
            viewModel.scanPickedUris(sharedUris)
            onSharedUrisConsumed()
        }
    }

    LaunchedEffect(deepLinkExpenseId) {
        if (deepLinkExpenseId != null) {
            viewModel.openExpenseById(deepLinkExpenseId)
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeToast()
        }
    }

    val launchScreenshotsPicker = {
        multiPhotoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val tabs = remember {
        listOf(
            BottomTab(Routes.LEDGER, "账单", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "tab_ledger"),
            BottomTab(Routes.INSIGHTS, "统计", Icons.Rounded.BarChart, Icons.Outlined.BarChart, "tab_insights"),
            BottomTab(Routes.SETTINGS, "我的", Icons.Rounded.Person, Icons.Outlined.Person, "tab_settings")
        )
    }

    val showChrome = currentRoute != Routes.SCANNER_HUB

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showChrome && !useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.LEDGER) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (showChrome) {
                    FloatingActionButton(
                        onClick = { showQuickAddSheet = true },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_quick_add")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "快速记账或导入截图")
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useNavigationRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (!selected) {
                                        navController.navigate(tab.route) {
                                            popUpTo(Routes.LEDGER) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.LEDGER,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.LEDGER) {
                        DashboardScreen(
                            uiState = dashboardState,
                            isScanning = isScanning,
                            onExpenseClick = { viewModel.selectExpense(it) },
                            onConfirmPending = { viewModel.confirmPending(it) },
                            onIgnorePending = { viewModel.ignorePending(it) },
                            onOpenScannerHub = { navController.navigate(Routes.SCANNER_HUB) },
                            onPickScreenshots = launchScreenshotsPicker,
                            onManualAdd = { showManualEntrySheet = true }
                        )
                    }

                    composable(Routes.INSIGHTS) {
                        InsightsScreen(
                            snapshot = insightsState,
                            onExpenseClick = { viewModel.selectExpense(it) }
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            preferences = preferences,
                            onToggleAutoListen = { enabled ->
                                if (enabled && preferences.screenshotTreeUri.isNullOrBlank()) {
                                    viewModel.setAutoListenEnabled(true)
                                    folderTreePicker.launch(null)
                                } else {
                                    viewModel.setAutoListenEnabled(enabled)
                                }
                            },
                            onToggleAutoRecord = { viewModel.setAutoRecordHighConfidence(it) },
                            onSelectScreenshotFolder = { folderTreePicker.launch(null) },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenScannerHub = { navController.navigate(Routes.SCANNER_HUB) },
                            onBudgetChanged = { viewModel.setMonthlyBudgetCents(it) },
                            onDedupWindowChanged = { viewModel.setDedupWindowMinutes(it) },
                            onThemeModeChanged = { viewModel.setThemeMode(it) },
                            onExportCsv = {
                                viewModel.exportCsv { uri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/csv"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "导出 CSV 账单"))
                                }
                            },
                            onExportBackup = {
                                viewModel.exportBackup { uri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "保存本地备份"))
                                }
                            },
                            onRestoreBackup = {
                                restoreBackupPicker.launch(arrayOf("application/json", "text/plain"))
                            }
                        )
                    }

                    composable(Routes.SCANNER_HUB) {
                        ScannerHubScreen(
                            scanLogs = scanLogs,
                            rules = rules,
                            hasAuthorizedFolder = !preferences.screenshotTreeUri.isNullOrBlank(),
                            isScanning = isScanning,
                            lastBatchSummary = lastBatchSummary,
                            onBack = { navController.popBackStack() },
                            onPickScreenshots = launchScreenshotsPicker,
                            onScanAuthorizedFolder = { viewModel.scanAuthorizedFolderNow() },
                            onClearLogs = { viewModel.clearScanLogs() },
                            onAddRule = { kw, cat -> viewModel.addCustomRule(kw, cat) },
                            onDeleteRule = { viewModel.deleteRule(it) }
                        )
                    }
                }
            }
        }
    }

    selectedExpense?.let { expense ->
        ReceiptComparisonSheet(
            expense = expense,
            onDismiss = { viewModel.selectExpense(null) },
            onSave = { updated -> viewModel.updateExpense(updated) },
            onDelete = { toDelete -> viewModel.deleteExpense(toDelete) }
        )
    }

    if (showQuickAddSheet) {
        QuickAddActionSheet(
            onDismiss = { showQuickAddSheet = false },
            onImportScreenshots = launchScreenshotsPicker,
            onOpenManualEntry = { showManualEntrySheet = true }
        )
    }

    if (showManualEntrySheet) {
        ManualExpenseSheet(
            onDismiss = { showManualEntrySheet = false },
            onSubmit = { amountCents, merchant, category, channel, note ->
                viewModel.addManualExpense(amountCents, merchant, category, channel, note)
            }
        )
    }
}
