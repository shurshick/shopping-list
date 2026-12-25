package com.shoppinglist.mobile.ui

import com.shoppinglist.mobile.data.ActivityLogDto
import com.shoppinglist.mobile.data.ShoppingItemDto
import org.junit.Assert.assertEquals
import org.junit.Test

class ShoppingToolsTest {
    private val items = listOf(1, 2, 3, 4).map { ShoppingItemDto(it, "x", "", it == 4, it.toString()) }
    private fun event(name: String, action: String = "item_checked", list: Int = 1) =
        ActivityLogDto(1, list, null, null, action, null, name, "", "")

    @Test fun defaultSortAndManualSortKeepPurchasedLast() {
        assertEquals(listOf(3, 2, 1, 4), orderedItems(items, emptyList()).map { it.id })
        assertEquals(listOf(2, 1, 3, 4), orderedItems(items, listOf(4, 2, 1, 3)).map { it.id })
    }

    @Test fun movesBothWaysAndIgnoresPurchasedTargets() {
        val moved = moveProduct(items, emptyList(), 3, 1)
        assertEquals(listOf(2, 1, 3), moved)
        assertEquals(listOf(3, 2, 1), moveProduct(items, moved, 3, 2))
        assertEquals(moved, moveProduct(items, moved, 1, 4))
    }

    @Test fun newlyAddedRowsPrecedeManualOrderAndDeletedIdsAreIgnored() {
        assertEquals(listOf(2, 1, 3, 4), orderedItems(items, listOf(99, 1, 3)).map { it.id })
    }

    @Test fun countsOnlyPurchasesInSelectedList() {
        val events = listOf(event("Сок"), event("Хлеб"), event(" хлеб "), event("Сок", list = 2),
            event("Сок", "item_updated"), event("Сок", "item_unchecked"), event(" "))
        assertEquals(listOf(FrequentProduct("Хлеб", 2), FrequentProduct("Сок", 1)), frequentProducts(events, 1))
    }

    @Test fun emptyHistoryAndTies() {
        assertEquals(emptyList<FrequentProduct>(), frequentProducts(emptyList(), 1))
        val products = frequentProducts((1..18).map { event("Товар $it") }, 1)
        assertEquals(12, products.size)
        assertEquals("Товар 1", products.first().name)
    }
}
