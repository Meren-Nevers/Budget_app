package com.merennevers.budget.data.demo

import com.merennevers.budget.data.db.AccountEntity
import com.merennevers.budget.data.db.AccountType
import com.merennevers.budget.data.db.AllocationEntity
import com.merennevers.budget.data.db.AppDatabase
import com.merennevers.budget.data.db.ChargeEntity
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.IncomeEntity
import com.merennevers.budget.data.db.MonthEntity
import com.merennevers.budget.data.db.PaymentMethod
import com.merennevers.budget.data.db.TransactionEntity
import com.merennevers.budget.data.db.TransferEntity
import com.merennevers.budget.data.db.TxType
import com.merennevers.budget.domain.euros
import java.time.LocalDate
import kotlin.random.Random

object DemoDataGenerator {

    private val courseNotes = listOf("Carrefour", "Monoprix", "Lidl", "Marché du dimanche", "Picard", "Boulangerie", "Primeur", "Franprix")
    private val restaurantNotes = listOf("Sandwich midi", "Pizzeria", "Cantine", "Sushi", "Boulangerie sandwich", "Afterwork", "Food truck")
    private val leisureNotes = listOf("Cinéma", "Concert", "Livre", "Jeu vidéo", "Sortie piscine", "Musée", "Abonnement streaming")
    private val transportNotes = listOf("Essence", "Métro", "Uber", "Train SNCF", "Parking", "Réparation vélo")
    private val healthNotes = listOf("Pharmacie", "Docteur", "Opticien", "Dentiste")
    private val clothingNotes = listOf("Zara", "Decathlon", "Uniqlo", "Chaussures")
    private val travelNotes = listOf("Réservation hôtel", "Billets avion", "Airbnb", "Location voiture")

