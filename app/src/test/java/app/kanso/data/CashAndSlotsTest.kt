package app.kanso.data

import org.junit.Assert.*
import org.junit.Test

class CashAndSlotsTest {
    @Test fun amountsAreExactAndHidingRetainsQuantities() {
        val pieces = mapOf(1 to "9", 2 to "3", 50 to "1", 2000 to "4", 50000 to "2")
        assertEquals(108065L, cashTotal(pieces, emptySet()))
        assertEquals(8065L, cashTotal(pieces, setOf(50000)))
        assertEquals(108065L, cashTotal(pieces, emptySet()))
        assertEquals(49999950000L, subtotal(50000, "999999"))
        assertEquals(15, euroCuts.distinct().size)
        assertEquals(0L, cashTotal(emptyMap(), emptySet()))
        assertFalse(validPieces("-1"))
        assertFalse(validPieces("1,2"))
        assertFalse(validPieces("1234567"))
        assertTrue(validPieces(""))
    }

    @Test fun localReplacementDoesNotRewriteSyncedChoices() {
        val phone = "com.sec.android.app.popupcalculator"
        val tablet = "com.google.android.calculator"
        val selected = listOf(phone)
        val defaults = listOf(Builtin.CALCULATOR.id)
        assertEquals(Slot.CALCULATOR, packageRole(phone))
        assertEquals(Slot.CALCULATOR, packageRole(tablet))
        assertEquals(listOf(tablet), resolveSlot(selected, defaults, setOf(tablet), tablet))
        assertEquals(selected, resolveSlot(selected, defaults, setOf(phone, tablet), tablet))
        assertEquals(defaults, resolveSlot(selected, defaults, emptySet(), null))
        assertEquals(defaults, resolveSlot(defaults, defaults, setOf(tablet), tablet))
        assertEquals(emptyList<String>(), resolveSlot(emptyList(), defaults, setOf(tablet), tablet))
        assertEquals(listOf("local"), resolveSlot(selected + "local", defaults, setOf("local"), tablet))
        assertEquals(listOf(phone), selected)
    }
}
