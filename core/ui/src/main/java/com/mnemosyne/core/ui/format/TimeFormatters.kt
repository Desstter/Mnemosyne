package com.mnemosyne.core.ui.format

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val spanish = Locale("es")
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", spanish)
private val dayFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM", spanish)
private val fullDayFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", spanish)

fun formatTimeOfDay(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(timeFormatter)

fun formatDayHeader(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return when (date) {
        today -> "Hoy"
        today.minusDays(1) -> "Ayer"
        else -> if (date.year == today.year) date.format(dayFormatter) else date.format(fullDayFormatter)
    }
}

fun localDateOf(epochMillis: Long): LocalDate =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

fun formatRelative(epochMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
    val deltaMinutes = (nowMillis - epochMillis) / 60_000
    return when {
        deltaMinutes < 1 -> "ahora"
        deltaMinutes < 60 -> "hace $deltaMinutes min"
        deltaMinutes < 60 * 24 -> "hace ${deltaMinutes / 60} h"
        else -> formatDayHeader(epochMillis, nowMillis)
    }
}

fun formatDurationMinutes(minutes: Long): String =
    if (minutes >= 60) {
        val hours = minutes / 60
        val rest = minutes % 60
        if (rest == 0L) "$hours h" else "$hours h $rest min"
    } else {
        "$minutes min"
    }
