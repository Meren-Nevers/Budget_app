package com.merennevers.budget.ui.theme

import androidx.compose.ui.graphics.Color

val OkGreen = Color(0xFF2E7D32)
val WarningOrange = Color(0xFFEF6C00)
val CriticalRed = Color(0xFFC62828)

fun colorFromHex(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (e: Exception) {
    Color(0xFF3D5AFE)
}
