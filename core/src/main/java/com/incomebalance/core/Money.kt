package com.incomebalance.core

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

object Money {
    fun format(amount: Double): String = "Rs. " + NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(amount)

    fun plain(amount: Double): String = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(amount)
}

object DateLabels {
    private val months = listOf("ජනවාරි", "පෙබරවාරි", "මාර්තු", "අප්‍රේල්", "මැයි", "ජූනි", "ජූලි", "අගෝස්තු", "සැප්තැම්බර්", "ඔක්තෝබර්", "නොවැම්බර්", "දෙසැම්බර්")

    fun today(): String = LocalDate.now().toString()

    fun monthKey(date: String): String = if (date.length >= 7) date.take(7) else LocalDate.now().toString().take(7)

    fun monthLabel(monthKey: String): String {
        return try {
            val parts = monthKey.split("-")
            val month = parts[1].toInt()
            val year = parts[0]
            "${months[month - 1]} $year"
        } catch (_: Exception) { monthKey }
    }

    fun shortDate(date: String): String {
        return try {
            val d = LocalDate.parse(date)
            "${d.dayOfMonth} ${months[d.monthValue - 1].take(3)}"
        } catch (_: Exception) { date }
    }

    fun time(timestamp: Long): String {
        val dt = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
        return String.format(Locale.US, "%02d:%02d", dt.hour, dt.minute)
    }

    fun isoDate(timestamp: Long): String =
        if (timestamp <= 0L) today()
        else Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    fun date(timestamp: Long): String {
        val dt = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        return "${dt.dayOfMonth} ${months[dt.monthValue - 1]}"
    }
}
