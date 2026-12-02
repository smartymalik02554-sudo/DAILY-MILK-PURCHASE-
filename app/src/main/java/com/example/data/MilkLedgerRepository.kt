package com.example.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class MilkLedgerRepository(
    private val dao: MilkLedgerDao
) {
    fun observeUserSettings(): Flow<UserSettings> =
        dao.observeSettings().map { it ?: UserSettings(id = 1, defaultRatePerLiter = 64.0, dairyName = "") }

    fun observeMilkEntries(): Flow<List<MilkEntry>> = dao.observeEntries()

    fun observePayments(): Flow<List<MilkPayment>> = dao.observePayments()

    suspend fun saveUserSettings(
        defaultRatePerLiter: Double,
        dairyName: String
    ): Result<Unit> {
        return try {
            val cleanRate = round2(defaultRatePerLiter)
            require(cleanRate > 0.0 && cleanRate <= 10000.0) {
                "Rate per liter must be between ₹1 and ₹10,000."
            }
            val cleanDairyName = dairyName.trim().take(80)
            dao.upsertSettings(
                UserSettings(
                    id = 1,
                    defaultRatePerLiter = cleanRate,
                    dairyName = cleanDairyName,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addMilkEntry(
        dateKey: String,
        session: MilkSession,
        ratePerLiter: Double,
        amount: Double,
        liters: Double,
        paidAmount: Double,
        note: String
    ): Result<Unit> {
        return try {
            val cleanRate = round2(ratePerLiter)
            val cleanAmount = round2(amount)
            val cleanLiters = round2(liters)
            val cleanPaid = round2(paidAmount.coerceAtLeast(0.0))
            val cleanNote = note.trim().take(200)
            val cleanDateKey = dateKey.trim()
            val monthKey = LedgerFormat.monthKeyFromDateKey(cleanDateKey)

            require(cleanDateKey.length == 10) { "Please pick a valid date." }
            require(cleanRate > 0.0 && cleanRate <= 10000.0) { "Rate must be between ₹1 and ₹10,000." }
            require(cleanAmount in 0.0..1000000.0) { "Amount is out of allowed range." }
            require(cleanLiters in 0.0..10000.0) { "Liters value is out of allowed range." }
            require(cleanPaid in 0.0..1000000.0) { "Paid amount is out of allowed range." }

            val now = System.currentTimeMillis()
            dao.upsertEntry(
                MilkEntry(
                    id = UUID.randomUUID().toString(),
                    dateKey = cleanDateKey,
                    monthKey = monthKey,
                    session = session.name,
                    ratePerLiter = cleanRate,
                    amount = cleanAmount,
                    liters = cleanLiters,
                    paidAmount = cleanPaid,
                    note = cleanNote,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateMilkEntry(
        entryId: String,
        dateKey: String,
        session: MilkSession,
        ratePerLiter: Double,
        amount: Double,
        liters: Double,
        paidAmount: Double,
        note: String
    ): Result<Unit> {
        return try {
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val cleanRate = round2(ratePerLiter)
            val cleanAmount = round2(amount)
            val cleanLiters = round2(liters)
            val cleanPaid = round2(paidAmount.coerceAtLeast(0.0))
            val cleanNote = note.trim().take(200)
            val cleanDateKey = dateKey.trim()
            val monthKey = LedgerFormat.monthKeyFromDateKey(cleanDateKey)

            require(cleanDateKey.length == 10) { "Please pick a valid date." }
            require(cleanRate > 0.0 && cleanRate <= 10000.0) { "Rate must be between ₹1 and ₹10,000." }
            require(cleanAmount in 0.0..1000000.0) { "Amount is out of allowed range." }
            require(cleanLiters in 0.0..10000.0) { "Liters value is out of allowed range." }
            require(cleanPaid in 0.0..1000000.0) { "Paid amount is out of allowed range." }

            val existing = dao.getEntryById(entryId)
            val now = System.currentTimeMillis()
            dao.upsertEntry(
                MilkEntry(
                    id = entryId,
                    dateKey = cleanDateKey,
                    monthKey = monthKey,
                    session = session.name,
                    ratePerLiter = cleanRate,
                    amount = cleanAmount,
                    liters = cleanLiters,
                    paidAmount = cleanPaid,
                    note = cleanNote,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markEntryPaid(entryId: String, paidAmount: Double): Result<Unit> {
        return try {
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val cleanPaid = round2(paidAmount.coerceAtLeast(0.0))
            require(cleanPaid in 0.0..1000000.0) { "Paid amount is out of allowed range." }
            dao.updateEntryPaidAmount(entryId, cleanPaid, System.currentTimeMillis())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteMilkEntry(entryId: String): Result<Unit> {
        return try {
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            dao.deleteEntryById(entryId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addPayment(
        dateKey: String,
        amount: Double,
        mode: PaymentMode,
        note: String
    ): Result<Unit> {
        return try {
            val cleanAmount = round2(amount)
            val cleanDateKey = dateKey.trim()
            val monthKey = LedgerFormat.monthKeyFromDateKey(cleanDateKey)
            val cleanNote = note.trim().take(200)

            require(cleanDateKey.length == 10) { "Please pick a valid payment date." }
            require(cleanAmount > 0.0 && cleanAmount <= 1000000.0) { "Payment amount must be greater than ₹0." }

            val now = System.currentTimeMillis()
            dao.upsertPayment(
                MilkPayment(
                    id = UUID.randomUUID().toString(),
                    dateKey = cleanDateKey,
                    monthKey = monthKey,
                    amount = cleanAmount,
                    mode = mode.name,
                    note = cleanNote,
                    createdAtMillis = now,
                    updatedAtMillis = now
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deletePayment(paymentId: String): Result<Unit> {
        return try {
            require(paymentId.isNotBlank()) { "Payment ID must not be blank." }
            dao.deletePaymentById(paymentId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
