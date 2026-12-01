package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TanzaniaFormatters {
    const val DEFAULT_TIMEZONE = "Africa/Dar_es_Salaam"

    private val tzsFormat: NumberFormat
        get() = NumberFormat.getCurrencyInstance(Locale("en", "TZ")).apply {
            currency = Currency.getInstance("TZS")
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        }

    fun formatTzs(amount: Double?): String {
        if (amount == null || amount.isNaN()) return "--"
        return try {
            tzsFormat.format(amount)
        } catch (_: Exception) {
            "TZS ${String.format(Locale.US, "%,.0f", amount)}"
        }
    }

    fun formatPercent(value: Double?): String {
        if (value == null || value.isNaN()) return "--"
        return String.format(Locale.US, "%.1f%%", value)
    }

    fun formatServerTimestamp(rawTimestamp: String?, timeZoneId: String = DEFAULT_TIMEZONE): String {
        if (rawTimestamp.isNullOrBlank()) return "--"
        val tz = resolveTimeZone(timeZoneId)
        val parsed = parseIsoDate(rawTimestamp) ?: return rawTimestamp
        val output = SimpleDateFormat("dd MMM yyyy, HH:mm 'EAT'", Locale.US).apply {
            timeZone = tz
        }
        return output.format(parsed)
    }

    fun formatTimeOnly(rawTimestamp: String?, timeZoneId: String = DEFAULT_TIMEZONE): String {
        if (rawTimestamp.isNullOrBlank()) return "--"
        val tz = resolveTimeZone(timeZoneId)
        val parsed = parseIsoDate(rawTimestamp) ?: return rawTimestamp
        val output = SimpleDateFormat("HH:mm", Locale.US).apply {
            timeZone = tz
        }
        return output.format(parsed)
    }

    /**
     * Shifts a server businessDate ("yyyy-MM-dd") by deltaDays in the property's time zone.
     * Never uses device wall-clock midnight when server businessDate is provided.
     */
    fun shiftBusinessDate(businessDate: String?, deltaDays: Int, timeZoneId: String = DEFAULT_TIMEZONE): String? {
        if (businessDate.isNullOrBlank()) return null
        val tz = resolveTimeZone(timeZoneId)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val date = runCatching { fmt.parse(businessDate.take(10)) }.getOrNull() ?: return null
        val cal = Calendar.getInstance(tz, Locale.US).apply {
            time = date
            add(Calendar.DAY_OF_MONTH, deltaDays)
        }
        return fmt.format(cal.time)
    }

    fun monthStartForBusinessDate(businessDate: String?, timeZoneId: String = DEFAULT_TIMEZONE): String? {
        if (businessDate.isNullOrBlank()) return null
        val tz = resolveTimeZone(timeZoneId)
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
        val date = runCatching { fmt.parse(businessDate.take(10)) }.getOrNull() ?: return null
        val cal = Calendar.getInstance(tz, Locale.US).apply {
            time = date
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return fmt.format(cal.time)
    }

    fun resolveTimeZone(timeZoneId: String?): TimeZone {
        val id = timeZoneId?.takeIf { it.isNotBlank() } ?: DEFAULT_TIMEZONE
        return TimeZone.getTimeZone(id)
    }

    private fun parseIsoDate(raw: String): Date? {
        raw.toLongOrNull()?.let { millis ->
            return Date(if (millis < 10_000_000_000L) millis * 1000L else millis)
        }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) {
                    fmt.timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = fmt.parse(raw)
                if (date != null) return date
            } catch (_: Exception) {
                // try next
            }
        }
        return null
    }
}
