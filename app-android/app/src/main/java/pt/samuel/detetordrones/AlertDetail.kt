package pt.samuel.detetordrones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlertDetail(
    event: Ev,
    onDismiss: () -> Unit,
    onMap: (String, String, String) -> Unit,
    onIgnore: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val evidence = when {
        event.isWifiHint -> AlertEvidence.WIFI
        event.isRf -> AlertEvidence.RADIO
        else -> AlertEvidence.REMOTE_ID
    }
    var details by remember(event) { mutableStateOf<AlertDetailState>(AlertDetailState.Loading) }
    var attempt by remember(event) { mutableIntStateOf(0) }

    LaunchedEffect(event, attempt) {
        details = AlertDetailState.Loading
        try {
            details = withContext(Dispatchers.IO) {
                AlertDetailState.Ready(Report.lines(event).mapNotNull(::detailField))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            details = AlertDetailState.Failed
        }
    }

    val dronePosition = position(event.data.optString("lat"), event.data.optString("lon"))
    val pilotPosition = position(event.data.optString("op_lat"), event.data.optString("op_lon"))
    val dismissibleNetwork = event.droneId?.takeIf { event.isWifiHint && it.isNotBlank() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) { EvidenceLabel(evidence) }
                    TextButton(onClick = onDismiss) { Text("Fechar") }
                }
                Text(
                    event.title.trimEnd(':', ' '),
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    Report.when_(event),
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    Text(
                        evidence.summary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item {
                Text(
                    "Informação registada",
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            when (val state = details) {
                AlertDetailState.Loading -> item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(
                            "A carregar o detalhe…",
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                AlertDetailState.Failed -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Falha ao carregar o detalhe.",
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        TextButton(onClick = { attempt++ }) { Text("Tentar novamente") }
                    }
                }
                is AlertDetailState.Ready -> items(state.fields) { field ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            field.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(field.value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            if (dronePosition != null || pilotPosition != null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        dronePosition?.let { (lat, lon) ->
                            OutlinedButton(
                                onClick = { onMap(lat, lon, "Drone") },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Abrir mapa do drone") }
                        }
                        pilotPosition?.let { (lat, lon) ->
                            OutlinedButton(
                                onClick = { onMap(lat, lon, "Piloto") },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("Abrir mapa do piloto") }
                        }
                    }
                }
            }
            if (dismissibleNetwork != null) {
                item {
                    HorizontalDivider()
                    TextButton(onClick = {
                        onIgnore(dismissibleNetwork)
                        onDismiss()
                    }) { Text("Não é um drone") }
                    Text(
                        "Silencia os próximos alertas desta rede Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun EvidenceLabel(evidence: AlertEvidence) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when (evidence) {
        AlertEvidence.REMOTE_ID -> colors.primaryContainer to colors.onPrimaryContainer
        AlertEvidence.WIFI -> colors.tertiaryContainer to colors.onTertiaryContainer
        AlertEvidence.RADIO -> colors.secondaryContainer to colors.onSecondaryContainer
    }
    Surface(shape = RoundedCornerShape(8.dp), color = container, contentColor = content) {
        Text(
            evidence.label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

private enum class AlertEvidence(val label: String, val summary: String) {
    REMOTE_ID("Remote ID", "A informação de identificação vem do sinal recebido pelo detetor."),
    WIFI("Indício por Wi-Fi", "Foi detetado um padrão de rede associado a drones. A presença de um drone fica por confirmar."),
    RADIO("Atividade de rádio", "Foi detetada atividade de rádio. A identificação de um drone fica por confirmar."),
}

private sealed interface AlertDetailState {
    data object Loading : AlertDetailState
    data object Failed : AlertDetailState
    data class Ready(val fields: List<AlertDetailField>) : AlertDetailState
}

private data class AlertDetailField(val label: String, val value: String)

private fun detailField(line: String): AlertDetailField? {
    val label = line.substringBefore(": ")
    if (label == "Data/hora") return null
    val rawValue = line.substringAfter(": ", "")
    val value = when (label) {
        "Posição do drone", "Posição do piloto" -> rawValue.substringBefore("  https://maps.google.com/")
        "Identificação (Remote ID)" -> rawValue.takeUnless { it == "null" }.orEmpty()
        else -> rawValue
    }
    return AlertDetailField(label, value.ifBlank { "Por confirmar" })
}

private fun position(lat: String, lon: String): Pair<String, String>? {
    val latitude = lat.toDoubleOrNull() ?: return null
    val longitude = lon.toDoubleOrNull() ?: return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    return lat to lon
}
