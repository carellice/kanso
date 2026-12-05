package app.kanso.data

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone
import java.time.LocalDate
import java.time.ZoneId

data class AgendaEvent(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val color: Int,
    val location: String,
    /** Giorno locale dell'evento come yyyyMMdd, per raggrupparli. */
    val day: Int,
)

/** Impegni dei calendari visibili, da inizio giornata ai prossimi [days] giorni. */
suspend fun loadAgenda(context: Context, days: Int = 7): List<AgendaEvent> = withContext(Dispatchers.IO) {
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }
    val from = start.timeInMillis
    val to = start.apply { add(Calendar.DAY_OF_YEAR, days) }.timeInMillis
    val now = System.currentTimeMillis()
    queryInstances(context, from, to)
        // Già finito. Per gli eventi di tutto il giorno conta l'ultimo giorno, letto in UTC.
        .filterNot { if (it.allDay) dayKey(it.end - 1, true) < dayKey(now, false) else it.end < now }
        // Gli eventi di più giorni ancora in corso partono da oggi.
        .map { if (it.day < dayKey(now, false)) it.copy(day = dayKey(now, false)) else it }
        .sortedWith(compareBy({ it.day }, { !it.allDay }, { it.begin }))
        .take(200)
}

/**
 * Impegni dal giorno [from] al giorno [to] (escluso), anche già passati, per le viste settimana, mese e anno.
 * Un impegno di più giorni compare in ognuno dei suoi giorni.
 */
suspend fun loadRange(context: Context, from: LocalDate, to: LocalDate): List<AgendaEvent> = withContext(Dispatchers.IO) {
    val zone = ZoneId.systemDefault()
    val first = key(from); val last = key(to.minusDays(1))
    queryInstances(context, from.atStartOfDay(zone).toInstant().toEpochMilli(), to.atStartOfDay(zone).toInstant().toEpochMilli())
        .flatMap { e ->
            val endDay = if (e.allDay) dayKey(e.end - 1, true) else dayKey(maxOf(e.begin, e.end - 1), false)
            generateSequence(fromKey(e.day)) { it.plusDays(1) }.take(62).map(::key)
                .takeWhile { it <= endDay }.filter { it in first..last }.map { e.copy(day = it) }.toList()
        }
        .sortedWith(compareBy({ it.day }, { !it.allDay }, { it.begin }))
        .take(3000)
}

fun key(d: LocalDate) = d.year * 10000 + d.monthValue * 100 + d.dayOfMonth
fun fromKey(k: Int): LocalDate = LocalDate.of(k / 10000, k / 100 % 100, k % 100)

private fun queryInstances(context: Context, from: Long, to: Long): List<AgendaEvent> {
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        .also { ContentUris.appendId(it, from); ContentUris.appendId(it, to) }.build()
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(
                CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN, CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR,
                CalendarContract.Instances.EVENT_LOCATION,
            ),
            "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val allDay = c.getInt(4) == 1
                    val begin = c.getLong(2); val end = c.getLong(3)
                    add(AgendaEvent(
                        c.getLong(0), c.getString(1).orEmpty().ifBlank { "(senza titolo)" }, begin, end, allDay,
                        c.getInt(5), c.getString(6).orEmpty(), dayKey(begin, allDay),
                    ))
                }
            }
        }.orEmpty()
    }.getOrDefault(emptyList())
}

/** Gli eventi "tutto il giorno" sono salvati in UTC: la data va letta in UTC, non nel fuso locale. */
fun dayKey(time: Long, utc: Boolean): Int {
    val c = if (utc) Calendar.getInstance(TimeZone.getTimeZone("UTC")) else Calendar.getInstance()
    c.timeInMillis = time
    return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
}

fun eventUri(id: Long) = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)

/** Chiede subito ai calendari dei vari account di sincronizzarsi col server, senza aspettare il loro turno. */
suspend fun requestCalendarSync(context: Context) = withContext(Dispatchers.IO) {
    runCatching {
        val accounts = context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.ACCOUNT_TYPE),
            null, null, null,
        )?.use { c -> buildSet { while (c.moveToNext()) add(android.accounts.Account(c.getString(0), c.getString(1))) } }.orEmpty()
        val extras = android.os.Bundle().apply {
            putBoolean(android.content.ContentResolver.SYNC_EXTRAS_MANUAL, true)
            putBoolean(android.content.ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
        }
        accounts.forEach { android.content.ContentResolver.requestSync(it, CalendarContract.AUTHORITY, extras) }
    }
}
