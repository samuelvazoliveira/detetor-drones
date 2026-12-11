package pt.samuel.detetordrones

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private enum class NotificationBlock { APP, ALERT_CHANNEL }

    private val bluetoothPermissions = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
    )
    private var bluetoothGranted by mutableStateOf(false)
    private var notificationBlock by mutableStateOf<NotificationBlock?>(null)
    private var actionMessage by mutableStateOf<String?>(null)

    private val askBluetooth = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshAccess()
        startDetectorIfNeeded()
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshAccess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        Repo.init(this)
        refreshAccess()
        setContent { DetetorTheme { Screen() } }
    }

    override fun onResume() {
        super.onResume()
        refreshAccess()
        startDetectorIfNeeded()
    }

    private fun refreshAccess() {
        bluetoothGranted = bluetoothPermissions.all(::permissionGranted)
        val manager = getSystemService(NotificationManager::class.java)
        notificationBlock = when {
            !manager.areNotificationsEnabled() -> NotificationBlock.APP
            manager.getNotificationChannel(DetectorService.CH_ALERT)?.importance ==
                NotificationManager.IMPORTANCE_NONE -> NotificationBlock.ALERT_CHANNEL
            else -> null
        }
    }

    private fun permissionGranted(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun startDetectorIfNeeded() {
        if (bluetoothGranted && DetectorService.instance == null) {
            perform("Não foi possível iniciar a ligação ao detetor.") { DetectorService.start(this) }
        }
    }

    private fun bluetoothAction() {
        if (bluetoothGranted) {
            openSettings(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            return
        }
        val missing = bluetoothPermissions.filterNot(::permissionGranted)
        if (mayRequest("asked_bluetooth", missing)) {
            askBluetooth.launch(missing.toTypedArray())
        } else {
            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun notificationsAction() {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (notificationBlock == NotificationBlock.APP && Build.VERSION.SDK_INT >= 33 &&
            !permissionGranted(permission) && mayRequest("asked_notifications", listOf(permission))
        ) {
            askNotifications.launch(permission)
            return
        }
        val intent = if (notificationBlock == NotificationBlock.ALERT_CHANNEL) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_CHANNEL_ID, DetectorService.CH_ALERT)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        }
        openSettings(intent.putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
    }

    private fun mayRequest(key: String, missing: List<String>): Boolean {
        val prefs = getPreferences(MODE_PRIVATE)
        val firstRequest = !prefs.getBoolean(key, false)
        if (firstRequest) prefs.edit().putBoolean(key, true).apply()
        return firstRequest || missing.any(::shouldShowRequestPermissionRationale)
    }

    private fun openSettings(intent: Intent) = perform("Não foi possível abrir as definições.") { startActivity(intent) }

    private fun openMap(lat: String, lon: String, label: String) = perform("Não há uma app de mapas disponível.") {
        val destination = Uri.encode("$lat,$lon($label)")
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$destination")))
    }

    private fun perform(errorMessage: String, action: () -> Unit) {
        try {
            action()
        } catch (error: RuntimeException) {
            Log.w("DetetorDrones", errorMessage, error)
            actionMessage = errorMessage
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Screen() {
        val conn by Repo.conn.collectAsState()
        val status by Repo.status.collectAsState()
        val alerts by Repo.alerts.collectAsState()
        val syncing by DetectorService.historySyncActive.collectAsState()
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val screenStates = rememberSaveableStateHolder()
        var showingHistory by rememberSaveable { mutableStateOf(false) }
        var selected by remember { mutableStateOf<Ev?>(null) }
        var exporting by remember { mutableStateOf(false) }
        var confirmNewDetector by rememberSaveable { mutableStateOf(false) }

        LaunchedEffect(actionMessage) {
            val message = actionMessage ?: return@LaunchedEffect
            snackbar.showSnackbar(message)
            if (actionMessage == message) actionMessage = null
        }

        val exportPdf: () -> Unit = {
            if (!exporting) {
                exporting = true
                scope.launch {
                    try {
                        val file = Report.createPdf(applicationContext)
                        Report.share(this@MainActivity, file)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        Log.w("DetetorDrones", "Falha ao exportar o relatório", error)
                        actionMessage = "Não foi possível exportar o PDF. Tenta novamente."
                    } finally {
                        exporting = false
                    }
                }
            }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Detetor de Drones", style = MaterialTheme.typography.titleLarge) },
                    actions = { SettingsMenu(onChangeDetector = { confirmNewDetector = true }) },
                )
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = !showingHistory,
                        onClick = { showingHistory = false },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text("Monitor") },
                    )
                    NavigationBarItem(
                        selected = showingHistory,
                        onClick = { showingHistory = true },
                        icon = { Icon(Icons.Filled.List, contentDescription = null) },
                        label = { Text("Histórico") },
                    )
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Box(
                Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
                contentAlignment = Alignment.TopCenter,
            ) {
                val screenModifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()
                if (showingHistory) {
                    screenStates.SaveableStateProvider("history") {
                        HistoryScreen(alerts, { selected = it }, exportPdf, exporting, screenModifier)
                    }
                } else {
                    screenStates.SaveableStateProvider("monitor") {
                        MonitorScreen(
                            connection = conn,
                            detectorStatus = status,
                            bluetoothGranted = bluetoothGranted,
                            notificationsBlocked = notificationBlock != null,
                            syncingHistory = syncing,
                            recentAlerts = alerts,
                            onBluetooth = ::bluetoothAction,
                            onNotifications = ::notificationsAction,
                            onRetryConnection = {
                                perform("Não foi possível iniciar a ligação ao detetor.") {
                                    DetectorService.retry(this@MainActivity)
                                }
                            },
                            onHistory = { showingHistory = true },
                            onAlert = { selected = it },
                            modifier = screenModifier,
                        )
                    }
                }
            }
        }

        selected?.let { event ->
            AlertDetail(
                event = event,
                onDismiss = { selected = null },
                onMap = ::openMap,
                onIgnore = { id ->
                    perform("Não foi possível ignorar a rede.") {
                        DetectorService.ignore(this, id)
                        actionMessage = "Rede guardada como ignorada neste telemóvel."
                    }
                },
            )
        }
        if (confirmNewDetector) {
            AlertDialog(
                onDismissRequest = { confirmNewDetector = false },
                title = { Text("Procurar outro detetor?") },
                text = { Text("A app esquece o detetor guardado e inicia uma nova procura. O histórico fica neste telemóvel.") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmNewDetector = false
                        if (bluetoothGranted) {
                            perform("Não foi possível iniciar a procura.") { DetectorService.forget(this) }
                        } else {
                            bluetoothAction()
                        }
                    }) { Text("Iniciar procura") }
                },
                dismissButton = { TextButton(onClick = { confirmNewDetector = false }) { Text("Cancelar") } },
            )
        }
    }

    @Composable
    private fun SettingsMenu(onChangeDetector: () -> Unit) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Filled.Settings, contentDescription = "Definições")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("Bluetooth") }, onClick = {
                    expanded = false
                    bluetoothAction()
                })
                DropdownMenuItem(text = { Text("Notificações") }, onClick = {
                    expanded = false
                    notificationsAction()
                })
                DropdownMenuItem(text = { Text("Bateria") }, onClick = {
                    expanded = false
                    openSettings(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                })
                DropdownMenuItem(text = { Text("Procurar outro detetor") }, onClick = {
                    expanded = false
                    onChangeDetector()
                })
            }
        }
    }
}
