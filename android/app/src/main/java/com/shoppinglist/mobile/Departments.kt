package com.shoppinglist.mobile

private val sections = linkedMapOf(
    "Овощи и фрукты" to "яблок банан груш апельсин лимон огур помидор томат картоф капуст морков лук зелень перец",
    "Молочное и яйца" to "молок сыр сметан кефир творог йогурт яйц сливки",
    "Мясо и рыба" to "мяс фарш куриц говядин свинин рыба рыб лосось колбас",
    "Бакалея и хлеб" to "масло хлеб макарон рис греч мука сахар соль чай кофе батон круп",
    "Напитки" to "вода сок лимонад пиво",
    "Для дома" to "салфет губк пакет мыло порошок шампун"
).mapValues { it.value.split(' ') }

internal val departments = sections.keys.toList() + "Другие"

internal fun productArt(name: String): Int? {
    val words = name.lowercase().split(Regex("[^а-яёa-z]+"))
    return when {
        "кофе" in words || "coffee" in words -> R.drawable.food_hot_beverage
        words.any { it.startsWith("банан") } -> R.drawable.food_banana
        "говядина" in words || "мясо" in words -> R.drawable.food_cut_of_meat
        "картофель" in words || "картошка" in words -> R.drawable.food_potato
        "курица" in words -> R.drawable.food_poultry_leg
        "рыба" in words -> R.drawable.food_fish
        "морковь" in words -> R.drawable.food_carrot
        "лук" in words -> R.drawable.food_onion
        words.any { it.startsWith("огур") } -> R.drawable.food_cucumber
        "рис" in words -> R.drawable.food_cooked_rice
        "макароны" in words -> R.drawable.food_spaghetti
        "сахар" in words -> R.drawable.food_candy
        "соль" in words -> R.drawable.food_salt
        "чай" in words -> R.drawable.food_tea
        words.any { it.startsWith("яблок") } -> R.drawable.food_apple
        words.any { it.startsWith("помидор") || it.startsWith("томат") } -> R.drawable.food_tomato
        words.any { it.startsWith("яйц") } -> R.drawable.food_egg
        "сыр" in words -> R.drawable.food_cheese
        "молоко" in words -> R.drawable.food_milk
        "хлеб" in words -> R.drawable.food_bread
        "оливки" in words || "оливковое" in words -> R.drawable.food_olive
        "масло" in words -> R.drawable.food_butter
        else -> null
    }
}

internal fun suggestedDepartment(name: String): String {
    val words = name.lowercase().split(Regex("[^а-яёa-z]+"))
    var match = departments.last()
    var longest = 0
    for ((section, prefixes) in sections) {
        for (prefix in prefixes) {
            if (prefix.length > longest && words.any { it.startsWith(prefix) }) {
                match = section
                longest = prefix.length
            }
        }
    }
    return match
}
