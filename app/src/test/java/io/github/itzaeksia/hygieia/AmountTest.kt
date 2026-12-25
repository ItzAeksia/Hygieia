package io.github.itzaeksia.hygieia

import io.github.itzaeksia.hygieia.medicine.Amount
import io.github.itzaeksia.hygieia.medicine.Measure
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountTest {
    @Test
    fun `reads what people type`() {
        val good = mapOf(
            "1" to 1_000L, " 2 " to 2_000L, "0.5" to 500L, ".5" to 500L, "2,5" to 2_500L, "0.125" to 125L, "1/2" to 500L, "1 1/2" to 1_500L,
            "3/4" to 750L, "½" to 500L, "1½" to 1_500L, "2 ¼" to 2_250L, "1." to 1_000L, "10" to 10_000L, "1/8" to 125L,
        )
        for ((text, amount) in good) assertEquals(amount, Amount.read(text), text)
    }

    @Test
    fun `refuses anything it can't be sure of`() {
        for (text in listOf("", " ", "0", "0.0", ".", "-1", "one", "1.2345", "1/3", "1/0", "1/2/3", "1 2", "1 1 1/2", "1,000.5", "5 mg", "1e3", "999999999", "x½"))
            assertNull(Amount.read(text), text)
    }

    @Test
    fun `what it writes, it reads back`() {
        for (amount in (1L..5_000L) + 100_000_000L) assertEquals(amount, Amount.read(Amount.plain(amount)))
    }

    @Test
    fun `says it properly`() {
        assertEquals("1 tablet", Amount.words(1_000, Measure.TABLET))
        assertEquals("½ tablet", Amount.words(500, Measure.TABLET))
        assertEquals("1½ tablets", Amount.words(1_500, Measure.TABLET))
        assertEquals("1.1 tablets", Amount.words(1_100, Measure.TABLET))
        assertEquals("1 gummy", Amount.words(1_000, Measure.GUMMY))
        assertEquals("2 suppositories", Amount.words(2_000, Measure.SUPPOSITORY))
        assertEquals("1½ scoops", Amount.words(1_500, Measure.SCOOP))
        assertEquals("5 g", Amount.words(5_000, Measure.GRAM))
        assertEquals("2 gummies", Amount.words(2_000, Measure.GUMMY))
        assertEquals("2.5 ml", Amount.words(2_500, Measure.ML))
        assertEquals("0.5 ml", Amount.words(500, Measure.ML))
        assertEquals("2 patches", Amount.words(2_000, Measure.PATCH))
        assertEquals("10 units", Amount.words(10_000, Measure.UNIT))
    }
}
