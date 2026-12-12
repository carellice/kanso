package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Test

class RemindersTest {
    private val hour = 3_600_000L
    private val now = System.currentTimeMillis()
    private fun event(id: Long, title: String, begin: Long) = AgendaEvent(id, title, begin, begin + hour, false, 0, "", dayKey(begin, false))

    @Test
    fun pendingKeepsOnlyFinishedReminders() {
        val r = Reminders.mark(Reminders(), "Pagare bolletta", true)
        val past = event(1, "Pagare bolletta luce", now - 3 * hour)
        val future = event(2, "Pagare bolletta gas", now + hour)
        val meeting = event(3, "Turno", now - 3 * hour)
        val pending = Reminders.pending(r, listOf(past, future, meeting), { null }, now)
        assertEquals(listOf(past), pending.map { it.second })
    }

    @Test
    fun doneAndSnoozedLeaveUntilDue() {
        val past = event(1, "Chiamare idraulico", now - 3 * hour)
        val key = Reminders.instanceKey(past)
        val base = Reminders(marks = mapOf("chiamare idraulico" to true))
        assertEquals(1, Reminders.pending(base, listOf(past), { null }, now).size)
        assertEquals(0, Reminders.pending(base.copy(done = mapOf(key to now)), listOf(past), { null }, now).size)
        val snoozed = base.copy(snoozed = mapOf(key to past.copy(begin = now + hour, end = now + hour)))
        assertEquals(0, Reminders.pending(snoozed, listOf(past), { null }, now).size)
        assertEquals(1, Reminders.pending(snoozed, listOf(past), { null }, now + 2 * hour).size)
    }

    @Test
    fun promemoriaKindIsReminderByDefault() {
        assertEquals(true, Reminders().isReminder("Qualcosa", EventKind.PROMEMORIA))
        assertEquals(false, Reminders(marks = mapOf("qualcosa" to false)).isReminder("Qualcosa", EventKind.PROMEMORIA))
    }
}
