package com.merennevers.budget.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY id")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY id")
    suspend fun all(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id")
    fun observe(id: Long): Flow<ProfileEntity?>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: Long): ProfileEntity?

    @Insert
    suspend fun insert(profile: ProfileEntity): Long

    @Update
    suspend fun update(profile: ProfileEntity)

    @Delete
    suspend fun delete(profile: ProfileEntity)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE profileId = :profileId")
    fun observe(profileId: Long): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE profileId = :profileId")
    suspend fun get(profileId: Long): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: SettingsEntity)

    @Query("SELECT * FROM settings")
    suspend fun all(): List<SettingsEntity>
}

@Dao
interface MonthDao {
    @Query("SELECT * FROM months WHERE profileId = :profileId ORDER BY year DESC, month DESC")
    fun observeAll(profileId: Long): Flow<List<MonthEntity>>

    @Query("SELECT * FROM months WHERE profileId = :profileId AND year = :year AND month = :month")
    fun observe(profileId: Long, year: Int, month: Int): Flow<MonthEntity?>

    @Query("SELECT * FROM months WHERE profileId = :profileId AND year = :year AND month = :month")
    suspend fun get(profileId: Long, year: Int, month: Int): MonthEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(month: MonthEntity)

    @Query("DELETE FROM months WHERE profileId = :profileId AND year = :year AND month = :month")
    suspend fun delete(profileId: Long, year: Int, month: Int)

    @Query("DELETE FROM months WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM months")
    suspend fun all(): List<MonthEntity>
}

@Dao
interface IncomeDao {
    @Query("SELECT * FROM incomes WHERE profileId = :profileId AND year = :year AND month = :month ORDER BY id")
    fun observe(profileId: Long, year: Int, month: Int): Flow<List<IncomeEntity>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM incomes WHERE profileId = :profileId AND year = :year AND month = :month")
    fun totalFlow(profileId: Long, year: Int, month: Int): Flow<Long>

    @Query("SELECT * FROM incomes WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<IncomeEntity>

    @Insert
    suspend fun insert(income: IncomeEntity): Long

    @Delete
    suspend fun delete(income: IncomeEntity)

    @Query("DELETE FROM incomes WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM incomes")
    suspend fun all(): List<IncomeEntity>
}

@Dao
interface ChargeDao {
    @Query("SELECT * FROM charges WHERE profileId = :profileId ORDER BY dayOfMonth")
    fun observeAll(profileId: Long): Flow<List<ChargeEntity>>

    @Query("SELECT COALESCE(SUM(amount), 0) FROM charges WHERE profileId = :profileId")
    fun totalFlow(profileId: Long): Flow<Long>

    @Query("SELECT * FROM charges WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<ChargeEntity>

    @Insert
    suspend fun insert(charge: ChargeEntity): Long

    @Update
    suspend fun update(charge: ChargeEntity)

    @Delete
    suspend fun delete(charge: ChargeEntity)

    @Query("DELETE FROM charges WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM charges")
    suspend fun all(): List<ChargeEntity>
}

@Dao
interface EnvelopeDao {
    @Query("SELECT * FROM envelopes WHERE profileId = :profileId AND archived = 0 ORDER BY name")
    fun observeActive(profileId: Long): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE profileId = :profileId ORDER BY archived, name")
    fun observeAll(profileId: Long): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE id = :id")
    suspend fun get(id: Long): EnvelopeEntity?

    @Query("SELECT * FROM envelopes WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<EnvelopeEntity>

    @Insert
    suspend fun insert(envelope: EnvelopeEntity): Long

    @Update
    suspend fun update(envelope: EnvelopeEntity)

    @Delete
    suspend fun delete(envelope: EnvelopeEntity)

    @Query("DELETE FROM envelopes WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM envelopes")
    suspend fun all(): List<EnvelopeEntity>
}

@Dao
interface AllocationDao {
    @Query("SELECT * FROM allocations WHERE profileId = :profileId AND year = :year AND month = :month")
    fun observe(profileId: Long, year: Int, month: Int): Flow<List<AllocationEntity>>

    @Query("SELECT * FROM allocations WHERE profileId = :profileId AND year = :year AND month = :month")
    suspend fun get(profileId: Long, year: Int, month: Int): List<AllocationEntity>

    @Query("SELECT * FROM allocations WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<AllocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(allocation: AllocationEntity)

    @Query("DELETE FROM allocations WHERE profileId = :profileId AND year = :year AND month = :month")
    suspend fun deleteForMonth(profileId: Long, year: Int, month: Int)

    @Query("DELETE FROM allocations WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM allocations")
    suspend fun all(): List<AllocationEntity>
}

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfers WHERE profileId = :profileId AND epochDay BETWEEN :startDay AND :endDay ORDER BY epochDay DESC")
    fun observeRange(profileId: Long, startDay: Long, endDay: Long): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<TransferEntity>

    @Insert
    suspend fun insert(transfer: TransferEntity): Long

    @Delete
    suspend fun delete(transfer: TransferEntity)

