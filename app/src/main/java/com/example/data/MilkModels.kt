package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class MilkSession(val label: String, val shortLabel: String) {
    MORNING("Morning", "AM"),
    EVENING("Evening", "PM"),
    FULL_DAY("Full Day", "Day");

    companion object {
        fun fromRaw(raw: String?): MilkSession =
            entries.firstOrNull { it.name == raw } ?: MORNING
    }
}

enum class PaymentMode(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    BANK("Bank");

    companion object {
        fun fromRaw(raw: String?): PaymentMode =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class LedgerFilter(val label: String) {
    ALL("All"),
    UNPAID("Balance Due"),
    PAID("Paid"),
    PAYMENTS("Payments")
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val defaultRatePerLiter: Double = 64.0,
    val dairyName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MilkEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val session: String = MilkSession.MORNING.name,
    val ratePerLiter: Double = 64.0,
    val amount: Double = 0.0,
    val liters: Double = 0.0,
    val paidAmount: Double = 0.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sessionEnum: MilkSession
        get() = MilkSession.fromRaw(session)

    val balanceAmount: Double
        get() = round2((amount - paidAmount).coerceAtLeast(0.0))

    val settled: Boolean
        get() = balanceAmount <= 0.009
}

@Keep
@IgnoreExtraProperties
data class MilkPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val monthKey: String = "",
    val amount: Double = 0.0,
    val mode: String = PaymentMode.CASH.name,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val modeEnum: PaymentMode
        get() = PaymentMode.fromRaw(mode)
}

data class LedgerSummary(
    val totalLiters: Double = 0.0,
    val totalBill: Double = 0.0,
    val entryPaidTotal: Double = 0.0,
    val extraPaymentsTotal: Double = 0.0,
    val totalPaid: Double = 0.0,
    val balance: Double = 0.0,
    val entryCount: Int = 0,
    val paymentCount: Int = 0
)

fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

fun round3(value: Double): Double = (value * 1000.0).roundToLong() / 1000.0

fun computeLitersFromAmount(amount: Double, ratePerLiter: Double): Double {
    if (amount <= 0.0 || ratePerLiter <= 0.0) return 0.0
    return round2(amount / ratePerLiter)
}

fun computeAmountFromLiters(liters: Double, ratePerLiter: Double): Double {
    if (liters <= 0.0 || ratePerLiter <= 0.0) return 0.0
    return round2(liters * ratePerLiter)
}

object LedgerFormat {
    private val currencyFormat = DecimalFormat("#,##0.##")
    private val literFormat = DecimalFormat("0.##")

    fun rupees(value: Double): String {
        val safe = if (abs(value) < 0.005) 0.0 else round2(value)
        return "₹${currencyFormat.format(safe)}"
    }

    fun liters(value: Double): String {
        val safe = if (abs(value) < 0.005) 0.0 else round2(value)
        return "${literFormat.format(safe)} L"
    }

    fun plainNumber(value: Double): String {
        val safe = if (abs(value) < 0.005) 0.0 else round2(value)
        return if (safe == safe.toLong().toDouble()) {
            safe.toLong().toString()
        } else {
            DecimalFormat("0.##").format(safe)
        }
    }

    fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date())

    fun monthKeyFromDateKey(dateKey: String): String =
        if (dateKey.length >= 7) dateKey.substring(0, 7) else currentMonthKey()

    fun dateKeyFromMillis(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

    fun millisFromDateKey(dateKey: String): Long {
        return try {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)?.time
                ?: System.currentTimeMillis()
        } catch (_: Exception) {
            System.currentTimeMillis()
        }
    }

    fun formatMonthLabel(monthKey: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM", Locale.US).parse(monthKey)
            if (parsed != null) {
                SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(parsed)
            } else {
                monthKey
            }
        } catch (_: Exception) {
            monthKey
        }
    }

    fun shiftMonth(monthKey: String, deltaMonths: Int): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(monthKey) ?: Date()
            val cal = Calendar.getInstance().apply {
                time = date
                add(Calendar.MONTH, deltaMonths)
            }
            parser.format(cal.time)
        } catch (_: Exception) {
            currentMonthKey()
        }
    }

    fun dayNumber(dateKey: String): String =
        if (dateKey.length == 10) dateKey.substring(8, 10) else "--"

    fun shortMonthAndDayOfWeek(dateKey: String): Pair<String, String> {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)
            if (parsed != null) {
                val mon = SimpleDateFormat("MMM", Locale.getDefault()).format(parsed).uppercase(Locale.getDefault())
                val dow = SimpleDateFormat("EEE", Locale.getDefault()).format(parsed)
                mon to dow
            } else {
                "" to ""
            }
        } catch (_: Exception) {
            "" to ""
        }
    }

    fun readableDate(dateKey: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)
            if (parsed != null) {
                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(parsed)
            } else {
                dateKey
            }
        } catch (_: Exception) {
            dateKey
        }
    }

    fun shortDate(dateKey: String): String {
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)
            if (parsed != null) {
                SimpleDateFormat("dd MMM", Locale.getDefault()).format(parsed)
            } else {
                dateKey
            }
        } catch (_: Exception) {
            dateKey
        }
    }
}
