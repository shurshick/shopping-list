package com.shoppinglist.mobile

private val suffix = Regex("""^(.+?)\s+(\d+(?:[.,]\d+)?)\s*(кг|г|гр|л|мл|шт|уп|пач|бут|бан|м|см)\.?$""", RegexOption.IGNORE_CASE)

internal fun String.inputLength(): Int = trim().let { it.codePointCount(0, it.length) }

internal fun parseEntry(text: String, quantity: String = ""): Pair<String, String> {
    val name = text.trim()
    if (quantity.isNotBlank()) return name to quantity.trim()
    val match = suffix.matchEntire(name) ?: return name to ""
    val (product, amount, unit) = match.destructured
    return product.trim() to "$amount $unit"
}

internal fun parseBatch(text: String) = text.lineSequence().map { it.trim() }
    .filter { it.isNotBlank() }
    .map { parseEntry(it.removePrefix("• ").removePrefix("- ")) }
    .toList()
