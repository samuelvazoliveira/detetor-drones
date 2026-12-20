package pt.samuel.detetordrones

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONObject

@Composable
internal fun MonitorScreen(
    connection: String,
    detectorStatus: JSONObject?,
    bluetoothGranted: Boolean,
    notificationsBlocked: Boolean,
    syncingHistory: Boolean,
    recentAlerts: List<Ev>,
    onBluetooth: () -> Unit,
    onNotifications: () -> Unit,
    onRetryConnection: () -> Unit,
    onHistory: () -> Unit,
    onAlert: (Ev) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ready = bluetoothGranted && connection == "Ligado"
    val status = detectorStatus.takeIf { ready }
    val bluetoothOff = connection == "Bluetooth desligado"
    val signal = when {
        !bluetoothGranted -> MonitorSignal("Bluetooth por autorizar", "Autoriza a ligação para começar a receber alertas.", "Autorizar Bluetooth", onBluetooth)
        ready -> MonitorSignal("Detetor ligado", "Ligação Bluetooth estabelecida.")
        bluetoothOff -> MonitorSignal("Bluetooth desligado", "Ativa o Bluetooth para voltar a ligar ao detetor.", "Abrir Bluetooth", onBluetooth)
        connection == "Desligado" -> MonitorSignal("Detetor desligado", "O histórico continua disponível neste telemóvel.", "Tentar ligação", onRetryConnection)
        else -> MonitorSignal(connection, "Mantém o detetor ligado e ao alcance do telemóvel.")
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "connection") { ConnectionPanel(signal, ready, syncingHistory) }
        item(key = "diagnostics") {
            DiagnosticsPanel(status, ready, notificationsBlocked, onNotifications)
        }
        item(key = "recent-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Alertas recentes",
                    modifier = Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                TextButton(onClick = onHistory) { Text("Ver histórico") }
            }
        }
        if (recentAlerts.isEmpty()) {
            item(key = "no-recent") {
                Text(
                    "Ainda não há alertas guardados.",
                    modifier = Modifier.padding(vertical = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(recentAlerts.take(5), key = { "recent-${it.rid}-${it.ts}" }) { event ->
            AlertRow(event, onOpen = { onAlert(event) })
        }
    }
}

private data class MonitorSignal(
    val title: String,
    val detail: String,
    val action: String? = null,
    val onAction: (() -> Unit)? = null,
)

@Composable
private fun ConnectionPanel(signal: MonitorSignal, ready: Boolean, syncingHistory: Boolean) {
    val palette = MaterialTheme.colorScheme
    val tint = if (ready) palette.primary else palette.tertiary
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (ready) palette.primaryContainer else palette.surfaceContainerHigh,
        contentColor = if (ready) palette.onPrimaryContainer else palette.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                SignalMark(tint)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        signal.title,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(signal.detail, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (ready && syncingHistory) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("A recuperar histórico do detetor…", style = MaterialTheme.typography.labelLarge)
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = tint)
                }
            }
            if (signal.action != null && signal.onAction != null) {
                Button(onClick = signal.onAction) { Text(signal.action) }
            }
        }
    }
}

@Composable
private fun SignalMark(tint: Color) {
    Canvas(Modifier.size(54.dp).background(tint.copy(alpha = 0.10f), CircleShape)) {
        val origin = Offset(center.x, size.height * 0.70f)
        drawCircle(tint, radius = 3.2.dp.toPx(), center = origin)
        listOf(10f, 18f).forEachIndexed { index, radiusDp ->
            val radius = radiusDp.dp.toPx()
            drawArc(
                color = tint.copy(alpha = if (index == 0) 0.95f else 0.65f),
                startAngle = 220f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(origin.x - radius, origin.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
private fun DiagnosticsPanel(
    status: JSONObject?,
    ready: Boolean,
    notificationsBlocked: Boolean,
    onNotifications: () -> Unit,
) {
    val clock = when {
        !ready -> "A aguardar ligação"
        status?.has("time_ok") != true -> "A aguardar dados"
        status.optBoolean("time_ok") -> "Sincronizado"
        else -> "Por confirmar"
    }
    val palette = MaterialTheme.colorScheme
    val modules = status?.optJSONObject("devs")
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = palette.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Verificações", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            CheckRow("Relógio do detetor", clock, warning = ready && status?.optBoolean("time_ok") == false)
            modules?.optJSONObject("s3")?.let { module ->
                HorizontalDivider(color = palette.outlineVariant)
                CheckRow("Módulo ESP32-S3", if (module.optBoolean("ok")) "Disponível" else "Indisponível", !module.optBoolean("ok"))
            }
            modules?.optJSONObject("c5")?.let { module ->
                HorizontalDivider(color = palette.outlineVariant)
                CheckRow("Módulo 5 GHz", if (module.optBoolean("ok")) "Disponível" else "Indisponível", !module.optBoolean("ok"))
            }
            modules?.optJSONObject("sdr")?.let { module ->
                HorizontalDivider(color = palette.outlineVariant)
                CheckRow("Módulo SDR", if (module.optBoolean("ok")) "Disponível" else "Indisponível", !module.optBoolean("ok"))
            }
            HorizontalDivider(color = palette.outlineVariant)
            CheckRow("Notificações de alerta", if (notificationsBlocked) "Desativadas" else "Ativas", notificationsBlocked)
            if (notificationsBlocked) {
                TextButton(onClick = onNotifications, modifier = Modifier.align(Alignment.End)) {
                    Text("Configurar notificações")
                }
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, value: String, warning: Boolean) {
    val palette = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            value,
            modifier = Modifier.widthIn(max = 144.dp),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
            color = if (warning) palette.tertiary else palette.onSurfaceVariant,
        )
    }
}

@Composable
internal fun AlertRow(event: Ev, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val palette = MaterialTheme.colorScheme
    val category = event.alertCategory()
    val accent = when (category) {
        AlertCategory.REMOTE_ID -> palette.primary
        AlertCategory.WIFI -> palette.tertiary
        AlertCategory.RADIO -> palette.secondary
    }
    val label = when (category) {
        AlertCategory.REMOTE_ID -> "Remote ID"
        AlertCategory.WIFI -> "Indício Wi-Fi"
        AlertCategory.RADIO -> "Indício de rádio"
    }
    Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = RoundedCornerShape(15.dp),
        color = palette.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(9.dp).background(accent, CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = accent)
                Text(event.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(Report.when_(event), style = MaterialTheme.typography.bodySmall, color = palette.onSurfaceVariant)
            }
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = palette.onSurfaceVariant)
        }
    }
}
