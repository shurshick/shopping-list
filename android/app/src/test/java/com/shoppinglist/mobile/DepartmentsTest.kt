package com.shoppinglist.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class DepartmentsTest {
    @Test fun matching() {
        assertEquals("Бакалея и хлеб", suggestedDepartment("  Оливковое масло"))
        assertEquals("Молочное и яйца", suggestedDepartment("ЯЙЦА"))
        assertEquals("Овощи и фрукты", suggestedDepartment("Помидоры"))
        assertEquals("Другие", suggestedDepartment("Зарядка"))
        assertEquals("Напитки", suggestedDepartment("Лимонад"))
        assertEquals("Овощи и фрукты", suggestedDepartment("Лимоны"))
    }
}
