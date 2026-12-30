package com.example.util

import java.util.Calendar
import java.util.Locale

/**
 * Zero-dependency Gregorian to Solar Hijri (Jalali / Shamsi) calendar converter.
 */
object JalaliDateUtil {

    data class JalaliDate(val year: Int, val month: Int, val day: Int)

    fun toJalali(year: Int, month1Based: Int, day: Int): JalaliDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (month1Based > 2) year + 1 else year
        var days = 355666 + (365 * year) +
            ((gy2 + 3) / 4) -
            ((gy2 + 99) / 100) +
            ((gy2 + 399) / 400) +
            day +
            gdm[month1Based - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }

    fun formatJalaliDate(timestampMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val j = toJalali(
            year = cal.get(Calendar.YEAR),
            month1Based = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
        return String.format(Locale.US, "%04d/%02d/%02d", j.year, j.month, j.day)
    }

    fun formatJalaliDateTime(timestampMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = timestampMillis }
        val j = toJalali(
            year = cal.get(Calendar.YEAR),
            month1Based = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
        )
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return String.format(Locale.US, "%04d/%02d/%02d %02d:%02d", j.year, j.month, j.day, hour, minute)
    }
}
