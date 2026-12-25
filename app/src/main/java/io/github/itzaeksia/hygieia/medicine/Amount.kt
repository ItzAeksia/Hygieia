package io.github.itzaeksia.hygieia.medicine

/**
 * How much of a medicine, counted in thousandths so there's never a rounding mistake. Half a tablet is 500.
 */
object Amount {
    const val ONE = 1_000L

    /** Far above any real dose, and low enough that sums can't overflow. */
    private const val MOST = 100_000 * ONE
    private val fractions = mapOf('½' to 500L, '¼' to 250L, '¾' to 750L)

    /** Reads "1", "0.5", "2,5", "1/2", "1 1/2" and "1½". Null if it isn't an amount, or has more than three decimals. */
    fun read(text: String): Long? {
        val tidy = text.trim().replace(',', '.')
        if (tidy.isEmpty()) return null
        val sign = fractions[tidy.last()]
        val value = when {
            sign != null -> (if (tidy.length == 1) 0 else whole(tidy.dropLast(1)) ?: return null) + sign
            '/' in tidy -> {
                val parts = tidy.split(Regex("\\s+"))
                val (top, bottom) = parts.last().split('/').takeIf { it.size == 2 }?.map { it.toLongOrNull() ?: return null } ?: return null
                // Only fractions that come out exactly. A third can't be measured or stored.
                if (top !in 1..1_000 || bottom !in 1..1_000 || top * ONE % bottom != 0L) return null
                val whole = if (parts.size == 1) 0 else if (parts.size == 2) whole(parts[0]) ?: return null else return null
                whole + top * ONE / bottom
            }
            else -> decimal(tidy) ?: return null
        }
        return value.takeIf { it in 1..MOST }
    }

    private fun whole(text: String): Long? = text.trim().takeIf { it.length in 1..6 && it.all(Char::isDigit) }?.let { it.toLong() * ONE }

    private fun decimal(text: String): Long? {
        val match = Regex("(\\d{0,6})(?:\\.(\\d{0,3}))?").matchEntire(text) ?: return null
        val (before, after) = match.destructured
        if (before.isEmpty() && after.isEmpty()) return null
        return (before.ifEmpty { "0" }).toLong() * ONE + after.padEnd(3, '0').toLong()
    }

    /** "2", "2.5" or "0.125". This is also what [read] takes back. */
    fun plain(amount: Long): String {
        val part = amount % ONE
        return "${amount / ONE}" + if (part == 0L) "" else "." + "$part".padStart(3, '0').trimEnd('0')
    }

    /** Things that get cut read better as "1½", and things that are measured as "1.5". */
    fun words(amount: Long, unit: Measure): String {
        val sign = if (unit.cut) fractions.entries.firstOrNull { it.value == amount % ONE }?.key else null
        val number = if (sign == null) plain(amount) else (if (amount >= ONE) "${amount / ONE}" else "") + sign
        return "$number ${if (amount <= ONE) unit.one else unit.many}"
    }
}

/** What an amount counts. [cut] ones are shown in halves and quarters. */
enum class Measure(val one: String, val many: String = one + "s", val cut: Boolean = false) {
    TABLET("tablet", cut = true),
    CAPSULE("capsule"),
    GUMMY("gummy", "gummies", cut = true),
    ML("ml", "ml"),
    PUFF("puff"),
    INJECTION("injection"),
    UNIT("unit"),
    PATCH("patch", "patches", cut = true),
    DROP("drop"),
    APPLICATION("application"),
    SACHET("sachet"),
    SCOOP("scoop", cut = true),
    GRAM("g", "g"),
    SPRAY("spray"),
    LOZENGE("lozenge"),
    SUPPOSITORY("suppository", "suppositories"),
    DOSE("dose"),
}

enum class Form(val label: String, val units: List<Measure>) {
    TABLET("Tablet", listOf(Measure.TABLET)),
    CAPSULE("Capsule", listOf(Measure.CAPSULE)),
    GUMMY("Gummy", listOf(Measure.GUMMY)),
    LIQUID("Liquid", listOf(Measure.ML, Measure.SACHET, Measure.DOSE)),
    POWDER("Powder", listOf(Measure.SCOOP, Measure.SACHET, Measure.GRAM)),
    INHALER("Inhaler", listOf(Measure.PUFF)),
    INJECTION("Injection", listOf(Measure.INJECTION, Measure.UNIT, Measure.ML)),
    SPRAY("Spray", listOf(Measure.SPRAY)),
    PATCH("Patch", listOf(Measure.PATCH)),
    DROPS("Drops", listOf(Measure.DROP)),
    CREAM("Cream", listOf(Measure.APPLICATION)),
    LOZENGE("Lozenge", listOf(Measure.LOZENGE)),
    SUPPOSITORY("Suppository", listOf(Measure.SUPPOSITORY)),
    OTHER("Other", listOf(Measure.DOSE, Measure.SACHET, Measure.PUFF, Measure.ML)),
}
