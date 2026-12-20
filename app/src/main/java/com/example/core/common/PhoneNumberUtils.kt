package com.example.core.common

import android.telephony.PhoneNumberUtils as AndroidPhoneNumberUtils

data class CountryCode(
    val name: String,
    val iso: String,
    val dialCode: String,
    val flag: String
)

object PhoneNumberHelper {

    val commonCountryCodes = listOf(
        CountryCode("United States / Canada", "US", "+1", "US"),
        CountryCode("United Kingdom", "GB", "+44", "GB"),
        CountryCode("Bangladesh", "BD", "+880", "BD"),
        CountryCode("India", "IN", "+91", "IN"),
        CountryCode("Pakistan", "PK", "+92", "PK"),
        CountryCode("Germany", "DE", "+49", "DE"),
        CountryCode("France", "FR", "+33", "FR"),
        CountryCode("Australia", "AU", "+61", "AU"),
        CountryCode("United Arab Emirates", "AE", "+971", "AE"),
        CountryCode("Saudi Arabia", "SA", "+966", "SA"),
        CountryCode("Singapore", "SG", "+65", "SG"),
        CountryCode("Malaysia", "MY", "+60", "MY"),
        CountryCode("Japan", "JP", "+81", "JP"),
        CountryCode("Turkey", "TR", "+90", "TR"),
        CountryCode("Italy", "IT", "+39", "IT"),
        CountryCode("Spain", "ES", "+34", "ES"),
        CountryCode("Netherlands", "NL", "+31", "NL"),
        CountryCode("Brazil", "BR", "+55", "BR")
    )

    private val t9Map = mapOf(
        'A' to '2', 'B' to '2', 'C' to '2',
        'D' to '3', 'E' to '3', 'F' to '3',
        'G' to '4', 'H' to '4', 'I' to '4',
        'J' to '5', 'K' to '5', 'L' to '5',
        'M' to '6', 'N' to '6', 'O' to '6',
        'P' to '7', 'Q' to '7', 'R' to '7', 'S' to '7',
        'T' to '8', 'U' to '8', 'V' to '8',
        'W' to '9', 'X' to '9', 'Y' to '9', 'Z' to '9'
    )

    fun toT9Digits(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text.uppercase()) {
            val mapped = t9Map[ch]
            if (mapped != null) sb.append(mapped)
            else if (ch.isDigit() || ch == '*' || ch == '#') sb.append(ch)
        }
        return sb.toString()
    }

    fun matchesT9(name: String, number: String, query: String): Boolean {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return false
        val strippedQuery = cleanQuery.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        val strippedNumber = normalize(number)
        if (strippedQuery.isNotEmpty() && strippedNumber.contains(strippedQuery)) return true
        if (name.contains(cleanQuery, ignoreCase = true)) return true
        if (strippedQuery.all { it.isDigit() }) {
            val nameDigits = toT9Digits(name)
            if (nameDigits.contains(strippedQuery)) return true
            // Also check word initials/starts
            val words = name.split(' ', '-', '_').filter { it.isNotBlank() }
            if (words.any { toT9Digits(it).startsWith(strippedQuery) }) return true
        }
        return false
    }

    fun normalize(raw: String): String {
        if (raw.contains("@")) return raw.trim()
        val trimmed = raw.trim()
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() || it == '*' || it == '#' }
        return if (hasPlus) "+$digits" else digits
    }

    fun formatDisplay(raw: String): String {
        if (raw.isBlank() || raw.contains("@") || raw.contains("*")) return raw
        val normalized = normalize(raw)
        if (normalized.length < 4) return normalized
        return runCatching {
            AndroidPhoneNumberUtils.formatNumber(normalized, "US") ?: normalized
        }.getOrDefault(normalized)
    }

    fun applyInternationalPrefix(number: String, prefix: String): String {
        val clean = number.trim()
        if (clean.startsWith("00") && prefix.isNotBlank()) {
            return prefix + clean.removePrefix("00")
        }
        return clean
    }

    fun isEmergencyNumber(number: String): Boolean {
        val digits = number.filter { it.isDigit() }
        if (digits in setOf("911", "112", "999", "000", "100", "101", "102", "108", "110", "119")) {
            return true
        }
        return runCatching {
            @Suppress("DEPRECATION")
            AndroidPhoneNumberUtils.isEmergencyNumber(digits)
        }.getOrDefault(false)
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val hours = s / 3600
        val mins = (s % 3600) / 60
        val secs = s % 60
        return if (hours > 0) {
            String.format("%02d:%02d:%02d", hours, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    fun formatCurrency(amount: Double, currencyCode: String): String {
        val code = currencyCode.uppercase().trim().ifBlank { "USD" }
        return runCatching {
            val fmt = java.text.NumberFormat.getCurrencyInstance()
            fmt.currency = java.util.Currency.getInstance(code)
            fmt.format(amount)
        }.getOrElse {
            String.format("%.2f %s", amount, code)
        }
    }
}
