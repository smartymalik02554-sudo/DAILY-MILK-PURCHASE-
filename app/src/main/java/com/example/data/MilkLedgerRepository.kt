package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MilkLedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDocRef(uid: String) = db.collection("users").document(uid)

    private fun entriesCollection(uid: String) =
        userDocRef(uid).collection("milkEntries")

    private fun paymentsCollection(uid: String) =
        userDocRef(uid).collection("payments")

    fun observeUserSettings(userId: String): Flow<UserSettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid"
        emitAll(
            userDocRef(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserSettings::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: UserSettings(userId = uid)
                    } else {
                        UserSettings(userId = uid, defaultRatePerLiter = 64.0, dairyName = "")
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMilkEntries(userId: String): Flow<List<MilkEntry>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/milkEntries"
        emitAll(
            entriesCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MilkEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<MilkEntry> { it.dateKey }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePayments(userId: String): Flow<List<MilkPayment>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val path = "users/$uid/payments"
        emitAll(
            paymentsCollection(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MilkPayment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<MilkPayment> { it.dateKey }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserSettings(
        defaultRatePerLiter: Double,
        dairyName: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanRate = round2(defaultRatePerLiter)
            require(cleanRate > 0.0 && cleanRate <= 10000.0) {
                "Rate per liter must be between ₹1 and ₹10,000."
            }
            val cleanDairyName = dairyName.trim().take(80)
            val docRef = userDocRef(uid)
            docPath = docRef.path
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updatePayload = mapOf<String, Any>(
                    "defaultRatePerLiter" to cleanRate,
                    "dairyName" to cleanDairyName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            } else {
                val createPayload = mapOf<String, Any>(
                    "userId" to uid,
                    "defaultRatePerLiter" to cleanRate,
                    "dairyName" to cleanDairyName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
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
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/milkEntries"
        return try {
            val uid = requireUserId()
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

            val docRef = entriesCollection(uid).document()
            docPath = docRef.path

            val rawMap: Map<String, Any?> = mapOf(
                "userId" to uid,
                "dateKey" to cleanDateKey,
                "monthKey" to monthKey,
                "session" to session.name,
                "ratePerLiter" to cleanRate,
                "amount" to cleanAmount,
                "liters" to cleanLiters,
                "paidAmount" to cleanPaid,
                "note" to cleanNote.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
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
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/milkEntries/$entryId"
        return try {
            val uid = requireUserId()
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

            val docRef = entriesCollection(uid).document(entryId)
            docPath = docRef.path

            val updatePayload = mapOf<String, Any>(
                "dateKey" to cleanDateKey,
                "monthKey" to monthKey,
                "session" to session.name,
                "ratePerLiter" to cleanRate,
                "amount" to cleanAmount,
                "liters" to cleanLiters,
                "paidAmount" to cleanPaid,
                "note" to cleanNote,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updatePayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markEntryPaid(entryId: String, paidAmount: Double): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/milkEntries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val cleanPaid = round2(paidAmount.coerceAtLeast(0.0))
            require(cleanPaid in 0.0..1000000.0) { "Paid amount is out of allowed range." }

            val docRef = entriesCollection(uid).document(entryId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "paidAmount" to cleanPaid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMilkEntry(entryId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/milkEntries/$entryId"
        return try {
            val uid = requireUserId()
            require(entryId.isNotBlank()) { "Entry ID must not be blank." }
            val docRef = entriesCollection(uid).document(entryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addPayment(
        dateKey: String,
        amount: Double,
        mode: PaymentMode,
        note: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/payments"
        return try {
            val uid = requireUserId()
            val cleanAmount = round2(amount)
            val cleanDateKey = dateKey.trim()
            val monthKey = LedgerFormat.monthKeyFromDateKey(cleanDateKey)
            val cleanNote = note.trim().take(200)

            require(cleanDateKey.length == 10) { "Please pick a valid payment date." }
            require(cleanAmount > 0.0 && cleanAmount <= 1000000.0) { "Payment amount must be greater than ₹0." }

            val docRef = paymentsCollection(uid).document()
            docPath = docRef.path

            val rawMap: Map<String, Any?> = mapOf(
                "userId" to uid,
                "dateKey" to cleanDateKey,
                "monthKey" to monthKey,
                "amount" to cleanAmount,
                "mode" to mode.name,
                "note" to cleanNote.ifBlank { null },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            val payload = rawMap.filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePayment(paymentId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/payments/$paymentId"
        return try {
            val uid = requireUserId()
            require(paymentId.isNotBlank()) { "Payment ID must not be blank." }
            val docRef = paymentsCollection(uid).document(paymentId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