    @Query("DELETE FROM transfers WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM transfers")
    suspend fun all(): List<TransferEntity>
}

data class EnvelopeSpend(val envelopeId: Long, val total: Long)

data class MonthFlowTotals(val expenses: Long, val incomes: Long, val savings: Long)

data class MonthTotalsRow(val year: Int, val month: Int, val expenses: Long, val incomes: Long, val savings: Long)

data class CategoryTotalsRow(val year: Int, val month: Int, val category: String, val total: Long)

data class AccountMonthlyRow(val accountId: Long, val year: Int, val month: Int, val total: Long)

@Dao
interface TransactionDao {
    @Query(
        "SELECT * FROM transactions WHERE profileId = :profileId AND epochDay BETWEEN :startDay AND :endDay " +
            "ORDER BY epochDay DESC, id DESC"
    )
    fun observeRange(profileId: Long, startDay: Long, endDay: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE profileId = :profileId ORDER BY epochDay DESC, id DESC LIMIT :limit")
    fun observeRecent(profileId: Long, limit: Int = 200): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE profileId = :profileId AND note LIKE '%' || :query || '%' " +
            "ORDER BY epochDay DESC, id DESC"
    )
    fun search(profileId: Long, query: String): Flow<List<TransactionEntity>>

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'EXPENSE' AND accountId IS NULL THEN amount ELSE 0 END), 0) AS expenses, " +
            "COALESCE(SUM(CASE WHEN type = 'INCOME' AND accountId IS NULL THEN amount ELSE 0 END), 0) AS incomes, " +
            "COALESCE(SUM(CASE WHEN accountId IS NOT NULL AND type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS savings " +
            "FROM transactions WHERE profileId = :profileId AND epochDay BETWEEN :startDay AND :endDay"
    )
    fun flowTotals(profileId: Long, startDay: Long, endDay: Long): Flow<MonthFlowTotals>

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'EXPENSE' AND accountId IS NULL THEN amount ELSE 0 END), 0) AS expenses, " +
            "COALESCE(SUM(CASE WHEN type = 'INCOME' AND accountId IS NULL THEN amount ELSE 0 END), 0) AS incomes, " +
            "COALESCE(SUM(CASE WHEN accountId IS NOT NULL AND type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS savings " +
            "FROM transactions WHERE profileId = :profileId AND epochDay BETWEEN :startDay AND :endDay"
    )
    suspend fun getTotals(profileId: Long, startDay: Long, endDay: Long): MonthFlowTotals

    @Query(
        "SELECT envelopeId, COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE -amount END), 0) AS total FROM transactions " +
            "WHERE profileId = :profileId AND envelopeId IS NOT NULL " +
            "AND epochDay BETWEEN :startDay AND :endDay GROUP BY envelopeId"
    )
    fun spendByEnvelope(profileId: Long, startDay: Long, endDay: Long): Flow<List<EnvelopeSpend>>

    @Query(
        "SELECT COALESCE(SUM(amount), 0) FROM transactions WHERE profileId = :profileId AND accountId = :accountId"
    )
    fun contributionsForAccount(profileId: Long, accountId: Long): Flow<Long>

    @Query("SELECT * FROM transactions WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM transactions")
    suspend fun all(): List<TransactionEntity>

    @Query(
        "SELECT CAST(strftime('%Y', epochDay * 86400, 'unixepoch') AS INTEGER) AS year, " +
            "CAST(strftime('%m', epochDay * 86400, 'unixepoch') AS INTEGER) AS month, " +
            "COALESCE(SUM(CASE WHEN type = 'EXPENSE' AND accountId IS NULL THEN amount ELSE 0 END), 0) AS expenses, " +
            "COALESCE(SUM(CASE WHEN type = 'INCOME' AND accountId IS NULL THEN amount ELSE 0 END), 0) AS incomes, " +
            "COALESCE(SUM(CASE WHEN accountId IS NOT NULL AND type = 'EXPENSE' THEN amount ELSE 0 END), 0) AS savings " +
            "FROM transactions WHERE profileId = :profileId GROUP BY year, month ORDER BY year, month"
    )
    fun observeAllTotals(profileId: Long): Flow<List<MonthTotalsRow>>

    @Query(
        "SELECT CAST(strftime('%Y', t.epochDay * 86400, 'unixepoch') AS INTEGER) AS year, " +
            "CAST(strftime('%m', t.epochDay * 86400, 'unixepoch') AS INTEGER) AS month, " +
            "COALESCE(p.category, e.category, 'divers') AS category, " +
            "COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amount ELSE -t.amount END), 0) AS total " +
            "FROM transactions t " +
            "LEFT JOIN expense_posts p ON p.id = t.expensePostId " +
            "LEFT JOIN envelopes e ON e.id = t.envelopeId " +
            "WHERE t.profileId = :profileId AND (t.envelopeId IS NOT NULL OR t.expensePostId IS NOT NULL) " +
            "GROUP BY year, month, COALESCE(p.category, e.category, 'divers') ORDER BY year, month"
    )
    fun observeCategoryTotals(profileId: Long): Flow<List<CategoryTotalsRow>>

    @Query(
        "SELECT CAST(strftime('%Y', epochDay * 86400, 'unixepoch') AS INTEGER) AS year, " +
            "CAST(strftime('%m', epochDay * 86400, 'unixepoch') AS INTEGER) AS month, " +
            "expensePostId AS postId, COALESCE(SUM(amount), 0) AS total " +
            "FROM transactions WHERE profileId = :profileId AND type = 'EXPENSE' AND expensePostId IS NOT NULL " +
            "GROUP BY year, month, postId ORDER BY year DESC, month DESC"
    )
    fun observePostTxTotals(profileId: Long): Flow<List<PostTxTotalsRow>>

    @Query(
        "SELECT * FROM transactions WHERE profileId = :profileId AND accountId = :accountId " +
            "ORDER BY epochDay DESC, id DESC"
    )
    fun observeForAccount(profileId: Long, accountId: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE -amount END), 0) FROM transactions " +
            "WHERE profileId = :profileId AND accountId = :accountId " +
            "AND note = 'Versement planifi\u00e9' AND epochDay BETWEEN :startDay AND :endDay"
    )
    suspend fun sumPlannedMovements(profileId: Long, accountId: Long, startDay: Long, endDay: Long): Long

    @Query(
        "SELECT accountId, CAST(strftime('%Y', epochDay * 86400, 'unixepoch') AS INTEGER) AS year, " +
            "CAST(strftime('%m', epochDay * 86400, 'unixepoch') AS INTEGER) AS month, " +
            "COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount ELSE -amount END), 0) AS total " +
            "FROM transactions WHERE profileId = :profileId AND accountId IS NOT NULL " +
            "GROUP BY accountId, year, month ORDER BY year, month"
    )
    fun observeAccountMonthly(profileId: Long): Flow<List<AccountMonthlyRow>>
}

