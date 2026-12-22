package app.kanso.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactSearchTest {
    private fun row(number: String, label: String = "Lavoro", id: Long = 1, preferred: Boolean = false) =
        PhoneRow(id, "key$id", "Andrea", ContactPhone(number, label), preferred)

    @Test fun allNumbersAndLabelsSurviveEvenForNamesakes() {
        val rows = (1..15).map { row("333000$it") } + row("055 123", "Studio", 2)
        val contacts = groupedContacts(listOf(2L, 1L), rows, "Andrea")
        assertEquals(listOf(2L, 1L), contacts.map { it.id })
        assertEquals("Studio", contacts.first().phones.single().label)
        assertEquals(15, contacts.last().phones.size)
    }

    @Test fun numberMatchPrecedesDefaultWithoutHidingOtherPhones() {
        val rows = listOf(row("02 123", "Casa", preferred = true), row("+39 333-456", "Cellulare"))
        assertEquals(listOf("Cellulare", "Casa"), groupedContacts(listOf(1L), rows, "333 456").single().phones.map { it.label })
        assertEquals("Casa", groupedContacts(listOf(1L), rows.reversed(), "Andrea").single().phones.first().label)
    }

    @Test fun skipsBlanksAndRepeatedNumbersWithTheSameLabel() {
        val rows = listOf(row(""), row("06 123"), row("06-123"), row("06123", "Segreteria"))
        assertEquals(listOf("Lavoro", "Segreteria"), groupedContacts(listOf(1L), rows, "Andrea").single().phones.map { it.label })
    }
}
