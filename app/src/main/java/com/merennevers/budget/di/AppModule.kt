package com.merennevers.budget.di

import android.content.Context
import android.util.Log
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
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private const val DB_NAME = "budget.db"

    @Provides
    @Singleton
    fun provideCryptoManager(@ApplicationContext context: Context): CryptoManager = CryptoManager(context)

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context, cryptoManager: CryptoManager): AppDatabase {
        val passphrase = cryptoManager.getOrCreateDbPassphrase()
        deleteDatabaseIfKeyMismatch(context, passphrase)
        val factory = SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8))
        return Room.databaseBuilder(context, AppDatabase::class.java, DB_NAME)
            .openHelperFactory(factory)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .fallbackToDestructiveMigration()
            .build()
    }

    private fun deleteDatabaseIfKeyMismatch(context: Context, passphrase: String) {
        val dbFile = context.getDatabasePath(DB_NAME)
        if (!dbFile.exists()) return
        runCatching {
            SQLiteDatabase.openOrCreateDatabase(dbFile, passphrase, null, null, null).close()
        }.onFailure { error ->
            Log.w("AppModule", "Base illisible avec la cle courante (${error.message}), suppression et recreation", error)
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                File(dbFile.absolutePath + suffix).delete()
            }
        }
    }

    @Provides
    @Singleton
    fun provideExportService(db: AppDatabase): ExportService = ExportService(db)
}
