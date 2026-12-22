package com.noir.launcher

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Prochain rendez-vous (dans les 24 h) affiché sous l'heure. */
data class NextEvent(val ongoing: Boolean, val timeText: String, val title: String)

fun hasCalendarPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

/** Lit le calendrier du téléphone (celui de Google Agenda) ; renvoie null sans permission ou sans rendez-vous. */
fun loadNextEvent(context: Context): NextEvent? {
    if (!hasCalendarPermission(context)) return null
    val now = System.currentTimeMillis()
    val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
    ContentUris.appendId(builder, now)
    ContentUris.appendId(builder, now + 24L * 3_600_000L)
    return runCatching {
        var found: NextEvent? = null
        val cursor = context.contentResolver.query(
            builder.build(),
            arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
            ),
            null,
            null,
            CalendarContract.Instances.BEGIN + " ASC",
        )
        cursor?.use { c ->
            while (found == null && c.moveToNext()) {
                val title = c.getString(0)?.trim().orEmpty()
                val begin = c.getLong(1)
                val end = c.getLong(2)
                val allDay = c.getInt(3) == 1
                if (allDay || end <= now || title.isEmpty()) continue
                val start = Instant.ofEpochMilli(begin).atZone(ZoneId.systemDefault())
                val hm = if (start.minute == 0) "${start.hour} h" else "${start.hour} h ${"%02d".format(start.minute)}"
                val text = if (start.toLocalDate() == LocalDate.now()) hm else "demain $hm"
                found = NextEvent(ongoing = begin <= now, timeText = text, title = title)
            }
        }
        found
    }.getOrNull()
}
