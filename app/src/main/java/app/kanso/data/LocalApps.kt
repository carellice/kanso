package app.kanso.data

/** Stable roles for shortcuts outside Classic mode. Never guess a role from a third-party label. */
internal fun packageRole(pkg: String): Slot? = when (pkg.substringAfterLast('.').lowercase()) {
    "calculator", "calculator2", "popupcalculator", "calculator3", "calculatorapp",
    "calculatrice", "calc", "opluscalculator", "coloroscalculator" -> Slot.CALCULATOR
    "deskclock", "clock", "clockpackage", "alarmclock" -> Slot.ALARM
    "gallery", "gallery3d", "photos", "gallerynext" -> Slot.GALLERY
    "calendar", "calendar2" -> Slot.CALENDAR
    "camera", "camera2", "googlecamera", "opcamera" -> Slot.CAMERA
    "contacts", "dialer", "incallui" -> if (pkg.endsWith(".dialer")) Slot.PHONE else null
    "messaging", "mms" -> Slot.MESSAGES
    "browser", "chrome", "sbrowser" -> Slot.BROWSER
    "email", "gm" -> Slot.MAIL
    "music", "musicplayer" -> Slot.MUSIC
    "maps" -> Slot.MAPS
    "notes", "notepad" -> Slot.NOTES
    else -> null
}

/** Resolve at display time only. An intentionally empty slot stays empty. */
internal fun resolveSlot(
    configured: List<String>?, defaults: List<String>, installed: Set<String>, local: String?,
): List<String> {
    if (configured == null) return defaults
    if (configured.isEmpty()) return emptyList()
    val present = configured.filter { it in installed || Builtin.of(it) != null }.distinct()
    if (present.isNotEmpty()) return present
    return local?.let { listOf(it) } ?: defaults
}

internal fun visibleApps(installed: List<AppEntry>, hidden: Set<String>) =
    if (hidden.isEmpty()) installed else installed.filterNot { it.pkg in hidden }

/** Preserve hidden shortcuts when a different tile is moved or removed. */
internal fun keepHidden(previous: List<String>, edited: List<String>, hidden: Set<String>): List<String> {
    if (hidden.isEmpty()) return edited
    val result = edited.toMutableList()
    previous.forEachIndexed { index, pkg ->
        if (pkg in hidden && pkg !in result) result.add(index.coerceAtMost(result.size), pkg)
    }
    return result
}
