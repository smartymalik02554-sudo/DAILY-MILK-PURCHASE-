package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LedgerFormat
import com.example.data.MilkEntry
import com.example.data.MilkSession
import com.example.data.computeAmountFromLiters
import com.example.data.computeLitersFromAmount
import com.example.data.round2
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoStyles

private enum class ActiveCalcField { AMOUNT, LITERS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorSheet(
    existingEntry: MilkEntry?,
    defaultRate: Double,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        dateKey: String,
        session: MilkSession,
        ratePerLiter: Double,
        amount: Double,
        liters: Double,
        paidAmount: Double,
        note: String
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ledgerColors = LocalLedgerColors.current

    var dateKey by remember(existingEntry) {
        mutableStateOf(existingEntry?.dateKey?.takeIf { it.length == 10 } ?: LedgerFormat.todayDateKey())
    }
    var session by remember(existingEntry) {
        mutableStateOf(existingEntry?.sessionEnum ?: MilkSession.MORNING)
    }
    var rateText by remember(existingEntry, defaultRate) {
        mutableStateOf(LedgerFormat.plainNumber(existingEntry?.ratePerLiter ?: defaultRate))
    }
    var amountText by remember(existingEntry) {
        mutableStateOf(
            if (existingEntry != null && existingEntry.amount > 0.0) {
                LedgerFormat.plainNumber(existingEntry.amount)
            } else {
                ""
            }
        )
    }
    var litersText by remember(existingEntry) {
        mutableStateOf(
            if (existingEntry != null && existingEntry.liters > 0.0) {
                LedgerFormat.plainNumber(existingEntry.liters)
            } else {
                ""
            }
        )
    }
    var paidText by remember(existingEntry) {
        mutableStateOf(
            if (existingEntry != null && existingEntry.paidAmount > 0.0) {
                LedgerFormat.plainNumber(existingEntry.paidAmount)
            } else {
                "0"
            }
        )
    }
    var noteText by remember(existingEntry) {
        mutableStateOf(existingEntry?.note ?: "")
    }
    var lastDriver by remember { mutableStateOf(ActiveCalcField.AMOUNT) }
    var paidLinkedToFull by remember(existingEntry) {
        mutableStateOf(
            existingEntry != null && existingEntry.amount > 0.0 && existingEntry.settled
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedRate = rateText.toDoubleOrNull() ?: 0.0
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val parsedLiters = litersText.toDoubleOrNull() ?: 0.0
    val parsedPaid = paidText.toDoubleOrNull() ?: 0.0
    val liveBalance = round2((parsedAmount - parsedPaid).coerceAtLeast(0.0))

    fun applyAmountChange(newAmountStr: String) {
        val cleaned = sanitizeDecimalInput(newAmountStr)
        amountText = cleaned
        lastDriver = ActiveCalcField.AMOUNT
        validationError = null
        val amt = cleaned.toDoubleOrNull()
        val rate = rateText.toDoubleOrNull()
        if (amt != null && amt > 0.0 && rate != null && rate > 0.0) {
            val calcLiters = computeLitersFromAmount(amt, rate)
            litersText = LedgerFormat.plainNumber(calcLiters)
            if (paidLinkedToFull) {
                paidText = LedgerFormat.plainNumber(amt)
            }
        } else if (cleaned.isEmpty()) {
            litersText = ""
            if (paidLinkedToFull) paidText = "0"
        }
    }

    fun applyLitersChange(newLitersStr: String) {
        val cleaned = sanitizeDecimalInput(newLitersStr)
        litersText = cleaned
        lastDriver = ActiveCalcField.LITERS
        validationError = null
        val ltr = cleaned.toDoubleOrNull()
        val rate = rateText.toDoubleOrNull()
        if (ltr != null && ltr > 0.0 && rate != null && rate > 0.0) {
            val calcAmt = computeAmountFromLiters(ltr, rate)
            amountText = LedgerFormat.plainNumber(calcAmt)
            if (paidLinkedToFull) {
                paidText = LedgerFormat.plainNumber(calcAmt)
            }
        } else if (cleaned.isEmpty()) {
            amountText = ""
            if (paidLinkedToFull) paidText = "0"
        }
    }

    fun applyRateChange(newRateStr: String) {
        val cleaned = sanitizeDecimalInput(newRateStr)
        rateText = cleaned
        validationError = null
        val rate = cleaned.toDoubleOrNull() ?: return
        if (rate <= 0.0) return
        if (lastDriver == ActiveCalcField.AMOUNT) {
            val amt = amountText.toDoubleOrNull()
            if (amt != null && amt > 0.0) {
                litersText = LedgerFormat.plainNumber(computeLitersFromAmount(amt, rate))
            }
        } else {
            val ltr = litersText.toDoubleOrNull()
            if (ltr != null && ltr > 0.0) {
                val calcAmt = computeAmountFromLiters(ltr, rate)
                amountText = LedgerFormat.plainNumber(calcAmt)
                if (paidLinkedToFull) {
                    paidText = LedgerFormat.plainNumber(calcAmt)
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = LedgerFormat.millisFromDateKey(dateKey)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dateKey = LedgerFormat.dateKeyFromMillis(millis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (existingEntry == null) "Add Daily Milk Entry" else "Edit Milk Entry",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Enter ₹ amount — liters auto-convert from rate",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close editor"
                    )
                }
            }

            // Date & Rate Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1.1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showDatePicker = true }
                        .testTag("entry_date_button"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "Select date",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = LedgerFormat.readableDate(dateKey),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = rateText,
                    onValueChange = { applyRateChange(it) },
                    label = { Text("Rate (₹/L)") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("entry_rate_input")
                )
            }

            // Session Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MilkSession.entries.forEach { option ->
                    FilterChip(
                        selected = session == option,
                        onClick = { session = option },
                        label = { Text(option.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("session_chip_${option.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            // Highlighted Bidirectional Amount <-> Liters Conversion Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { applyAmountChange(it) },
                            label = { Text("Amount (₹)") },
                            prefix = { Text("₹") },
                            singleLine = true,
                            textStyle = MonoStyles.CardAmount,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entry_amount_input")
                        )

                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Auto converts between rupees and liters",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )

                        OutlinedTextField(
                            value = litersText,
                            onValueChange = { applyLitersChange(it) },
                            label = { Text("Auto Liters") },
                            suffix = { Text("L") },
                            singleLine = true,
                            textStyle = MonoStyles.CardAmount,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entry_liters_input")
                        )
                    }

                    // Live Auto-Conversion Formula Pill
                    if (parsedAmount > 0.0 && parsedRate > 0.0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.WaterDrop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${LedgerFormat.rupees(parsedAmount)} ÷ ${LedgerFormat.rupees(parsedRate)}/L",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "= ${LedgerFormat.liters(parsedLiters)}",
                                style = MonoStyles.MediumFigure,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // Quick ₹ Amount Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(50.0, 70.0, 100.0, 150.0, 200.0).forEach { quickAmt ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        applyAmountChange(LedgerFormat.plainNumber(quickAmt))
                                    }
                            ) {
                                Text(
                                    text = "₹${quickAmt.toInt()}",
                                    style = MonoStyles.SmallFigure,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                        listOf(0.5, 1.0, 1.5, 2.0).forEach { quickLtr ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        applyLitersChange(LedgerFormat.plainNumber(quickLtr))
                                    }
                            ) {
                                Text(
                                    text = "${LedgerFormat.plainNumber(quickLtr)} L",
                                    style = MonoStyles.SmallFigure,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Paid & Balance Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, ledgerColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Paid & Balance",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (paidLinkedToFull && parsedAmount > 0.0) {
                                    ledgerColors.paid
                                } else {
                                    ledgerColors.paidContainer
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        paidLinkedToFull = true
                                        paidText = if (parsedAmount > 0.0) {
                                            LedgerFormat.plainNumber(parsedAmount)
                                        } else {
                                            "0"
                                        }
                                    }
                                    .testTag("entry_full_paid_chip")
                            ) {
                                Text(
                                    text = "Full Paid",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (paidLinkedToFull && parsedAmount > 0.0) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        ledgerColors.paid
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (!paidLinkedToFull && parsedPaid <= 0.0) {
                                    ledgerColors.due
                                } else {
                                    ledgerColors.dueContainer
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        paidLinkedToFull = false
                                        paidText = "0"
                                    }
                                    .testTag("entry_unpaid_chip")
                            ) {
                                Text(
                                    text = "Unpaid (₹0)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!paidLinkedToFull && parsedPaid <= 0.0) {
                                        MaterialTheme.colorScheme.onError
                                    } else {
                                        ledgerColors.due
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = paidText,
                            onValueChange = { raw ->
                                paidLinkedToFull = false
                                paidText = sanitizeDecimalInput(raw)
                                validationError = null
                            },
                            label = { Text("Paid Now (₹)") },
                            prefix = { Text("₹") },
                            singleLine = true,
                            textStyle = MonoStyles.MediumFigure,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entry_paid_input")
                        )

                        // Live Balance Pill
                        val isSettled = parsedAmount > 0.0 && liveBalance <= 0.009
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSettled) ledgerColors.paidContainer else ledgerColors.dueContainer
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (isSettled) "Status" else "Balance (Baki)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSettled) ledgerColors.paid else ledgerColors.due
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isSettled) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = ledgerColors.paid,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = if (isSettled) "Paid ✓" else LedgerFormat.rupees(liveBalance),
                                        style = MonoStyles.MediumFigure,
                                        color = if (isSettled) ledgerColors.paid else ledgerColors.due
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Optional Note
            OutlinedTextField(
                value = noteText,
                onValueChange = { if (it.length <= 200) noteText = it },
                label = { Text("Note (optional, e.g., Buffalo milk, extra)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("entry_note_input")
            )

            if (validationError != null) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = ledgerColors.due
                )
            }

            // Save & Optional Delete Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existingEntry != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(existingEntry.id) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("entry_delete_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ledgerColors.due.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ledgerColors.due)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete entry",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        val rate = rateText.toDoubleOrNull()
                        val amt = amountText.toDoubleOrNull()
                        val ltr = litersText.toDoubleOrNull()
                        val paid = paidText.toDoubleOrNull() ?: 0.0

                        when {
                            rate == null || rate <= 0.0 || rate > 10000.0 -> {
                                validationError = "Enter a valid rate per liter (₹1 - ₹10,000)."
                            }
                            amt == null || amt <= 0.0 || amt > 1000000.0 -> {
                                validationError = "Enter a valid milk purchase amount."
                            }
                            ltr == null || ltr <= 0.0 || ltr > 10000.0 -> {
                                validationError = "Calculated liters must be greater than 0."
                            }
                            paid < 0.0 || paid > 1000000.0 -> {
                                validationError = "Enter a valid paid amount."
                            }
                            else -> {
                                onSave(
                                    existingEntry?.id,
                                    dateKey,
                                    session,
                                    rate,
                                    amt,
                                    ltr,
                                    paid,
                                    noteText
                                )
                            }
                        }
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("entry_save_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (existingEntry == null) "Save Milk Entry" else "Update Entry",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

internal fun sanitizeDecimalInput(raw: String): String {
    val builder = StringBuilder()
    var hasDot = false
    for (ch in raw) {
        if (ch.isDigit()) {
            builder.append(ch)
        } else if (ch == '.' && !hasDot) {
            hasDot = true
            if (builder.isEmpty()) builder.append('0')
            builder.append('.')
        }
    }
    return builder.toString().take(10)
}
