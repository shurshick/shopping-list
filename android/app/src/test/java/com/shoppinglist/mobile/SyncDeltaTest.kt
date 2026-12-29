package com.shoppinglist.mobile

import com.shoppinglist.mobile.data.ShoppingListDto
import com.shoppinglist.mobile.data.SyncDelta
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncDeltaTest {
    @Test fun replacesChangedRowsInServerOrderAndDropsMissingLists() {
        val first = ShoppingListDto(1, "A", 1, "", emptyList())
        val second = first.copy(id = 2)
        val changed = second.copy(name = "B")
        val previous = listOf(first, second, first.copy(id = 3))
        val delta = SyncDelta(listOf(changed), mapOf(1 to "a", 2 to "b"), listOf(2, 1))
        assertEquals(listOf(changed, first), delta.merge(previous))
        assertEquals(emptyList<ShoppingListDto>(), SyncDelta(emptyList(), emptyMap(), emptyList()).merge(previous))
    }
}
