package com.example.buckme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CsvTest {
    private val time = 1_790_000_000_000L
    private val items = listOf(
        Expense(1, "Tea, \"masala\"", 1250, time, "Food"),
        Expense(2, "=1+1", 5, time, "Other"),
        Expense(3, "'quoted", 100_00, time, "Bills"),
    )

    @Test fun roundTripKeepsEverything() {
        assertEquals(items.map { it.copy(id = 0) }, parseCsv(toCsv(items)))
    }

    @Test fun otherFilesAreRejected() {
        assertNull(parseCsv("hello,world\n1,2"))
    }

    @Test fun badRowsAreSkipped() {
        val csv = "date,name,category,amount\r\nnot a date,x,Food,1\r\n2026-12-01 10:00:00,Bus,Nope,20\r\n"
        assertEquals(listOf("Bus" to "Other"), parseCsv(csv)!!.map { it.name to it.category })
    }

    @Test fun restoreSkipsWhatIsAlreadyThere() {
        val twice = items + items[0]
        assertEquals(emptyList<Expense>(), missingFrom(twice, parseCsv(toCsv(twice))!!))
        assertEquals(1, missingFrom(items, parseCsv(toCsv(twice))!!).size)
    }
}