    suspend fun seed(db: AppDatabase, profileId: Long, anchor: LocalDate = LocalDate.now()) {
        val random = Random(20251014L)

        val chargeIds = listOf(
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Loyer", amount = euros(650.0), dayOfMonth = 1)),
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Crédit auto", amount = euros(189.0), dayOfMonth = 5)),
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Électricité / gaz", amount = euros(62.0), dayOfMonth = 10)),
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Internet", amount = euros(29.99), dayOfMonth = 12)),
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Assurance habitation", amount = euros(18.5), dayOfMonth = 15)),
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Mutuelle santé", amount = euros(45.0), dayOfMonth = 20)),
            db.chargeDao().insert(ChargeEntity(profileId = profileId, label = "Spotify", amount = euros(10.99), dayOfMonth = 22)),
        )
        val chargeTotal = listOf(65000L, 18900L, 6200L, 2999L, 1850L, 4500L, 1099L).sum()

        data class EnvSpec(val name: String, val icon: String, val color: String, val category: String, val base: Double, val notes: List<String>)
        val specs = listOf(
            EnvSpec("Courses", "shopping_cart", "#2E7D32", "alimentation", 420.0, courseNotes),
            EnvSpec("Restaurants", "restaurant", "#E65100", "restauration", 190.0, restaurantNotes),
            EnvSpec("Loisirs", "movie", "#7B1FA2", "loisirs", 140.0, leisureNotes),
            EnvSpec("Transport", "directions_car", "#1565C0", "transport", 110.0, transportNotes),
            EnvSpec("Santé", "medical_services", "#C62828", "sante", 60.0, healthNotes),
            EnvSpec("Habits", "checkroom", "#00838F", "habits", 90.0, clothingNotes),
            EnvSpec("Voyages", "flight", "#F9A825", "voyages", 120.0, travelNotes),
        )
        val envelopeIds = mutableMapOf<String, Long>()
        for (spec in specs) {
            val id = db.envelopeDao().insert(
                EnvelopeEntity(
                    profileId = profileId,
                    name = spec.name,
                    icon = spec.icon,
                    colorHex = spec.color,
                    category = spec.category,
                    defaultAmount = euros(spec.base),
                )
            )
            envelopeIds[spec.name] = id
        }

        val livretId = db.accountDao().insert(
            AccountEntity(
                profileId = profileId,
                type = AccountType.LIVRET_A,
                name = "Livret A",
                balance = 0L,
                annualRatePct = 2.4,
                goalTarget = euros(15000.0),
                goalDeadlineEpochDay = anchor.plusMonths(30).toEpochDay(),
                icon = "account_balance",
                colorHex = "#00897B",
            )
        )
        val peaId = db.accountDao().insert(
            AccountEntity(profileId = profileId, type = AccountType.PEA, name = "PEA Fortuneo", balance = 0L, annualRatePct = 6.0, icon = "trending_up", colorHex = "#3D5AFE")
        )
        val avId = db.accountDao().insert(
            AccountEntity(profileId = profileId, type = AccountType.ASSURANCE_VIE, name = "Assurance-vie", balance = 0L, annualRatePct = 3.0, icon = "shield", colorHex = "#6A1B9A")
        )
        val cryptoId = db.accountDao().insert(
            AccountEntity(profileId = profileId, type = AccountType.CRYPTO, name = "Crypto (BTC/ETH)", balance = 0L, annualRatePct = 0.0, icon = "currency_bitcoin", colorHex = "#F57C00")
        )
        val immoId = db.accountDao().insert(
            AccountEntity(profileId = profileId, type = AccountType.IMMOBILIER, name = "Part appartement", balance = euros(200000.0), annualRatePct = 2.0, icon = "home", colorHex = "#5D4037")
        )

        val livretStart = euros(6200.0)
        val peaStart = euros(4800.0)
        val avStart = euros(6500.0)
        val cryptoStart = euros(500.0)
        var livretBalance = livretStart
        var peaBalance = peaStart
        var avBalance = avStart
        var cryptoBalance = cryptoStart

        val firstMonth = anchor.minusMonths(13).withDayOfMonth(1)

        val postIds = mutableMapOf<String, Long>()
        listOf("Courses" to "Alimentation", "Restaurants" to "Loisirs", "Loisirs" to "Loisirs", "Transport" to "Déplacements", "Santé" to "Santé", "Habits" to "Habillement", "Voyages" to "Voyages").forEach { (label, cat) ->
            postIds[label] = db.expensePostDao().insert(
                ExpensePostEntity(profileId = profileId, epochDay = anchor.withDayOfMonth(1).toEpochDay(), label = label, amount = 0L, category = cat)
            )
        }

        for (i in 0..13) {
            val monthStart = firstMonth.plusMonths(i.toLong())
            val year = monthStart.year
            val month = monthStart.monthValue
            val daysInMonth = monthStart.lengthOfMonth()

            val incomes = mutableListOf(IncomeEntity(profileId = profileId, year = year, month = month, label = "Salaire", amount = euros(2850.0)))
            if (month % 6 == 0) incomes.add(IncomeEntity(profileId = profileId, year = year, month = month, label = "Prime", amount = euros(500.0)))
            if (month % 4 == 2) incomes.add(IncomeEntity(profileId = profileId, year = year, month = month, label = "Revenu freelance", amount = euros(320.0)))
            incomes.forEach { db.incomeDao().insert(it) }
            val incomeTotal = incomes.sumOf { it.amount }

            val plannedSavings = when (month % 5) {
                0 -> euros(800.0)
                3 -> euros(300.0)
                else -> euros(500.0)
            }

            db.monthDao().upsert(
                MonthEntity(
                    profileId = profileId,
                    year = year,
                    month = month,
                    incomeTotal = incomeTotal,
                    chargeTotal = chargeTotal,
                    plannedSavings = plannedSavings,
                    closed = i < 13,
                )
            )

            val allocations = mutableMapOf<Long, Long>()
            for (spec in specs) {
                val jitter = 0.85 + random.nextDouble() * 0.35
                var amount = euros(spec.base * jitter)
                if (spec.name == "Voyages" && month % 3 != 0) amount = 0L
                if (spec.name == "Santé" && month % 2 == 1) amount = euros(20.0)
                if (amount > 0) {
                    allocations[envelopeIds[spec.name]!!] = amount
                    db.allocationDao().upsert(AllocationEntity(profileId, year, month, envelopeIds[spec.name]!!, amount))
                }

                if (amount > 0) {
                    val spentRatio = 0.6 + random.nextDouble() * 0.5
                    var toSpend = (amount * spentRatio).toLong()
                    val count = when (spec.name) {
                        "Courses" -> 8 + random.nextInt(6)
                        "Restaurants" -> 5 + random.nextInt(6)
                        else -> 2 + random.nextInt(4)
                    }
                    repeat(count) {
                        if (toSpend <= 0) return@repeat
                        val txAmount = if (it == count - 1) toSpend else minOf(toSpend, (toSpend / (count - it).toDouble()).toLong() + random.nextLong(0, 500))
                        if (txAmount <= 0) return@repeat
                        toSpend -= txAmount
                        val day = 1 + random.nextInt(daysInMonth)
                        db.transactionDao().insert(
                            TransactionEntity(
                                profileId = profileId,
                                epochDay = monthStart.withDayOfMonth(day).toEpochDay(),
                                amount = txAmount,
                                type = TxType.EXPENSE,
                                envelopeId = envelopeIds[spec.name],
                                note = spec.notes[random.nextInt(spec.notes.size)],
                                paymentMethod = if (random.nextBoolean()) PaymentMethod.CARD else PaymentMethod.CASH,
                                expensePostId = postIds[spec.name],
                            )
                        )
                    }
                }
            }

            val savingsDay = monthStart.withDayOfMonth(5).toEpochDay()
            db.transactionDao().insert(
                TransactionEntity(profileId = profileId, epochDay = savingsDay, amount = plannedSavings, type = TxType.EXPENSE, accountId = livretId, note = "Versement mensuel Livret A", paymentMethod = PaymentMethod.TRANSFER)
            )
            livretBalance += plannedSavings
            val peaMonthly = if (month % 3 == 0) euros(200.0) else 0L
            if (peaMonthly > 0) {
                db.transactionDao().insert(
                    TransactionEntity(profileId = profileId, epochDay = monthStart.withDayOfMonth(8).toEpochDay(), amount = peaMonthly, type = TxType.EXPENSE, accountId = peaId, note = "Versement PEA", paymentMethod = PaymentMethod.TRANSFER)
                )
                peaBalance += peaMonthly
            }
            if (month % 4 == 1) {
                val avAmount = euros(150.0)
                db.transactionDao().insert(
                    TransactionEntity(profileId = profileId, epochDay = monthStart.withDayOfMonth(10).toEpochDay(), amount = avAmount, type = TxType.EXPENSE, accountId = avId, note = "Versement assurance-vie", paymentMethod = PaymentMethod.DIRECT_DEBIT)
                )
                avBalance += avAmount
            }
            if (month == 6 || month == 11) {
                val cryptoAmount = euros(50.0 + random.nextInt(80))
                db.transactionDao().insert(
                    TransactionEntity(profileId = profileId, epochDay = monthStart.withDayOfMonth(15).toEpochDay(), amount = cryptoAmount, type = TxType.EXPENSE, accountId = cryptoId, note = "Achat crypto", paymentMethod = PaymentMethod.TRANSFER)
                )
                cryptoBalance += cryptoAmount
            }

            if (random.nextDouble() < 0.35 && allocations.size >= 2) {
                val keys = allocations.keys.toList()
                val from = keys[random.nextInt(keys.size)]
                val to = keys.filter { it != from }[random.nextInt(keys.size - 1)]
                val amount = euros(20.0 + random.nextInt(80))
                db.transferDao().insert(
                    TransferEntity(
                        profileId = profileId,
                        epochDay = monthStart.withDayOfMonth(1 + random.nextInt(daysInMonth)).toEpochDay(),
                        fromEnvelopeId = from,
                        toEnvelopeId = to,
                        amount = amount,
                        note = "Ajustement manuel",
                    )
                )
            }
        }

        db.accountDao().update(db.accountDao().get(livretId)!!.copy(balance = livretBalance))
        db.accountDao().update(db.accountDao().get(peaId)!!.copy(balance = peaBalance))
        db.accountDao().update(db.accountDao().get(avId)!!.copy(balance = avBalance))
        db.accountDao().update(db.accountDao().get(cryptoId)!!.copy(balance = cryptoBalance))
    }
}
