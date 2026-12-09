package app.kanso.data

import android.content.Context
import android.provider.ContactsContract
import java.time.LocalDate
import java.time.MonthDay

/** Un compleanno di oggi, dai contatti del telefono; [age] solo se il contatto ha anche l'anno di nascita. */
data class Birthday(val contactId: Long, val lookupKey: String, val name: String, val age: Int?)

/** La data di un compleanno com'è salvata nei contatti: "1990-05-12", "--05-12" (senza anno) o "19900512". */
fun parseBirthday(raw: String): Pair<MonthDay, Int?>? {
    val s = raw.trim()
    return runCatching {
        when {
            s.startsWith("--") -> MonthDay.of(s.substring(2, 4).toInt(), s.substring(5, 7).toInt()) to null
            s.length >= 10 && s[4] == '-' -> MonthDay.of(s.substring(5, 7).toInt(), s.substring(8, 10).toInt()) to s.substring(0, 4).toInt()
            s.length == 8 && s.all { it.isDigit() } -> MonthDay.of(s.substring(4, 6).toInt(), s.substring(6, 8).toInt()) to s.substring(0, 4).toInt()
            else -> null
        }
    }.getOrNull()
}

/** Se [day] cade il giorno del compleanno; chi è nato il 29 febbraio, negli anni non bisestili festeggia il 28. */
fun isBirthday(day: LocalDate, birthday: MonthDay): Boolean =
    MonthDay.from(day) == birthday || (birthday == MonthDay.of(2, 29) && !day.isLeapYear && MonthDay.from(day) == MonthDay.of(2, 28))

/** Se il titolo di un impegno è un compleanno, come quelli del calendario dei compleanni ("Compleanno di Anna", "Anna's birthday"). */
fun isBirthdayTitle(title: String): Boolean = Regex("complean|birthday|onomastic", RegexOption.IGNORE_CASE).containsMatchIn(title)

/** I compleanni di [today] nei contatti (serve il permesso dei contatti), senza doppioni. */
fun birthdaysOn(context: Context, today: LocalDate): List<Birthday> {
    val e = ContactsContract.CommonDataKinds.Event.START_DATE
    val found = linkedMapOf<Long, Birthday>()
    runCatching {
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.CONTACT_ID, ContactsContract.Data.LOOKUP_KEY, ContactsContract.Data.DISPLAY_NAME, e),
            "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
            arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val (day, year) = parseBirthday(c.getString(3) ?: continue) ?: continue
                if (!isBirthday(today, day)) continue
                val id = c.getLong(0)
                found[id] = Birthday(id, c.getString(1) ?: "", c.getString(2) ?: continue, year?.let { today.year - it }?.takeIf { it in 1..130 })
            }
        }
    }
    return found.values.sortedBy { it.name }
}
