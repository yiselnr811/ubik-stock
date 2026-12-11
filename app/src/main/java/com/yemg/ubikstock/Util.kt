package com.yemg.ubikstock

import java.math.BigDecimal
import java.util.Calendar

fun money(c: Long): String = BigDecimal.valueOf(c, 2).toPlainString() + " CUP"
fun cents(s: String): Long? = runCatching {
    BigDecimal(s.trim().replace(',', '.')).movePointRight(2).longValueExact()
}.getOrNull()?.takeIf { it >= 0 }

/** days: 1 = hoy, 7 = últimos 7 días, 15 = quincena actual, 30 = mes actual */
fun periodStart(days: Int, now: Calendar = Calendar.getInstance()): Long {
    val c = now.clone() as Calendar
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    when (days) {
        7 -> c.add(Calendar.DAY_OF_MONTH, -6)
        15 -> c.set(Calendar.DAY_OF_MONTH, if (c.get(Calendar.DAY_OF_MONTH) <= 15) 1 else 16)
        30 -> c.set(Calendar.DAY_OF_MONTH, 1)
    }
    return c.timeInMillis
}
