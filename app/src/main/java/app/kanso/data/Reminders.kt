package app.kanso.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Promemoria: impegni da fare, non a cui partecipare. Finita l'ora restano in cima all'agenda, tra i «Da fare»,
 * finché non si segnano fatti o si rimandano. Tutto resta sul telefono: il calendario non si tocca.
 */
data class Reminders(
    /** Titoli segnati a mano: esatti e simili (vedi [EventKinds.similarKey]); true promemoria, false impegno. */
    val marks: Map<String, Boolean> = emptyMap(),
    /** Promemoria fatti, per istanza ([instanceKey]), con l'ora in cui sono stati segnati. */
    val done: Map<String, Long> = emptyMap(),
    /** Promemoria rimandati, per istanza: l'impegno originale con la nuova ora in begin e end. */
    val snoozed: Map<String, AgendaEvent> = emptyMap(),
) {
    /** Segnato a mano, oppure col tipo «Promemoria» se non lo è. */
    fun isReminder(title: String, kind: EventKind?): Boolean =
        marks[EventKinds.key(title)] ?: EventKinds.similarKey(title)?.let { marks[it] } ?: (kind == EventKind.PROMEMORIA)

    companion object {
        /** Da quanti giorni indietro si cercano i promemoria non fatti. */
        const val LOOKBACK_DAYS = 14L
        private const val KEEP_MS = 60L * 86_400_000L

        fun instanceKey(e: AgendaEvent) = "${e.id}-${e.begin}"
        private fun file(c: Context) = File(c.filesDir, "reminders.json")

        @Synchronized
        fun read(c: Context): Reminders = runCatching {
            val o = JSONObject(file(c).readText())
            val marks = o.optJSONObject("marks")?.let { m -> m.keys().asSequence().associateWith { m.getBoolean(it) } }.orEmpty()
            val done = o.optJSONObject("done")?.let { m -> m.keys().asSequence().associateWith { m.getLong(it) } }.orEmpty()
            val snoozed = o.optJSONArray("snoozed")?.let { a ->
                (0 until a.length()).map { a.getJSONObject(it) }.associate { s ->
                    val due = s.getLong("due")
                    s.getString("key") to AgendaEvent(
                        s.getLong("id"), s.getString("title"), due, due, false, s.getInt("color"), s.optString("location"), dayKey(due, false),
                    )
                }
            }.orEmpty()
            Reminders(marks, done, snoozed)
        }.getOrDefault(Reminders())

        @Synchronized
        fun write(c: Context, r: Reminders) {
            val now = System.currentTimeMillis()
            val snoozed = JSONArray()
            r.snoozed.forEach { (key, e) ->
                if (now - e.begin < KEEP_MS) snoozed.put(JSONObject().put("key", key).put("id", e.id).put("title", e.title)
                    .put("due", e.begin).put("color", e.color).put("location", e.location))
            }
            file(c).writeText(JSONObject()
                .put("marks", JSONObject(r.marks))
                .put("done", JSONObject(r.done.filterValues { now - it < KEEP_MS }))
                .put("snoozed", snoozed)
                .toString())
        }

        /** Segna [title] e i simili come promemoria o come impegno; null torna alla scelta automatica. */
        fun mark(r: Reminders, title: String, reminder: Boolean?): Reminders {
            val keys = listOfNotNull(EventKinds.key(title), EventKinds.similarKey(title))
            return r.copy(marks = if (reminder == null) r.marks - keys.toSet() else r.marks + keys.associateWith { reminder })
        }

        /**
         * I promemoria da fare: finiti e non segnati fatti, dal più vecchio. Un rimandato torna qui all'ora nuova,
         * con quell'ora; prima di allora sta nell'agenda al suo nuovo posto.
         */
        fun pending(r: Reminders, recent: List<AgendaEvent>, kindOf: (AgendaEvent) -> EventKind?, now: Long): List<Pair<String, AgendaEvent>> {
            val fromCalendar = recent.filter { e ->
                val key = instanceKey(e)
                key !in r.done && key !in r.snoozed && r.isReminder(e.title, kindOf(e)) &&
                    (if (e.allDay) dayKey(e.end - 1, true) < dayKey(now, false) else e.end <= now)
            }.map { instanceKey(it) to it }
            val snoozedDue = r.snoozed.filter { (key, e) -> key !in r.done && e.begin <= now }.toList()
            return (fromCalendar + snoozedDue).distinctBy { it.first }.sortedBy { it.second.begin }
        }
    }
}
