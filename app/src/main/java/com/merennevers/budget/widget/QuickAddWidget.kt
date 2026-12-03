package com.merennevers.budget.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import com.merennevers.budget.MainActivity
import com.merennevers.budget.R
import com.merennevers.budget.data.crypto.CryptoManager
import com.merennevers.budget.data.db.AppDatabase
import com.merennevers.budget.data.prefs.AppPreferences
import com.merennevers.budget.data.repository.BudgetRepository
import com.merennevers.budget.domain.format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.time.LocalDate

class QuickAddWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val content = withContext(Dispatchers.IO) {
            val prefs = AppPreferences(context)
            val pid = prefs.activeProfileId.first()
            if (pid == null) {
                WidgetData(remainingLabel = "—", currency = "EUR")
            } else {
                try {
                    System.loadLibrary("sqlcipher")
                } catch (t: Throwable) {
                    com.getkeepsafe.relinker.ReLinker.loadLibrary(context, "sqlcipher")
                }
                val crypto = CryptoManager(context)
                val passphrase = crypto.getOrCreateDbPassphrase()
                runCatching {
                    val db = Room.databaseBuilder(context, AppDatabase::class.java, "budget.db")
                        .openHelperFactory(SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8)))
                        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
                        .build()
                    try {
                        val repo = BudgetRepository(db)
                        val currency = prefs.currency.first()
                        val now = LocalDate.now()
                        val month = repo.monthSnapshot(pid, now.year, now.monthValue)
                        val totals = repo.monthTotalsSnapshot(pid, now.year, now.monthValue)
                        val remaining = com.merennevers.budget.domain.BudgetMath.remainingToAllocate(
                            month?.incomeTotal ?: 0L,
                            month?.chargeTotal ?: 0L,
                            month?.plannedSavings ?: 0L,
                        ) - totals.expenses
                        WidgetData(remaining.format(currency), currency)
                    } finally {
                        db.close()
                    }
                }.getOrElse { WidgetData(remainingLabel = "—", currency = "EUR") }
            }
        }
        provideContent {
            WidgetContent(content)
        }
    }
}

data class WidgetData(val remainingLabel: String, val currency: String)

@Composable
private fun WidgetContent(data: WidgetData) {
    val context = LocalContext.current
    val background = ColorProvider(Color(0xFFFFFFFF))
    val onBackground = ColorProvider(Color(0xFF1A1D24))
    val muted = ColorProvider(Color(0xFF5F6368))
    val buttonBackground = ColorProvider(Color(0xFFE8EAFF))
    val buttonForeground = ColorProvider(Color(0xFF1A3AA8))
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(background)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = context.getString(R.string.widget_remaining),
            style = TextStyle(fontSize = 12.sp, color = muted),
        )
        Text(
            text = data.remainingLabel,
            style = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = onBackground),
        )
        Spacer(modifier = GlanceModifier.height(8.dp))
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = context.getString(R.string.app_name),
                style = TextStyle(fontSize = 12.sp, color = muted),
                modifier = GlanceModifier.padding(end = 8.dp),
            )
            Text(
                text = context.getString(R.string.widget_add_expense),
                modifier = GlanceModifier
                    .background(buttonBackground)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(
                        actionStartActivity(
                            Intent(context, MainActivity::class.java).apply {
                                putExtra(MainActivity.EXTRA_OPEN_QUICK_ADD, true)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    ),
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = buttonForeground,
                ),
            )
        }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}
