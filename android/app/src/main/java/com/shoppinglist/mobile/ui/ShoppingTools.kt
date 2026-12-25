package com.shoppinglist.mobile.ui

import com.shoppinglist.mobile.data.ActivityLogDto
import com.shoppinglist.mobile.data.ShoppingItemDto

internal fun orderedItems(items: List<ShoppingItemDto>, order: List<Int>): List<ShoppingItemDto> {
    val rank = order.withIndex().associate { it.value to it.index }
    return items.sortedWith { a, b ->
        when {
            a.is_checked != b.is_checked -> a.is_checked.compareTo(b.is_checked)
            a.is_checked -> a.updated_at.compareTo(b.updated_at)
            rank[a.id] != rank[b.id] -> compareValues(rank[a.id], rank[b.id])
            else -> b.updated_at.compareTo(a.updated_at)
        }
    }
}

internal fun moveProduct(items: List<ShoppingItemDto>, order: List<Int>, from: Int, to: Int): List<Int> {
    val ids = orderedItems(items, order).filterNot { it.is_checked }.map { it.id }.toMutableList()
    val destination = ids.indexOf(to)
    if (destination < 0 || from == to || !ids.remove(from)) return order
    ids.add(destination, from)
    return ids
}

internal data class FrequentProduct(val name: String, val count: Int)

internal fun frequentProducts(events: List<ActivityLogDto>, listId: Int): List<FrequentProduct> {
    // Events arrive newest first. A tie keeps the most recently purchased name first.
    return events.asSequence().filter { it.list_id == listId && it.action == "item_checked" }
        .map { it.item_name.trim().replace(Regex("\\s+"), " ") }
        .filter { it.isNotEmpty() }
        .groupBy { it.lowercase() }.values
        .map { FrequentProduct(it.first(), it.size) }
        .sortedByDescending { it.count }.take(12)
}
