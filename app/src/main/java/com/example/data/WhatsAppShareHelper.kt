package com.example.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object WhatsAppShareHelper {

    fun buildMonthlyLedgerText(
        periodLabel: String,
        dairyName: String,
        defaultRate: Double,
        summary: LedgerSummary,
        entries: List<MilkEntry>,
        payments: List<MilkPayment>
    ): String {
        return buildString {
            appendLine("🥛 *Doodh Khata — $periodLabel*")
            if (dairyName.isNotBlank()) {
                appendLine("🏪 Dairy: *$dairyName*")
            }
            appendLine("🏷️ Current Rate: *${LedgerFormat.rupees(defaultRate)}/L*")
            appendLine("━━━━━━━━━━━━━━━━━━")
            appendLine("📊 *Hisab Summary*")
            appendLine("• Total Milk: *${LedgerFormat.liters(summary.totalLiters)}*")
            appendLine("• Total Bill: *${LedgerFormat.rupees(summary.totalBill)}*")
            appendLine("• Total Paid: *${LedgerFormat.rupees(summary.totalPaid)}*")
            when {
                summary.balance > 0.009 -> {
                    appendLine("• *Balance (Baki): ${LedgerFormat.rupees(summary.balance)}*")
                }
                summary.balance < -0.009 -> {
                    appendLine("• *Advance Paid: ${LedgerFormat.rupees(-summary.balance)}*")
                }
                else -> {
                    appendLine("• *Status: Full Settled ✓*")
                }
            }

            if (entries.isNotEmpty()) {
                appendLine("━━━━━━━━━━━━━━━━━━")
                appendLine("📅 *Daily Milk Entries (${entries.size})*")
                entries.sortedBy { it.dateKey }.forEach { entry ->
                    val statusText = when {
                        entry.settled -> "Paid ✓"
                        entry.paidAmount > 0.009 ->
                            "Paid ${LedgerFormat.rupees(entry.paidAmount)}, Baki ${LedgerFormat.rupees(entry.balanceAmount)}"
                        else -> "Baki ${LedgerFormat.rupees(entry.balanceAmount)}"
                    }
                    val notePart = if (entry.note.isNotBlank()) " [${entry.note}]" else ""
                    appendLine(
                        "• ${LedgerFormat.shortDate(entry.dateKey)} (${entry.sessionEnum.shortLabel}): " +
                            "${LedgerFormat.liters(entry.liters)} @ ${LedgerFormat.rupees(entry.ratePerLiter)} = " +
                            "*${LedgerFormat.rupees(entry.amount)}* | $statusText$notePart"
                    )
                }
            }

            if (payments.isNotEmpty()) {
                appendLine("━━━━━━━━━━━━━━━━━━")
                appendLine("💰 *Extra Payments (${payments.size})*")
                payments.sortedBy { it.dateKey }.forEach { payment ->
                    val notePart = if (payment.note.isNotBlank()) " — ${payment.note}" else ""
                    appendLine(
                        "• ${LedgerFormat.shortDate(payment.dateKey)} (${payment.modeEnum.label}): " +
                            "*${LedgerFormat.rupees(payment.amount)}*$notePart"
                    )
                }
            }
            appendLine("━━━━━━━━━━━━━━━━━━")
            append("Sent via Doodh Khata")
        }
    }

    fun buildSingleEntryText(entry: MilkEntry, dairyName: String): String {
        return buildString {
            appendLine("🥛 *Doodh Khata — Daily Entry*")
            if (dairyName.isNotBlank()) {
                appendLine("🏪 Dairy: *$dairyName*")
            }
            appendLine("📅 Date: *${LedgerFormat.readableDate(entry.dateKey)}* (${entry.sessionEnum.label})")
            appendLine("🏷️ Rate: ${LedgerFormat.rupees(entry.ratePerLiter)}/L")
            appendLine("🧴 Quantity: *${LedgerFormat.liters(entry.liters)}*")
            appendLine("💵 Amount: *${LedgerFormat.rupees(entry.amount)}*")
            appendLine("✅ Paid: ${LedgerFormat.rupees(entry.paidAmount)}")
            if (entry.balanceAmount > 0.009) {
                appendLine("⏳ *Balance (Baki): ${LedgerFormat.rupees(entry.balanceAmount)}*")
            } else {
                appendLine("✨ *Status: Full Paid ✓*")
            }
            if (entry.note.isNotBlank()) {
                appendLine("📝 Note: ${entry.note}")
            }
        }
    }

    fun shareOnWhatsApp(context: Context, message: String) {
        val targetPackage = findInstalledWhatsAppPackage(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (targetPackage != null) {
                context.startActivity(sendIntent)
            } else {
                val chooser = Intent.createChooser(sendIntent, "Share Milk Ledger on WhatsApp").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            val chooser = Intent.createChooser(fallback, "Share Milk Ledger").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun findInstalledWhatsAppPackage(context: Context): String? {
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        val pm = context.packageManager
        for (pkg in candidates) {
            val installed = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, 0)
                }
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
            if (installed) return pkg
        }
        return null
    }
}
