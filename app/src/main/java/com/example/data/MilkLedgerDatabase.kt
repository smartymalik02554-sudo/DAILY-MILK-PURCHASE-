package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface MilkLedgerDao {
    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<UserSettings?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: UserSettings)

    @Query("SELECT * FROM milk_entries ORDER BY dateKey DESC, createdAtMillis DESC")
    fun observeEntries(): Flow<List<MilkEntry>>

    @Query("SELECT * FROM milk_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: String): MilkEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertEntry(entry: MilkEntry)

    @Query("UPDATE milk_entries SET paidAmount = :paidAmount, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateEntryPaidAmount(id: String, paidAmount: Double, updatedAtMillis: Long)

    @Query("DELETE FROM milk_entries WHERE id = :id")
    suspend fun deleteEntryById(id: String)

    @Query("SELECT * FROM milk_payments ORDER BY dateKey DESC, createdAtMillis DESC")
    fun observePayments(): Flow<List<MilkPayment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: MilkPayment)

    @Query("DELETE FROM milk_payments WHERE id = :id")
    suspend fun deletePaymentById(id: String)
}

@Database(
    entities = [UserSettings::class, MilkEntry::class, MilkPayment::class],
    version = 1,
    exportSchema = false
)
abstract class MilkLedgerDatabase : RoomDatabase() {
    abstract fun milkLedgerDao(): MilkLedgerDao

    companion object {
        @Volatile
        private var INSTANCE: MilkLedgerDatabase? = null

        fun getInstance(context: Context): MilkLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MilkLedgerDatabase::class.java,
                    "doodh_khata.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
