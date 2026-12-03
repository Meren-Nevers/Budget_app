package com.merennevers.budget.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.CurrencyBitcoin
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.merennevers.budget.domain.AlertLevel
import com.merennevers.budget.domain.Cents
import com.merennevers.budget.domain.format
import com.merennevers.budget.ui.theme.CriticalRed
import com.merennevers.budget.ui.theme.OkGreen
import com.merennevers.budget.ui.theme.WarningOrange
import com.merennevers.budget.ui.theme.colorFromHex

fun iconFor(name: String): ImageVector = when (name) {
    "shopping_cart" -> Icons.Default.ShoppingCart
    "restaurant" -> Icons.Default.Restaurant
    "movie" -> Icons.Default.Movie
    "directions_car" -> Icons.Default.DirectionsCar
    "medical_services" -> Icons.Default.MedicalServices
    "checkroom" -> Icons.Default.Checkroom
    "flight" -> Icons.Default.Flight
    "savings" -> Icons.Default.Savings
    "account_balance" -> Icons.Default.AccountBalance
    "trending_up" -> Icons.Default.TrendingUp
    "shield" -> Icons.Default.Shield
    "currency_bitcoin" -> Icons.Default.CurrencyBitcoin
    "home" -> Icons.Default.Home
    "credit_card" -> Icons.Default.CreditCard
    else -> Icons.Default.Wallet
}

fun alertColor(level: AlertLevel): Color = when (level) {
    AlertLevel.OK -> OkGreen
    AlertLevel.WARNING -> WarningOrange
    AlertLevel.CRITICAL -> CriticalRed
}

@Composable
fun EnvelopeIcon(icon: String, colorHex: String, size: Int = 40) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(colorFromHex(colorHex).copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = iconFor(icon),
            contentDescription = null,
            tint = colorFromHex(colorHex),
            modifier = Modifier.size((size * 0.55).dp),
        )
    }
}

@Composable
fun BudgetProgressBar(spent: Cents, allocated: Cents, baseColor: Color, modifier: Modifier = Modifier) {
    val level = com.merennevers.budget.domain.BudgetMath.alertLevel(spent, allocated)
    val color = if (allocated > 0) alertColor(level) else baseColor
    val progress = if (allocated > 0) (spent.toFloat() / allocated.toFloat()).coerceIn(0f, 1f) else 0f
    LinearProgressIndicator(
        progress = { progress },
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp)),
        color = color,
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
fun AmountText(amount: Cents, currency: String, style: androidx.compose.ui.text.TextStyle, color: Color = Color.Unspecified) {
    Text(
        text = amount.format(currency),
        style = style,
        color = color,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 16.dp, bottom = 4.dp),
    )
}

@Composable
fun StatCard(
    title: String,
    value: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = { onClick?.invoke() },
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun EmptyState(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Default.ReceiptLong,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
