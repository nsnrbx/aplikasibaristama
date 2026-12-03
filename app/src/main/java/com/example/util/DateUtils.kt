package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateUtils {
    private val indoFormatter get() = SimpleDateFormat("dd-MM-yyyy", Locale.US)

    fun todayDdMmYyyy(): String = indoFormatter.format(Date())

    fun parseParts(raw: String): Triple<Int, Int, Int>? {
        val clean = raw.trim().replace("/", "-")
        val parts = clean.split("-")
        if (parts.size != 3) return null
        val p0 = parts[0].toIntOrNull() ?: return null
        val p1 = parts[1].toIntOrNull() ?: return null
        val p2 = parts[2].toIntOrNull() ?: return null
        return when {
            parts[0].length == 4 && p1 in 1..12 && p2 in 1..31 -> Triple(p0, p1, p2) // YYYY-MM-DD
            parts[2].length == 4 && p1 in 1..12 && p0 in 1..31 -> Triple(p2, p1, p0) // DD-MM-YYYY
            else -> null
        }
    }

    fun formatDdMmYyyy(raw: String): String {
        val parsed = parseParts(raw) ?: return raw.trim()
        val (y, m, d) = parsed
        return String.format(Locale.US, "%02d-%02d-%04d", d, m, y)
    }

    fun toSortableKey(raw: String): String {
        val parsed = parseParts(raw) ?: return raw.trim()
        val (y, m, d) = parsed
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun extractYear(raw: String): String {
        val parsed = parseParts(raw)
        if (parsed != null) return parsed.first.toString()
        val match = Regex("\\b(19|20)\\d{2}\\b").find(raw)
        return match?.value.orEmpty()
    }

    fun extractMonthInt(raw: String): Int = parseParts(raw)?.second ?: 0

    fun extractDayOfMonth(raw: String): String {
        val parsed = parseParts(raw) ?: return raw.take(2)
        return String.format(Locale.US, "%02d", parsed.third)
    }

    fun extractMonthLabel(raw: String): String {
        val parsed = parseParts(raw) ?: return raw.take(7)
        val (_, m, y) = parsed
        return String.format(Locale.US, "%02d/%04d", m, y)
    }

    fun currentMonthYearPairs(): Pair<Int, Int> {
        val parsed = parseParts(todayDdMmYyyy()) ?: return 2026 to 12
        return parsed.first to parsed.second
    }

    fun isSameOrPrevMonth(raw: String): Boolean {
        val parsed = parseParts(raw) ?: return false
        val (curY, curM) = currentMonthYearPairs()
        val (y, m, _) = parsed
        val curTotal = curY * 12 + curM
        val total = y * 12 + m
        return total in (curTotal - 1)..curTotal
    }
}
