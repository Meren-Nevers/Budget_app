package com.merennevers.budget.domain

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.roundToLong

typealias Cents = Long

fun euros(amount: Double): Cents = (amount * 100.0).roundToLong()

fun Cents.toDoubleEuros(): Double = this / 100.0

fun Cents.format(currencyCode: String = "EUR", locale: Locale = Locale.FRANCE): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    format.currency = Currency.getInstance(currencyCode)
    format.maximumFractionDigits = 2
    format.minimumFractionDigits = 2
    return format.format(this.toDoubleEuros())
}

fun Cents.formatCompact(currencyCode: String = "EUR", locale: Locale = Locale.FRANCE): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    format.currency = Currency.getInstance(currencyCode)
    format.maximumFractionDigits = 0
    format.minimumFractionDigits = 0
    return format.format(this.toDoubleEuros())
}

fun formatPercent(value: Double, locale: Locale = Locale.FRANCE): String {
    val format = NumberFormat.getPercentInstance(locale)
    format.maximumFractionDigits = 1
    return format.format(value)
}
