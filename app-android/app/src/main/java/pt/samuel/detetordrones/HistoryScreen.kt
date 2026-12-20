package pt.samuel.detetordrones

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private enum class HistoryLoad { LOADING, READY, FAILED }

private data class HistoryViewState(
    val alerts: List<Ev> = emptyList(),
    val nextCursor: HistoryCursor? = null,
    val load: HistoryLoad = HistoryLoad.LOADING,
)

private val historyDateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
    .withLocale(Locale.forLanguageTag("pt-PT"))

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryScreen(
    recentAlerts: List<Ev>,
    onOpenAlert: (Ev) -> Unit,
    onExportPdf: () -> Unit,
    exporting: Boolean,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<AlertCategory?>(null) }
    var period by rememberSaveable { mutableStateOf(HistoryPeriod.ALL) }
    var settledQuery by remember { mutableStateOf(query.trim()) }
    var refresh by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current

    val typedQuery = query.trim()
    LaunchedEffect(typedQuery) {
        if (typedQuery != settledQuery) {
            if (typedQuery.isNotEmpty()) delay(300)
            settledQuery = typedQuery
        }
    }

    val filter = HistoryFilter(category, period, settledQuery)
    var requestedPage by remember(filter, refresh) { mutableStateOf<HistoryCursor?>(null) }
    var retry by remember(filter, refresh) { mutableIntStateOf(0) }
    var history by remember(filter, refresh) { mutableStateOf(HistoryViewState()) }
    val recentKeys = remember(recentAlerts) { recentAlerts.map { it.rid to it.ts }.toSet() }
    var loadedRecentKeys by remember { mutableStateOf(recentKeys) }
    val hasNewAlerts = !loadedRecentKeys.containsAll(recentKeys)

    LaunchedEffect(filter, refresh, requestedPage, retry) {
        val cursor = requestedPage
        history = history.copy(load = HistoryLoad.LOADING)
        try {
            val page = Repo.db.historyPage(filter, after = cursor)
            history = HistoryViewState(history.alerts + page.alerts, page.nextCursor, HistoryLoad.READY)
            if (cursor == null) loadedRecentKeys = recentKeys
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("DetetorDrones", "Falha ao carregar o histórico de alertas", error)
            history = history.copy(load = HistoryLoad.FAILED)
        }
    }

    LaunchedEffect(filter, refresh) {
        listState.scrollToItem(0)
    }

    val zone = ZoneId.systemDefault()
    val alertDates = remember(history.alerts, zone) { history.alerts.map { it.historyDate(zone) } }
    val filtersActive = category != null || period != HistoryPeriod.ALL || typedQuery.isNotEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize().imePadding(),
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(key = "filters") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Pesquisar alertas") },
                    singleLine = true,
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Limpar pesquisa") } }
                    } else null,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        settledQuery = typedQuery
                        focusManager.clearFocus()
                    }),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryDropdown("Tipo", category, listOf(null) + AlertCategory.entries,
                        { it?.label ?: "Todos" }, { category = it })
                    HistoryDropdown("Período", period, HistoryPeriod.entries, { it.label }, { period = it })
                }
                if (period != HistoryPeriod.ALL) {
                    Text("Este período inclui alertas com hora confirmada.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item(key = "actions") {
            Column(Modifier.padding(bottom = 8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { refresh++ }, enabled = history.load != HistoryLoad.LOADING) {
                        Text(if (hasNewAlerts) "Atualizar · novos alertas" else "Atualizar")
                    }
                    TextButton(onClick = onExportPdf, enabled = !exporting) {
                        Text(if (exporting) "A preparar PDF…" else "Exportar PDF")
                    }
                }
                Text(
                    "O PDF inclui até 5 000 alertas de todo o histórico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
        }
        itemsIndexed(history.alerts, key = { index, alert -> "alert:${alert.rid}:${alert.ts}:$index" }) { index, alert ->
            val date = alertDates[index]
            if (index == 0 || date != alertDates[index - 1]) {
                Text(
                    text = date?.format(historyDateFormat) ?: "Hora por confirmar",
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            AlertRow(alert, onOpen = { onOpenAlert(alert) })
        }
        item(key = "result") {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (history.load) {
                    HistoryLoad.LOADING -> {
                        Text(
                            if (history.alerts.isEmpty()) "A carregar histórico…" else "A carregar mais alertas…",
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                    HistoryLoad.FAILED -> {
                        Text(
                            if (history.alerts.isEmpty()) "Não foi possível carregar o histórico."
                            else "Não foi possível carregar mais alertas.",
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = MaterialTheme.colorScheme.error,
                        )
                        OutlinedButton(onClick = { retry++ }) { Text("Tentar novamente") }
                    }
                    HistoryLoad.READY -> {
                        val next = history.nextCursor
                        if (next != null) {
                            OutlinedButton(onClick = { requestedPage = next }) { Text("Carregar mais alertas") }
                        } else if (history.alerts.isEmpty()) {
                            Text(if (filtersActive) "Nenhum alerta para estes filtros." else "Ainda não há alertas guardados.")
                            if (filtersActive) {
                                TextButton(onClick = {
                                    query = ""
                                    settledQuery = ""
                                    category = null
                                    period = HistoryPeriod.ALL
                                }) { Text("Limpar filtros") }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun Ev.historyDate(zone: ZoneId): LocalDate? {
    if (!timeOk || !ts.isFinite()) return null
    return Instant.ofEpochMilli((ts * 1000).toLong()).atZone(zone).toLocalDate()
}

@Composable
private fun <T> HistoryDropdown(
    label: String,
    current: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("$label · ${optionLabel(current)}")
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                val isSelected = option == current
                DropdownMenuItem(
                    text = { Text(optionLabel(option), fontWeight = if (isSelected) FontWeight.Bold else null) },
                    modifier = Modifier.semantics { selected = isSelected },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
