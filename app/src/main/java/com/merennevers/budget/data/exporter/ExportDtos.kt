package com.merennevers.budget.data.exporter

import kotlinx.serialization.Serializable

@Serializable
data class ExportFile(
    val format: String = "budgetapp-export",
    val version: Int = 1,
    val createdAtEpochMs: Long = 0L,
    val profileCount: Int = 0,
    val monthCount: Int = 0,
    val operationCount: Int = 0,
    val checksum: String = "",
    val payload: String = "",
)

@Serializable
data class ExportPayload(
    val profiles: List<ProfileDto> = emptyList(),
    val settings: List<SettingsDto> = emptyList(),
    val months: List<MonthDto> = emptyList(),
    val incomes: List<IncomeDto> = emptyList(),
    val charges: List<ChargeDto> = emptyList(),
    val envelopes: List<EnvelopeDto> = emptyList(),
    val allocations: List<AllocationDto> = emptyList(),
    val transfers: List<TransferDto> = emptyList(),
    val transactions: List<TransactionDto> = emptyList(),
    val accounts: List<AccountDto> = emptyList(),
    val savingsPlans: List<SavingsPlanDto> = emptyList(),
    val expensePosts: List<ExpensePostDto> = emptyList(),
)

@Serializable
data class SavingsPlanDto(val profileId: Long, val year: Int, val month: Int, val accountId: Long, val amount: Long)

@Serializable
data class ExpensePostDto(val id: Long, val profileId: Long, val epochDay: Long, val label: String, val amount: Long, val category: String)

@Serializable
data class ProfileDto(
    val id: Long,
    val name: String,
    val colorSeed: Long,
    val currency: String,
    val createdAt: Long,
)

@Serializable
data class SettingsDto(
    val profileId: Long,
    val theme: String,
    val language: String,
    val autoBackup: Boolean,
    val exportDirUri: String?,
)

@Serializable
data class MonthDto(
    val profileId: Long,
    val year: Int,
    val month: Int,
    val incomeTotal: Long,
    val chargeTotal: Long,
    val plannedSavings: Long,
    val closed: Boolean,
)

@Serializable
data class IncomeDto(val profileId: Long, val year: Int, val month: Int, val label: String, val amount: Long)

@Serializable
data class ChargeDto(val profileId: Long, val label: String, val amount: Long, val dayOfMonth: Int)

@Serializable
data class EnvelopeDto(
    val id: Long,
    val profileId: Long,
    val name: String,
    val icon: String,
    val colorHex: String,
    val category: String,
    val defaultAmount: Long,
    val archived: Boolean,
    val rollover: Boolean,
    val shared: Boolean,
    val parentId: Long?,
)

@Serializable
data class AllocationDto(val profileId: Long, val year: Int, val month: Int, val envelopeId: Long, val amount: Long)

@Serializable
data class TransferDto(val profileId: Long, val epochDay: Long, val fromEnvelopeId: Long, val toEnvelopeId: Long, val amount: Long, val note: String)

@Serializable
data class TransactionDto(
    val profileId: Long,
    val epochDay: Long,
    val amount: Long,
    val type: String,
    val envelopeId: Long?,
    val accountId: Long?,
    val note: String,
    val paymentMethod: String,
    val recurring: Boolean,
    val attachmentUri: String?,
    val expensePostId: Long? = null,
)

@Serializable
data class AccountDto(
    val id: Long,
    val profileId: Long,
    val type: String,
    val name: String,
    val balance: Long,
    val annualRatePct: Double,
    val goalTarget: Long?,
    val goalDeadlineEpochDay: Long?,
    val icon: String,
    val colorHex: String,
)
