package com.merennevers.budget.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val pinHash: String? = null,
    val salt: String? = null,
    val colorSeed: Long = 0L,
    val currency: String = "EUR",
    val createdAt: Long = 0L,
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val profileId: Long,
    val theme: String = "SYSTEM",
    val language: String = "fr",
    val autoBackup: Boolean = true,
    val exportDirUri: String? = null,
    val lastAutoExportEpochDay: Long? = null,
)

@Entity(tableName = "months", primaryKeys = ["profileId", "year", "month"])
data class MonthEntity(
    val profileId: Long,
    val year: Int,
    val month: Int,
    val incomeTotal: Long,
    val chargeTotal: Long,
    val plannedSavings: Long,
    val closed: Boolean = false,
) {
    val remainingToAllocate: Long get() = incomeTotal - chargeTotal - plannedSavings
}

@Entity(tableName = "incomes")
data class IncomeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val year: Int,
    val month: Int,
    val label: String,
    val amount: Long,
)

@Entity(tableName = "charges")
data class ChargeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val label: String,
    val amount: Long,
    val dayOfMonth: Int = 1,
)

@Entity(tableName = "envelopes")
data class EnvelopeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val name: String,
    val icon: String = "wallet",
    val colorHex: String = "#3D5AFE",
    val category: String = "divers",
    val defaultAmount: Long = 0L,
    val archived: Boolean = false,
    val rollover: Boolean = false,
    val shared: Boolean = false,
    val parentId: Long? = null,
)

@Entity(tableName = "allocations", primaryKeys = ["profileId", "year", "month", "envelopeId"])
data class AllocationEntity(
    val profileId: Long,
    val year: Int,
    val month: Int,
    val envelopeId: Long,
    val amount: Long,
)

@Entity(tableName = "transfers")
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val epochDay: Long,
    val fromEnvelopeId: Long,
    val toEnvelopeId: Long,
    val amount: Long,
    val note: String = "",
)

enum class TxType { EXPENSE, INCOME }

enum class PaymentMethod { CARD, CASH, TRANSFER, DIRECT_DEBIT, OTHER }

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val epochDay: Long,
    val amount: Long,
    val type: TxType = TxType.EXPENSE,
    val envelopeId: Long? = null,
    val accountId: Long? = null,
    val note: String = "",
    val paymentMethod: PaymentMethod = PaymentMethod.CARD,
    val recurring: Boolean = false,
    val attachmentUri: String? = null,
    val expensePostId: Long? = null,
)

enum class AccountType { LIVRET_A, LDD, PEA, ASSURANCE_VIE, IMMOBILIER, CRYPTO, AUTRE }

@Entity(tableName = "savings_plans", primaryKeys = ["profileId", "year", "month", "accountId"])
data class SavingsPlanEntity(
    val profileId: Long,
    val year: Int,
    val month: Int,
    val accountId: Long,
    val amount: Long,
)

@Entity(tableName = "expense_posts")
data class ExpensePostEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val epochDay: Long,
    val label: String,
    val amount: Long,
    val category: String = "divers",
)

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val type: AccountType = AccountType.AUTRE,
    val name: String,
    val balance: Long,
    val annualRatePct: Double = 0.0,
    val goalTarget: Long? = null,
    val goalDeadlineEpochDay: Long? = null,
    val icon: String = "savings",
    val colorHex: String = "#00897B",
)
