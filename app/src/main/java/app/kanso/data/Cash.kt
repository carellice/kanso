package app.kanso.data

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

internal val euroCuts = listOf(1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000, 50000)
internal fun euroAmount(cents: Long): String =
    NumberFormat.getCurrencyInstance(Locale.ITALY).format(BigDecimal.valueOf(cents, 2))

internal fun cutLabel(cents: Int) = if (cents < 100) "$cents cent" else "${cents / 100} €"
internal fun validPieces(input: String) = input.length <= 6 && input.all { it in '0'..'9' }
internal fun subtotal(cut: Int, pieces: String) = cut.toLong() * (pieces.toIntOrNull() ?: 0)
internal fun cashTotal(counts: Map<Int, String>, hidden: Set<Int>) =
    euroCuts.filterNot { it in hidden }.sumOf { subtotal(it, counts[it].orEmpty()) }
