package com.pocketbox.core.data.repository

import com.pocketbox.core.model.PickupItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 货架号自然升序测试。
 * 取件码应用最典型的翻车点就是「按字符串排」：10 会排到 2 前面。
 */
class NaturalSortTest {

    @Test
    fun naturalCompare_ordersNumbersByValue() {
        assertTrue(naturalCompare("A-2", "A-10") < 0)
        assertTrue(naturalCompare("A-10", "A-9") > 0)
        assertEquals(0, naturalCompare("A-10", "A-10"))
    }

    @Test
    fun naturalCompare_handlesLeadingZeros() {
        assertTrue(naturalCompare("2-08", "2-10") < 0)
        assertEquals(0, naturalCompare("02", "2"))
    }

    @Test
    fun naturalCompare_isCaseInsensitiveForLetters() {
        assertEquals(0, naturalCompare("a-1", "A-1"))
        assertTrue(naturalCompare("a-2", "B-1") < 0)
    }

    @Test
    fun naturalCompare_emptyAndShortInputs() {
        assertEquals(0, naturalCompare("", ""))
        assertTrue(naturalCompare("", "1") < 0)
        assertTrue(naturalCompare("A", "A-1") < 0)
    }

    @Test
    fun sortedByShelfThenCode() {
        val items = listOf(
            pickup(shelf = "A-10", code = "3-1-100"),
            pickup(shelf = "A-2", code = "3-1-100"),
            pickup(shelf = "A-2", code = "3-1-099"),
            pickup(shelf = "", code = "1-1-001"),
        )
        val sorted = items.sortedWith(Comparator { a, b ->
            val byShelf = naturalCompare(a.shelf, b.shelf)
            if (byShelf != 0) byShelf else naturalCompare(a.code, b.code)
        })
        assertEquals(
            listOf("1-1-001", "3-1-099", "3-1-100", "3-1-100"),
            sorted.map { it.code },
        )
        assertEquals(listOf("", "A-2", "A-2", "A-10"), sorted.map { it.shelf })
    }

    private fun pickup(shelf: String, code: String) = PickupItem(
        id = 0L,
        stationId = 1L,
        code = code,
        shelf = shelf,
        receivedAt = 0L,
    )
}
