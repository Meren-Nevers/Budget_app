package com.merennevers.budget.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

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
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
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
}
