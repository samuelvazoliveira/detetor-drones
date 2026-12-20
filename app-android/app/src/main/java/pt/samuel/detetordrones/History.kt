package pt.samuel.detetordrones

import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

enum class AlertCategory(val label: String) {
    REMOTE_ID("Remote ID"),
    WIFI("Wi-Fi"),
    RADIO("Rádio"),
}

fun Ev.alertCategory(): AlertCategory = when {
    isWifiHint -> AlertCategory.WIFI
    isRf -> AlertCategory.RADIO
    else -> AlertCategory.REMOTE_ID
}

enum class HistoryPeriod(val label: String, private val days: Long?) {
    TODAY("Hoje", 1),
    LAST_7_DAYS("7 dias", 7),
    LAST_30_DAYS("30 dias", 30),
    ALL("Todo o histórico", null);

    internal fun window(): HistoryWindow? = days?.let {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        HistoryWindow(
            start = today.minusDays(it - 1).atStartOfDay(zone).toEpochSecond().toDouble(),
            end = today.plusDays(1).atStartOfDay(zone).toEpochSecond().toDouble(),
        )
    }
}

data class HistoryFilter(
    val category: AlertCategory? = null,
    val period: HistoryPeriod = HistoryPeriod.ALL,
    val query: String = "",
)

internal data class HistoryWindow(val start: Double, val end: Double)

class HistoryCursor internal constructor(
    internal val timestamp: Double,
    internal val id: Long,
    internal val window: HistoryWindow?,
)

data class HistoryPage(val alerts: List<Ev>, val nextCursor: HistoryCursor?)

private val diacriticsAndHyphens = Regex("[\\p{M}\\p{Pd}]+")
private val spaces = Regex("\\s+")

private fun searchText(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(diacriticsAndHyphens, "")
    .lowercase(Locale.ROOT)

/** Start without a cursor when changing filters. Date filters use the local calendar and confirmed timestamps. */
suspend fun EventDb.historyPage(
    filter: HistoryFilter = HistoryFilter(),
    after: HistoryCursor? = null,
    pageSize: Int = 40,
): HistoryPage = withContext(Dispatchers.IO) {
    val limit = pageSize.coerceIn(1, 200)
    val window = if (after == null) filter.period.window() else after.window
    val words = searchText(filter.query).trim().split(spaces).filter(String::isNotEmpty)
    val matches = mutableListOf<Ev>()
    var before = after

    val batchSize = 160

    while (true) {
        ensureActive()
        val batch = alertBatch(window, before, batchSize)
        for (alert in batch) {
            val category = alert.alertCategory()
            if (filter.category != null && filter.category != category) continue
            if (words.isNotEmpty()) {
                val labels = searchText("${alert.title} ${category.label} ${alert.droneId.orEmpty()} ${alert.rid}")
                if (!words.all(labels::contains)) continue
            }
            if (matches.size == limit) {
                val last = matches.last()
                return@withContext HistoryPage(matches, HistoryCursor(last.ts, last.rid, window))
            }
            matches += alert
        }
        if (batch.size < batchSize) break
        val last = batch.last()
        before = HistoryCursor(last.ts, last.rid, window)
    }

    HistoryPage(matches, null)
}
