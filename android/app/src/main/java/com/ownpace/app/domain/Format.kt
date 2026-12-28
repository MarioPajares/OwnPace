package com.ownpace.app.domain

import java.util.Locale
import kotlin.math.roundToInt

/** Dates and numbers in the app's language. */
val appLocale: Locale get() = if (Locale.getDefault().language == "es") Locale("es", "ES") else Locale.US

/** 10700 -> "10.7"; 7000 -> "7". */
fun km(meters: Int): String = String.format(appLocale, "%.1f", meters / 1000.0).removeSuffix(",0").removeSuffix(".0")

/** Two decimals, for short laps: 400 -> "0.40". */
fun km2(meters: Int): String = String.format(appLocale, "%.2f", meters / 1000.0)

/** 275 -> "4:35"; 3725 -> "1:02:05". */
fun clock(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds % 3600 / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, s) else "%d:%02d".format(Locale.ROOT, m, s)
}

/** Accepts "m:ss" or "h:mm:ss". Returns null when it is not a valid time. */
fun parseClock(text: String): Int? {
    val parts = text.trim().split(":")
    if (parts.size !in 2..3) return null
    val numbers = parts.map { p -> p.takeIf { it.length in 1..3 && it.all(Char::isDigit) }?.toInt() ?: return null }
    if (numbers.drop(1).any { it > 59 }) return null
    return numbers.fold(0) { total, n -> total * 60 + n }.takeIf { it > 0 }
}

/** Puts the colons into typed digits: "5000" is "50:00" and "14500" is "1:45:00". */
fun clockFromDigits(digits: String): String = when {
    digits.length <= 2 -> digits
    digits.length <= 4 -> digits.dropLast(2) + ":" + digits.takeLast(2)
    else -> digits.dropLast(4) + ":" + digits.dropLast(2).takeLast(2) + ":" + digits.takeLast(2)
}

/** Accepts a comma or a dot as decimal separator. Returns metres. */
fun parseKm(text: String): Int? =
    text.trim().replace(',', '.').toDoubleOrNull()
        ?.takeIf { it > 0 && it <= 500 }
        ?.let { (it * 1000).roundToInt() }

fun paceOf(meters: Int, seconds: Int): Int = (seconds * 1000.0 / meters).roundToInt()
