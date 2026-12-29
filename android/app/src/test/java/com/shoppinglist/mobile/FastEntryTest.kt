package com.shoppinglist.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class FastEntryTest {
    @Test fun amountsAndExplicitQuantity() {
        assertEquals("Молоко" to "1,5 л", parseEntry(" Молоко 1,5л "))
        assertEquals("Вода 2 л" to "3 шт", parseEntry("Вода 2 л", "3 шт"))
        assertEquals("Кофе 3 в 1" to "", parseEntry("Кофе 3 в 1"))
    }

    @Test fun pastedRows() {
        assertEquals(listOf("Сыр" to "300 г", "Хлеб" to ""),
            parseBatch("- Сыр 300 г\r\n\n• Хлеб"))
    }
}
