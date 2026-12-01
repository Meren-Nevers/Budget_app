package com.merennevers.budget.di

import android.content.Context
import androidx.room.Room
import com.merennevers.budget.data.crypto.CryptoManager
import com.merennevers.budget.data.db.AppDatabase
import com.merennevers.budget.data.exporter.ExportService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideCryptoManager(@ApplicationContext context: Context): CryptoManager = CryptoManager(context)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, cryptoManager: CryptoManager): AppDatabase {
        val passphrase = cryptoManager.getOrCreateDbPassphrase()
        val factory = SupportFactory(SQLiteDatabase.getBytes(passphrase.toCharArray()))
        return Room.databaseBuilder(context, AppDatabase::class.java, "budget.db")
            .openHelperFactory(factory)
            .fallbackToDestructiveMigration()
            .build()
    }

    @Provides
    @Singleton
    fun provideExportService(db: AppDatabase): ExportService = ExportService(db)
}
