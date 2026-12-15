package ru.electrocalc.app.ui

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Единый формат дат приложения: дд.мм.гггг (диапазоны: дд.мм.гггг – дд.мм.гггг). */
object DateFmt {
    private val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dmy = SimpleDateFormat("dd.MM.yyyy", Locale.US)

    fun todayDmy(): String = dmy.format(Date())
    fun todayIso(): String = iso.format(Date())
    fun dmyFromIso(s: String): String = runCatching { dmy.format(iso.parse(s)!!) }.getOrDefault(s)
    fun dmyFromMillis(ts: Long): String = if (ts <= 0) "—" else dmy.format(Date(ts))

    /** Принимает дд.мм.гггг или гггг-мм-дд → ISO. */
    fun isoFromInput(s: String): String? {
        val t = s.trim()
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(t)) return t
        val m = Regex("^(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})$").find(t) ?: return null
        val (d, mo, y) = m.destructured
        return "$y-${mo.padStart(2, '0')}-${d.padStart(2, '0')}"
    }

    /** Конечная дата диапазона из исходной строки книги (разные форматы) → дд.мм.гггг. */
    fun rangeEndDmy(dateText: String): String? {
        val t = dateText.trim().replace(',', '.').replace('/', '.').replace(' ', '.')
        if (t.isEmpty()) return null
        val parts = t.split('-')
        fun f(d: String, m: String, y: String): String? {
            val di = d.toIntOrNull() ?: return null
            val mi = m.toIntOrNull() ?: return null
            var yi = y.toIntOrNull() ?: return null
            if (yi < 100) yi += 2000
            if (di !in 1..31 || mi !in 1..12) return null
            return "%02d.%02d.%04d".format(di, mi, yi)
        }
        return when (parts.size) {
            2 -> {
                val a = parts[0].split('.'); val b = parts[1].split('.')
                when {
                    a.size == 1 && b.size == 3 -> f(b[0], b[1], b[2])
                    a.size == 2 && b.size == 3 -> f(b[0], b[1], b[2])
                    else -> null
                }
            }
            3 -> {
                val a = parts[0].split('.'); val b = parts[1].split('.'); val c = parts[2].split('.')
                if (a.size == 1 && b.size == 2 && c.size == 2) f(b[0], c[0], c[1]) else null
            }
            else -> null
        }
    }

    fun workDate(dateIso: String, dateText: String): String {
        val start = dmyFromIso(dateIso)
        val end = rangeEndDmy(dateText)
        return if (end != null && end != start) "$start – $end" else start
    }
}