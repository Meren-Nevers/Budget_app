package com.merennevers.budget.data.repository

import com.merennevers.budget.data.db.AccountDao
import com.merennevers.budget.data.db.AllocationDao
import com.merennevers.budget.data.db.AllocationEntity
import com.merennevers.budget.data.db.AppDatabase
import com.merennevers.budget.data.db.ChargeDao
import com.merennevers.budget.data.db.ChargeEntity
import com.merennevers.budget.data.db.EnvelopeDao
import com.merennevers.budget.data.db.EnvelopeEntity
import com.merennevers.budget.data.db.EnvelopeSpend
import com.merennevers.budget.data.db.ExpensePostEntity
import com.merennevers.budget.data.db.IncomeDao
import com.merennevers.budget.data.db.IncomeEntity
import com.merennevers.budget.data.db.MonthDao
import com.merennevers.budget.data.db.MonthEntity
import com.merennevers.budget.data.db.MonthFlowTotals
import com.merennevers.budget.data.db.ProfileDao
import com.merennevers.budget.data.db.ProfileEntity
import com.merennevers.budget.data.db.SettingsDao
import com.merennevers.budget.data.db.SettingsEntity
import com.merennevers.budget.data.db.TransactionDao
import com.merennevers.budget.data.db.TransactionEntity
import com.merennevers.budget.data.db.TxType
import com.merennevers.budget.data.db.PaymentMethod
import com.merennevers.budget.data.db.TransferDao
import com.merennevers.budget.data.db.TransferEntity
import com.merennevers.budget.data.db.AccountEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BudgetRepository @Inject constructor(private val db: AppDatabase) {

    val profiles: Flow<List<ProfileEntity>> = db.profileDao().observeAll()

    fun profile(id: Long): Flow<ProfileEntity?> = db.profileDao().observe(id)

    suspend fun profileSnapshot(id: Long): ProfileEntity? = db.profileDao().get(id)

    suspend fun createProfile(profile: ProfileEntity): Long = db.profileDao().insert(profile)

    suspend fun updateProfile(profile: ProfileEntity) = db.profileDao().update(profile)

    fun settings(profileId: Long): Flow<SettingsEntity?> = db.settingsDao().observe(profileId)

    suspend fun settingsSnapshot(profileId: Long): SettingsEntity? = db.settingsDao().get(profileId)

    suspend fun upsertSettings(settings: SettingsEntity) = db.settingsDao().upsert(settings)

    fun months(profileId: Long): Flow<List<MonthEntity>> = db.monthDao().observeAll(profileId)

    fun month(profileId: Long, year: Int, month: Int): Flow<MonthEntity?> =
        db.monthDao().observe(profileId, year, month)

    suspend fun monthSnapshot(profileId: Long, year: Int, month: Int): MonthEntity? =
        db.monthDao().get(profileId, year, month)

    suspend fun upsertMonth(month: MonthEntity) = db.monthDao().upsert(month)

    suspend fun ensurePastMonthSnapshot(profileId: Long, year: Int, month: Int) {
        val now = java.time.LocalDate.now()
        if (year > now.year || (year == now.year && month >= now.monthValue)) return
        if (db.monthDao().get(profileId, year, month) != null) return
        val incomeTotal = db.incomeDao().totalFlow(profileId, year, month).first()
        val chargeTotal = db.chargeDao().totalFlow(profileId).first()
        db.monthDao().upsert(MonthEntity(profileId, year, month, incomeTotal, chargeTotal, 0L, closed = true))
    }

    fun incomes(profileId: Long, year: Int, month: Int): Flow<List<IncomeEntity>> =
        db.incomeDao().observe(profileId, year, month)

    fun incomeTotal(profileId: Long, year: Int, month: Int): Flow<Long> =
        db.incomeDao().totalFlow(profileId, year, month)

    suspend fun addIncome(income: IncomeEntity): Long = db.incomeDao().insert(income)

    suspend fun deleteIncome(income: IncomeEntity) = db.incomeDao().delete(income)

    fun charges(profileId: Long): Flow<List<ChargeEntity>> = db.chargeDao().observeAll(profileId)

    fun chargeTotal(profileId: Long): Flow<Long> = db.chargeDao().totalFlow(profileId)

    suspend fun addCharge(charge: ChargeEntity): Long = db.chargeDao().insert(charge)

    suspend fun updateCharge(charge: ChargeEntity) = db.chargeDao().update(charge)

    suspend fun deleteCharge(charge: ChargeEntity) = db.chargeDao().delete(charge)

    fun activeEnvelopes(profileId: Long): Flow<List<EnvelopeEntity>> = db.envelopeDao().observeActive(profileId)

    fun allEnvelopes(profileId: Long): Flow<List<EnvelopeEntity>> = db.envelopeDao().observeAll(profileId)

    suspend fun envelope(id: Long): EnvelopeEntity? = db.envelopeDao().get(id)

    suspend fun addEnvelope(envelope: EnvelopeEntity): Long = db.envelopeDao().insert(envelope)

    suspend fun updateEnvelope(envelope: EnvelopeEntity) = db.envelopeDao().update(envelope)

    suspend fun deleteEnvelope(envelope: EnvelopeEntity) = db.envelopeDao().delete(envelope)

    fun allocations(profileId: Long, year: Int, month: Int): Flow<List<AllocationEntity>> =
        db.allocationDao().observe(profileId, year, month)

    suspend fun setAllocations(profileId: Long, year: Int, month: Int, amounts: Map<Long, Long>) {
        db.allocationDao().deleteForMonth(profileId, year, month)
        amounts.forEach { (envelopeId, amount) ->
            if (amount > 0) {
                db.allocationDao().upsert(AllocationEntity(profileId, year, month, envelopeId, amount))
            }
        }
    }

    fun transfersOfMonth(profileId: Long, year: Int, month: Int): Flow<List<TransferEntity>> {
        val (start, end) = monthBounds(year, month)
        return db.transferDao().observeRange(profileId, start, end)
    }

    suspend fun addTransfer(transfer: TransferEntity): Long = db.transferDao().insert(transfer)

    suspend fun deleteTransfer(transfer: TransferEntity) = db.transferDao().delete(transfer)

    fun transactionsOfMonth(profileId: Long, year: Int, month: Int): Flow<List<TransactionEntity>> {
        val (start, end) = monthBounds(year, month)
        return db.transactionDao().observeRange(profileId, start, end)
    }

    fun recentTransactions(profileId: Long, limit: Int = 200): Flow<List<TransactionEntity>> =
        db.transactionDao().observeRecent(profileId, limit)

    fun searchTransactions(profileId: Long, query: String): Flow<List<TransactionEntity>> =
        db.transactionDao().search(profileId, query)

    fun monthFlowTotals(profileId: Long, year: Int, month: Int): Flow<MonthFlowTotals> {
        val (start, end) = monthBounds(year, month)
        return db.transactionDao().flowTotals(profileId, start, end)
    }

    suspend fun monthTotalsSnapshot(profileId: Long, year: Int, month: Int): MonthFlowTotals {
        val (start, end) = monthBounds(year, month)
        return db.transactionDao().getTotals(profileId, start, end)
    }

    fun spendByEnvelope(profileId: Long, year: Int, month: Int): Flow<List<EnvelopeSpend>> {
        val (start, end) = monthBounds(year, month)
        return db.transactionDao().spendByEnvelope(profileId, start, end)
    }

    suspend fun transactionsSnapshot(profileId: Long): List<TransactionEntity> =
        db.transactionDao().allForProfile(profileId)

    suspend fun addTransaction(transaction: TransactionEntity): Long = db.transactionDao().insert(transaction)

    suspend fun updateTransaction(transaction: TransactionEntity) = db.transactionDao().update(transaction)

    suspend fun deleteTransaction(transaction: TransactionEntity) = db.transactionDao().delete(transaction)

    fun allTotals(profileId: Long): Flow<List<com.merennevers.budget.data.db.MonthTotalsRow>> =
        db.transactionDao().observeAllTotals(profileId)

    fun categoryTotals(profileId: Long): Flow<List<com.merennevers.budget.data.db.CategoryTotalsRow>> =
        db.transactionDao().observeCategoryTotals(profileId)

    fun accountMonthly(profileId: Long): Flow<List<com.merennevers.budget.data.db.AccountMonthlyRow>> =
        db.transactionDao().observeAccountMonthly(profileId)

    fun savingsPlans(profileId: Long, year: Int, month: Int): Flow<List<com.merennevers.budget.data.db.SavingsPlanEntity>> =
        db.savingsPlanDao().observe(profileId, year, month)

    suspend fun setSavingsPlans(profileId: Long, year: Int, month: Int, amounts: Map<Long, Long>) {
        db.savingsPlanDao().deleteForMonth(profileId, year, month)
        amounts.forEach { (accountId, amount) ->
            if (amount > 0) {
                db.savingsPlanDao().upsert(com.merennevers.budget.data.db.SavingsPlanEntity(profileId, year, month, accountId, amount))
            }
        }
    }

    fun contributionsForAccount(profileId: Long, accountId: Long): Flow<Long> =
        db.transactionDao().contributionsForAccount(profileId, accountId)

    suspend fun addMovement(profileId: Long, accountId: Long, amount: Long, deposit: Boolean, note: String, epochDay: Long) {
        db.transactionDao().insert(
            TransactionEntity(
                profileId = profileId,
                epochDay = epochDay,
                amount = amount,
                type = if (deposit) TxType.EXPENSE else TxType.INCOME,
                accountId = accountId,
                note = note,
                paymentMethod = PaymentMethod.TRANSFER,
            )
        )
        db.accountDao().get(accountId)?.let { account ->
            db.accountDao().update(account.copy(balance = if (deposit) account.balance + amount else account.balance - amount))
        }
    }

    suspend fun adjustAccount(accountId: Long, delta: Long) {
        db.accountDao().get(accountId)?.let { account ->
            db.accountDao().update(account.copy(balance = account.balance + delta))
        }
    }

    fun expensePosts(profileId: Long): Flow<List<ExpensePostEntity>> = db.expensePostDao().observeAll(profileId)

    fun expensePostCategoryTotals(profileId: Long): Flow<List<com.merennevers.budget.data.db.PostCategoryTotalsRow>> =
        db.expensePostDao().observeCategoryTotals(profileId)

    fun expensePostTxTotals(profileId: Long): Flow<List<com.merennevers.budget.data.db.PostTxTotalsRow>> =
        db.transactionDao().observePostTxTotals(profileId)

    suspend fun addExpensePost(post: ExpensePostEntity): Long = db.expensePostDao().insert(post)

    suspend fun updateExpensePost(post: ExpensePostEntity) = db.expensePostDao().update(post)

    suspend fun deleteExpensePost(post: ExpensePostEntity) = db.expensePostDao().delete(post)

    fun accountTransactions(profileId: Long, accountId: Long): Flow<List<TransactionEntity>> =
        db.transactionDao().observeForAccount(profileId, accountId)

    suspend fun plannedMovementsTotal(profileId: Long, accountId: Long, year: Int, month: Int): Long {
        val (start, end) = monthBounds(year, month)
        return db.transactionDao().sumPlannedMovements(profileId, accountId, start, end)
    }

    fun accounts(profileId: Long): Flow<List<AccountEntity>> = db.accountDao().observeAll(profileId)

    fun accountFlow(id: Long): Flow<AccountEntity?> = db.accountDao().observe(id)

    fun totalWealth(profileId: Long): Flow<Long> = db.accountDao().totalBalanceFlow(profileId)

    suspend fun account(id: Long): AccountEntity? = db.accountDao().get(id)

    suspend fun addAccount(account: AccountEntity): Long = db.accountDao().insert(account)

    suspend fun updateAccount(account: AccountEntity) = db.accountDao().update(account)

    suspend fun deleteAccount(account: AccountEntity) = db.accountDao().delete(account)

    suspend fun deleteProfileCompletely(profileId: Long) {
        db.transactionDao().deleteAllForProfile(profileId)
        db.transferDao().deleteAllForProfile(profileId)
        db.allocationDao().deleteAllForProfile(profileId)
        db.envelopeDao().deleteAllForProfile(profileId)
        db.incomeDao().deleteAllForProfile(profileId)
        db.chargeDao().deleteAllForProfile(profileId)
        db.monthDao().deleteAllForProfile(profileId)
        db.savingsPlanDao().deleteAllForProfile(profileId)
        db.accountDao().deleteAllForProfile(profileId)
        db.expensePostDao().deleteAllForProfile(profileId)
        db.profileDao().get(profileId)?.let { db.profileDao().delete(it) }
    }

    companion object {
        fun monthBounds(year: Int, month: Int): Pair<Long, Long> {
            val start = LocalDate.of(year, month, 1)
            val end = start.withDayOfMonth(start.lengthOfMonth())
            return start.toEpochDay() to end.toEpochDay()
        }
    }
}
