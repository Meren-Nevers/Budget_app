package com.merennevers.budget.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun txTypeToString(value: TxType): String = value.name

    @TypeConverter
    fun stringToTxType(value: String): TxType = TxType.valueOf(value)

    @TypeConverter
    fun paymentMethodToString(value: PaymentMethod): String = value.name

    @TypeConverter
    fun stringToPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter
    fun accountTypeToString(value: AccountType): String = value.name

    @TypeConverter
    fun stringToAccountType(value: String): AccountType = AccountType.valueOf(value)
}

@Database(
    entities = [
        ProfileEntity::class,
        SettingsEntity::class,
        MonthEntity::class,
        IncomeEntity::class,
        ChargeEntity::class,
        EnvelopeEntity::class,
        AllocationEntity::class,
        TransferEntity::class,
        TransactionEntity::class,
        SavingsPlanEntity::class,
        AccountEntity::class,
        ExpensePostEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS savings_plans (" +
                        "profileId INTEGER NOT NULL, year INTEGER NOT NULL, month INTEGER NOT NULL, " +
                        "accountId INTEGER NOT NULL, amount INTEGER NOT NULL, " +
                        "PRIMARY KEY(profileId, year, month, accountId))"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS expense_posts (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "profileId INTEGER NOT NULL, epochDay INTEGER NOT NULL, " +
                        "label TEXT NOT NULL, amount INTEGER NOT NULL, category TEXT NOT NULL)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN expensePostId INTEGER")
            }
        }
    }
    abstract fun profileDao(): ProfileDao
    abstract fun settingsDao(): SettingsDao
    abstract fun monthDao(): MonthDao
    abstract fun incomeDao(): IncomeDao
    abstract fun chargeDao(): ChargeDao
    abstract fun envelopeDao(): EnvelopeDao
    abstract fun allocationDao(): AllocationDao
    abstract fun transferDao(): TransferDao
    abstract fun transactionDao(): TransactionDao
    abstract fun savingsPlanDao(): SavingsPlanDao
    abstract fun accountDao(): AccountDao
    abstract fun expensePostDao(): ExpensePostDao
}
