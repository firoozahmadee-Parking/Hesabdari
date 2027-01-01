package com.firoozahmadee.hesabdari.data

import java.util.Calendar

object JalaliDate {
    private val monthNames = listOf("حمل","ثور","جوزا","سرطان","اسد","سنبله","میزان","عقرب","قوس","جدی","دلو","حوت")

    fun today(): String {
        val c = Calendar.getInstance()
        val (y, m, d) = gregorianToJalali(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        return "%04d/%02d/%02d".format(y, m, d)
    }

    fun display(date: String): String {
        val p = parse(date) ?: return date
        return "%04d/%02d/%02d".format(p.first, p.second, p.third).toPersianDigits()
    }

    fun parse(value: String): Triple<Int, Int, Int>? {
        val s = value.toEnglishDigits().replace('-', '/').replace('.', '/')
        val p = s.split('/')
        if (p.size != 3) return null
        val y = p[0].toIntOrNull() ?: return null
        val m = p[1].toIntOrNull() ?: return null
        val d = p[2].toIntOrNull() ?: return null
        if (y !in 1200..1600 || m !in 1..12 || d !in 1..31) return null
        val g = jalaliToGregorian(y, m, d)
        val back = gregorianToJalali(g.first, g.second, g.third)
        if (back != Triple(y, m, d)) return null
        return Triple(y, m, d)
    }

    fun isValid(value: String) = parse(value) != null

    fun monthName(month: Int) = monthNames.getOrNull(month - 1) ?: ""

    private fun gregorianToJalali(gy0: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val gdm = intArrayOf(0,31,59,90,120,151,181,212,243,273,304,334)
        var jy = if (gy0 <= 1600) 0 else 979
        var gy = gy0 - if (gy0 <= 1600) 621 else 1600
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 - 80 + gd + gdm[gm - 1]
        jy += 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
        val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
        return Triple(jy, jm, jd)
    }

    private fun jalaliToGregorian(jy0: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        var jy = jy0
        var gy = if (jy <= 979) 621 else 1600
        jy -= if (jy <= 979) 0 else 979
        var days = 365 * jy + (jy / 33) * 8 + ((jy % 33 + 3) / 4) + 78 + jd +
            if (jm < 7) (jm - 1) * 31 else (jm - 7) * 30 + 186
        gy += 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            days--
            gy += 100 * (days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val leap = gy % 4 == 0 && (gy % 100 != 0 || gy % 400 == 0)
        val lengths = intArrayOf(0,31,if (leap) 29 else 28,31,30,31,30,31,31,30,31,30,31)
        var gm = 1
        while (gm <= 12 && gd > lengths[gm]) { gd -= lengths[gm]; gm++ }
        return Triple(gy, gm, gd)
    }

    private fun String.toEnglishDigits() = map { ch ->
        when (ch) {
            in '۰'..'۹' -> '0' + (ch - '۰')
            in '٠'..'٩' -> '0' + (ch - '٠')
            else -> ch
        }
    }.joinToString("")

    private fun String.toPersianDigits() = map { ch -> if (ch in '0'..'9') '۰' + (ch - '0') else ch }.joinToString("")
}
