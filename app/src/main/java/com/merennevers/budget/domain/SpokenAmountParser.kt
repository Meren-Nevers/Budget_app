package com.merennevers.budget.domain

import java.util.Locale

object SpokenAmountParser {

    private val units = mapOf(
        "zéro" to 0L, "zero" to 0L, "un" to 1L, "une" to 1L, "deux" to 2L, "trois" to 3L,
        "quatre" to 4L, "cinq" to 5L, "six" to 6L, "sept" to 7L, "huit" to 8L, "neuf" to 9L,
        "dix" to 10L, "onze" to 11L, "douze" to 12L, "treize" to 13L, "quatorze" to 14L,
        "quinze" to 15L, "seize" to 16L, "dix-sept" to 17L, "dix sept" to 17L,
        "dix-huit" to 18L, "dix huit" to 18L, "dix-neuf" to 19L, "dix neuf" to 19L,
    )

    private val tens = mapOf(
        "vingt" to 20L, "trente" to 30L, "quarante" to 40L, "cinquante" to 50L,
        "soixante" to 60L, "septante" to 70L, "huitante" to 80L, "octante" to 80L, "nonante" to 90L,
    )

    private val multipliersOfVingt = setOf("deux", "trois", "quatre", "cinq", "six")

    private val euroWords = setOf("euro", "euros")
    private val centWords = setOf("centime", "centimes")

    private fun normalize(token: String): String = when (token) {
        "vingts" -> "vingt"
        else -> token
    }

    fun parseCents(rawInput: String): Cents? {
        val input = rawInput.trim().lowercase(Locale.ROOT).replace('€', ' ')
        if (input.isEmpty()) return null

        if (input.matches(Regex("^[\\d\\s.,]+$"))) {
            val groups = input.split(Regex("\\s+")).filter { it.isNotEmpty() }
            return when {
                groups.size == 1 -> {
                    val parts = groups[0].replace(',', '.').split('.')
                    if (parts.size <= 2 && parts.all { it.isNotEmpty() && it.all { c -> c.isDigit() } }) {
                        val eurosPart = parts[0].toLong()
                        val centsPart = if (parts.size == 2) parts[1].padEnd(2, '0').toLong() else 0L
                        eurosPart * 100 + centsPart
                    } else null
                }
                groups.size == 2 && groups[0].all { it.isDigit() } && groups[1].length <= 2 && groups[1].all { it.isDigit() } ->
                    groups[0].toLong() * 100 + groups[1].padEnd(2, '0').toLong()
                else -> null
            }
        }

        val tokens = input.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val numbers = mutableListOf<Long>()
        var phrase = mutableListOf<String>()
        var sawCent = false

        fun flush(): Boolean {
            if (phrase.isEmpty()) return true
            val value = phraseToLong(phrase.joinToString(" ")) ?: return false
            numbers.add(value)
            phrase = mutableListOf()
            return true
        }

        fun shouldJoin(token: String): Boolean {
            if (phrase.isEmpty()) return true
            val last = phrase.last()
            return (token == "vingt" && last in multipliersOfVingt) ||
                (token in units && last in tens)
        }

        for (rawToken in tokens) {
            val token = normalize(rawToken)
            when {
                token in euroWords -> if (!flush()) return null
                token in centWords -> {
                    if (!flush()) return null
                    sawCent = true
                }
                token == "et" -> Unit
                phraseToLong(token) != null || token.all { it.isDigit() } -> {
                    if (!shouldJoin(token) && !flush()) return null
                    phrase.add(token)
                }
                else -> return null
            }
        }
        if (!flush()) return null
        if (numbers.isEmpty()) return null

        return when {
            numbers.size == 1 -> {
                if (sawCent) {
                    if (numbers[0] >= 100) null else numbers[0]
                } else {
                    numbers[0] * 100
                }
            }
            numbers.size == 2 -> {
                val cents = numbers[1]
                if (cents >= 100) null else numbers[0] * 100 + cents
            }
            else -> null
        }
    }

    fun phraseToLong(phrase: String): Long? {
        val parts = phrase.lowercase(Locale.ROOT).split(Regex("[\\s\\-]+")).filter { it.isNotEmpty() }.map { normalize(it) }
        if (parts.isEmpty()) return null
        var total = 0L
        var current = 0L
        var i = 0
        while (i < parts.size) {
            val p = parts[i]
            when {
                p in units && p !in tens -> {
                    if (i + 1 < parts.size && parts[i + 1] == "vingt" && p in multipliersOfVingt) {
                        current += units[p]!! * 20L
                        i += 2
                    } else {
                        current += units[p]!!
                        i += 1
                    }
                }
                p == "cent" || p == "cents" -> {
                    current = if (current == 0L) 100L else current * 100L
                    i += 1
                }
                p in tens -> {
                    total += current
                    current = tens[p]!!
                    i += 1
                }
                p.all { it.isDigit() } -> {
                    current += p.toLong()
                    i += 1
                }
                else -> return null
            }
        }
        return total + current
    }
}