@Dao
interface SavingsPlanDao {
    @Query("SELECT * FROM savings_plans WHERE profileId = :profileId AND year = :year AND month = :month")
    fun observe(profileId: Long, year: Int, month: Int): Flow<List<SavingsPlanEntity>>

    @Query("SELECT * FROM savings_plans WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<SavingsPlanEntity>

    @Query("SELECT * FROM savings_plans")
    suspend fun all(): List<SavingsPlanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(plan: SavingsPlanEntity)

    @Query("DELETE FROM savings_plans WHERE profileId = :profileId AND year = :year AND month = :month")
    suspend fun deleteForMonth(profileId: Long, year: Int, month: Int)

    @Query("DELETE FROM savings_plans WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)
}

data class PostCategoryTotalsRow(val year: Int, val month: Int, val category: String, val total: Long)

data class PostTxTotalsRow(val year: Int, val month: Int, val postId: Long, val total: Long)

@Dao
interface ExpensePostDao {
    @Query("SELECT * FROM expense_posts WHERE profileId = :profileId ORDER BY epochDay DESC, id DESC")
    fun observeAll(profileId: Long): Flow<List<ExpensePostEntity>>

    @Query("SELECT * FROM expense_posts WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<ExpensePostEntity>

    @Insert
    suspend fun insert(post: ExpensePostEntity): Long

    @Update
    suspend fun update(post: ExpensePostEntity)

    @Delete
    suspend fun delete(post: ExpensePostEntity)

    @Query("DELETE FROM expense_posts WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM expense_posts")
    suspend fun all(): List<ExpensePostEntity>

    @Query(
        "SELECT CAST(strftime('%Y', t.epochDay * 86400, 'unixepoch') AS INTEGER) AS year, " +
            "CAST(strftime('%m', t.epochDay * 86400, 'unixepoch') AS INTEGER) AS month, " +
            "p.category AS category, COALESCE(SUM(t.amount), 0) AS total " +
            "FROM transactions t JOIN expense_posts p ON p.id = t.expensePostId " +
            "WHERE t.profileId = :profileId AND t.type = 'EXPENSE' " +
            "GROUP BY year, month, p.category ORDER BY year DESC, month DESC"
    )
    fun observeCategoryTotals(profileId: Long): Flow<List<PostCategoryTotalsRow>>
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE profileId = :profileId ORDER BY id")
    fun observeAll(profileId: Long): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observe(id: Long): Flow<AccountEntity?>

    @Query("SELECT COALESCE(SUM(balance), 0) FROM accounts WHERE profileId = :profileId")
    fun totalBalanceFlow(profileId: Long): Flow<Long>

    @Query("SELECT * FROM accounts WHERE profileId = :profileId")
    suspend fun allForProfile(profileId: Long): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun get(id: Long): AccountEntity?

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    @Delete
    suspend fun delete(account: AccountEntity)

    @Query("DELETE FROM accounts WHERE profileId = :profileId")
    suspend fun deleteAllForProfile(profileId: Long)

    @Query("SELECT * FROM accounts")
    suspend fun all(): List<AccountEntity>
}
