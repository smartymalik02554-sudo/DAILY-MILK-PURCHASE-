package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.signOutFromGoogle
import com.example.data.LedgerFilter
import com.example.data.LedgerFormat
import com.example.data.LedgerSummary
import com.example.data.MilkEntry
import com.example.data.MilkPayment
import com.example.data.WhatsAppShareHelper
import com.example.ui.theme.LocalLedgerColors
import com.example.ui.theme.MonoStyles
import com.example.viewmodel.LedgerUiState
import com.example.viewmodel.LedgerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    viewModel: LedgerViewModel,
    onSignedOut: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val ledgerColors = LocalLedgerColors.current

    var showEntrySheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<MilkEntry?>(null) }
    var showPaymentSheet by remember { mutableStateOf(false) }
    var showRateDialog by remember { mutableStateOf(false) }
    var sharePreviewTitle by remember { mutableStateOf<String?>(null) }
    var sharePreviewText by remember { mutableStateOf<String?>(null) }
    var showAccountMenu by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val successState = uiState as? LedgerUiState.Success
    val currentRate = successState?.settings?.defaultRatePerLiter ?: 64.0
    val currentDairyName = successState?.settings?.dairyName.orEmpty()
    val userEmail = Firebase.auth.currentUser?.email.orEmpty()

    fun openMonthlyShare(state: LedgerUiState.Success) {
        val periodLabel = if (state.showAllTime) {
            "All Time"
        } else {
            LedgerFormat.formatMonthLabel(state.selectedMonthKey)
        }
        sharePreviewTitle = "WhatsApp Bill — $periodLabel"
        sharePreviewText = WhatsAppShareHelper.buildMonthlyLedgerText(
            periodLabel = periodLabel,
            dairyName = state.settings.dairyName,
            defaultRate = state.settings.defaultRatePerLiter,
            summary = state.summary,
            entries = state.monthEntries,
            payments = state.monthPayments
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (currentDairyName.isNotBlank()) {
                            Text(
                                text = currentDairyName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    // Editable Rate Pill right in Top Bar
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showRateDialog = true }
                            .testTag("top_rate_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${LedgerFormat.rupees(currentRate)}/L",
                                style = MonoStyles.SmallFigure,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.edit_rate),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // WhatsApp Share Action
                    if (successState != null) {
                        IconButton(
                            onClick = { openMonthlyShare(successState) },
                            modifier = Modifier.testTag("top_whatsapp_share_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share on WhatsApp",
                                tint = ledgerColors.whatsApp
                            )
                        }
                    }

                    // Account / Sign Out Menu
                    Box {
                        IconButton(
                            onClick = { showAccountMenu = true },
                            modifier = Modifier.testTag("account_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = "Account options",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = { showAccountMenu = false }
                        ) {
                            if (userEmail.isNotBlank()) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = userEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    onClick = { showAccountMenu = false },
                                    enabled = false
                                )
                                HorizontalDivider()
                            }
                            DropdownMenuItem(
                                text = { Text("Edit Milk Rate & Dairy") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Edit, contentDescription = null)
                                },
                                onClick = {
                                    showAccountMenu = false
                                    showRateDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.sign_out)) },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                                },
                                onClick = {
                                    showAccountMenu = false
                                    signOutFromGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onSignOutComplete = onSignedOut
                                    )
                                }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (successState != null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        editingEntry = null
                        showEntrySheet = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("add_milk_fab"),
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null
                        )
                    },
                    text = {
                        Text(
                            text = stringResource(R.string.add_milk_entry),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val state = uiState) {
                is LedgerUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Loading your Doodh Khata...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is LedgerUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = ledgerColors.dueContainer,
                            modifier = Modifier.widthIn(max = 440.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Unable to sync ledger",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ledgerColors.due
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                is LedgerUiState.Success -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 680.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 104.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Month Switcher Strip
                        item(key = "month_strip") {
                            MonthSelectorRow(
                                monthKey = state.selectedMonthKey,
                                showAllTime = state.showAllTime,
                                onPrevious = viewModel::previousMonth,
                                onNext = viewModel::nextMonth,
                                onToggleAllTime = viewModel::toggleAllTime
                            )
                        }

                        // 2. Hero Hisab Summary Card
                        item(key = "hero_summary") {
                            HeroHisabCard(
                                summary = state.summary,
                                defaultRate = state.settings.defaultRatePerLiter,
                                onEditRate = { showRateDialog = true },
                                onRecordPayment = { showPaymentSheet = true },
                                onShareWhatsApp = { openMonthlyShare(state) }
                            )
                        }

                        // 3. Filter Chips Row
                        item(key = "filter_chips") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LedgerFilter.entries.forEach { filter ->
                                    val countBadge = when (filter) {
                                        LedgerFilter.ALL -> state.monthEntries.size
                                        LedgerFilter.UNPAID -> state.monthEntries.count { !it.settled }
                                        LedgerFilter.PAID -> state.monthEntries.count { it.settled }
                                        LedgerFilter.PAYMENTS -> state.monthPayments.size
                                    }
                                    FilterChip(
                                        selected = state.selectedFilter == filter,
                                        onClick = { viewModel.setFilter(filter) },
                                        label = {
                                            Text("${filter.label} ($countBadge)")
                                        },
                                        modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        )
                                    )
                                }
                            }
                        }

                        // 4. Ledger Items (Entries or Payments)
                        if (state.selectedFilter == LedgerFilter.PAYMENTS) {
                            if (state.monthPayments.isEmpty()) {
                                item(key = "empty_payments") {
                                    EmptyStateCard(
                                        title = "No extra payments recorded",
                                        subtitle = "Tap + Pay on the summary card to log cash or UPI settlements toward your balance."
                                    )
                                }
                            } else {
                                items(state.monthPayments, key = { "pay_${it.id}" }) { payment ->
                                    PaymentItemCard(
                                        payment = payment,
                                        onDelete = { viewModel.deletePayment(payment.id) }
                                    )
                                }
                            }
                        } else {
                            if (state.filteredEntries.isEmpty()) {
                                item(key = "empty_entries") {
                                    EmptyStateCard(
                                        title = if (state.monthEntries.isEmpty()) {
                                            stringResource(R.string.empty_entries_title)
                                        } else {
                                            "No entries in this filter"
                                        },
                                        subtitle = if (state.monthEntries.isEmpty()) {
                                            stringResource(R.string.empty_entries_subtitle)
                                        } else {
                                            "Switch filter to All or add a new daily milk entry."
                                        }
                                    )
                                }
                            } else {
                                items(state.filteredEntries, key = { "entry_${it.id}" }) { entry ->
                                    MilkEntryCard(
                                        entry = entry,
                                        onClick = {
                                            editingEntry = entry
                                            showEntrySheet = true
                                        },
                                        onMarkPaid = { viewModel.markEntryFullyPaid(entry) },
                                        onShareEntry = {
                                            sharePreviewTitle = "WhatsApp Receipt — ${LedgerFormat.shortDate(entry.dateKey)}"
                                            sharePreviewText = WhatsAppShareHelper.buildSingleEntryText(
                                                entry = entry,
                                                dairyName = state.settings.dairyName
                                            )
                                        }
                                    )
                                }
                            }

                            // Show Extra Payments summary section below entries when viewing ALL
                            if (state.selectedFilter == LedgerFilter.ALL && state.monthPayments.isNotEmpty()) {
                                item(key = "payments_section_header") {
                                    Text(
                                        text = "Extra Payments (${state.monthPayments.size})",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                                    )
                                }
                                items(state.monthPayments, key = { "all_pay_${it.id}" }) { payment ->
                                    PaymentItemCard(
                                        payment = payment,
                                        onDelete = { viewModel.deletePayment(payment.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Milk Entry Sheet
    if (showEntrySheet) {
        EntryEditorSheet(
            existingEntry = editingEntry,
            defaultRate = currentRate,
            isSaving = isSaving,
            onDismiss = {
                showEntrySheet = false
                editingEntry = null
            },
            onSave = { existingId, dateKey, session, rate, amount, liters, paidAmount, note ->
                viewModel.saveMilkEntry(
                    existingId = existingId,
                    dateKey = dateKey,
                    session = session,
                    ratePerLiter = rate,
                    amount = amount,
                    liters = liters,
                    paidAmount = paidAmount,
                    note = note,
                    onSuccess = {
                        showEntrySheet = false
                        editingEntry = null
                    }
                )
            },
            onDelete = { id ->
                viewModel.deleteMilkEntry(
                    entryId = id,
                    onSuccess = {
                        showEntrySheet = false
                        editingEntry = null
                    }
                )
            }
        )
    }

    // Record Payment Sheet
    if (showPaymentSheet) {
        val suggestedBalance = successState?.summary?.balance?.coerceAtLeast(0.0) ?: 0.0
        PaymentSheet(
            suggestedBalance = suggestedBalance,
            isSaving = isSaving,
            onDismiss = { showPaymentSheet = false },
            onSave = { dateKey, amount, mode, note ->
                viewModel.addPayment(
                    dateKey = dateKey,
                    amount = amount,
                    mode = mode,
                    note = note,
                    onSuccess = { showPaymentSheet = false }
                )
            }
        )
    }

    // Editable Rate & Dairy Settings Dialog
    if (showRateDialog) {
        RateSettingsDialog(
            currentRate = currentRate,
            currentDairyName = currentDairyName,
            isSaving = isSaving,
            onDismiss = { showRateDialog = false },
            onSave = { rate, dairyName ->
                viewModel.updateRateSettings(
                    rate = rate,
                    dairyName = dairyName,
                    onSuccess = { showRateDialog = false }
                )
            }
        )
    }

    // WhatsApp Share Preview Sheet
    if (sharePreviewText != null && sharePreviewTitle != null) {
        val msg = sharePreviewText.orEmpty()
        WhatsAppShareSheet(
            title = sharePreviewTitle.orEmpty(),
            formattedMessage = msg,
            onDismiss = {
                sharePreviewText = null
                sharePreviewTitle = null
            },
            onShareWhatsApp = {
                WhatsAppShareHelper.shareOnWhatsApp(context, msg)
                sharePreviewText = null
                sharePreviewTitle = null
            },
            onCopyText = {
                WhatsAppShareHelper.copyToClipboard(context, "Doodh Khata Bill", msg)
                sharePreviewText = null
                sharePreviewTitle = null
                scope.launch {
                    snackbarHostState.showSnackbar("Copied bill to clipboard")
                }
            }
        )
    }
}

@Composable
private fun MonthSelectorRow(
    monthKey: String,
    showAllTime: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleAllTime: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ledgerColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onPrevious,
                    modifier = Modifier.testTag("prev_month_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous month"
                    )
                }
                Text(
                    text = if (showAllTime) "All Time Ledger" else LedgerFormat.formatMonthLabel(monthKey),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.testTag("next_month_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next month"
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (showAllTime) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                if (showAllTime) MaterialTheme.colorScheme.primary else ledgerColors.cardBorder
            ),
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onToggleAllTime)
                .testTag("all_time_toggle")
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (showAllTime) "Monthly" else "All",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (showAllTime) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@Composable
private fun HeroHisabCard(
    summary: LedgerSummary,
    defaultRate: Double,
    onEditRate: () -> Unit,
    onRecordPayment: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        shadowElevation = 4.dp,
        color = ledgerColors.heroEnd
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(ledgerColors.heroStart, ledgerColors.heroEnd)
                    )
                )
        ) {
            // Subtle decorative milk-wave Canvas accent
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = w * 0.36f,
                    center = Offset(w * 0.92f, h * 0.14f)
                )
                val wavePath = Path().apply {
                    moveTo(0f, h * 0.82f)
                    quadraticTo(w * 0.35f, h * 0.68f, w * 0.68f, h * 0.86f)
                    quadraticTo(w * 0.86f, h * 0.95f, w, h * 0.80f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(wavePath, color = Color.White.copy(alpha = 0.05f))
            }

            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Row: Total Milk & Total Bill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.WaterDrop,
                                contentDescription = null,
                                tint = ledgerColors.heroAccentTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.total_milk),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = LedgerFormat.liters(summary.totalLiters),
                            style = MonoStyles.HeroAmount,
                            color = Color.White
                        )
                        Text(
                            text = "${summary.entryCount} entries • Rate ${LedgerFormat.rupees(defaultRate)}/L",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clickable(onClick = onEditRate)
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(R.string.total_bill),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = LedgerFormat.rupees(summary.totalBill),
                            style = MonoStyles.HeroAmount,
                            color = Color.White
                        )
                    }
                }

                // Paid & Balance Split Pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Paid Tile
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.13f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Text(
                                text = stringResource(R.string.paid_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB8F5D4)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = LedgerFormat.rupees(summary.totalPaid),
                                style = MonoStyles.CardAmount,
                                color = Color.White
                            )
                        }
                    }

                    // Balance / Advance Tile
                    val isDue = summary.balance > 0.009
                    val isAdvance = summary.balance < -0.009
                    val balanceTitle = when {
                        isDue -> "Balance (Baki)"
                        isAdvance -> "Advance Paid"
                        else -> "Balance"
                    }
                    val balanceDisplay = when {
                        isDue -> LedgerFormat.rupees(summary.balance)
                        isAdvance -> LedgerFormat.rupees(-summary.balance)
                        else -> "₹0 ✓"
                    }
                    val balanceTint = when {
                        isDue -> Color(0xFFFFB4A8)
                        else -> Color(0xFFB8F5D4)
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDue) {
                            Color(0xFFE0533C).copy(alpha = 0.28f)
                        } else {
                            Color.White.copy(alpha = 0.13f)
                        }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                            Text(
                                text = balanceTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = balanceTint
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = balanceDisplay,
                                style = MonoStyles.CardAmount,
                                color = Color.White
                            )
                        }
                    }
                }

                // Quick Actions Row inside Hero Card
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRecordPayment,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("hero_record_payment_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = ledgerColors.heroActionText
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountBalanceWallet,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add Payment",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Button(
                        onClick = onShareWhatsApp,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("hero_whatsapp_share_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ledgerColors.whatsApp,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "WhatsApp Share",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MilkEntryCard(
    entry: MilkEntry,
    onClick: () -> Unit,
    onMarkPaid: () -> Unit,
    onShareEntry: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    val (monthLabel, dayOfWeek) = remember(entry.dateKey) {
        LedgerFormat.shortMonthAndDayOfWeek(entry.dateKey)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("milk_entry_card_${entry.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ledgerColors.cardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Date Pill
                Surface(
                    modifier = Modifier.size(width = 52.dp, height = 56.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = LedgerFormat.dayNumber(entry.dateKey),
                            style = MonoStyles.CardAmount,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "$monthLabel • $dayOfWeek",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Center Details: Liters, Rate & Session
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = LedgerFormat.liters(entry.liters),
                            style = MonoStyles.CardAmount,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = entry.sessionEnum.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = "Rate ${LedgerFormat.rupees(entry.ratePerLiter)}/L",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (entry.note.isNotBlank()) {
                        Text(
                            text = entry.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                // Right Column: Amount & Status Pill
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = LedgerFormat.rupees(entry.amount),
                        style = MonoStyles.CardAmount,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (entry.settled) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ledgerColors.paidContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = ledgerColors.paid,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Paid",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ledgerColors.paid
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = ledgerColors.dueContainer
                        ) {
                            Text(
                                text = "Baki ${LedgerFormat.rupees(entry.balanceAmount)}",
                                style = MonoStyles.SmallFigure,
                                fontWeight = FontWeight.SemiBold,
                                color = ledgerColors.due,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Bottom Footer Strip: Paid Info + Quick Actions
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ledgerColors.cardBorder.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (entry.paidAmount > 0.009) {
                        "Paid: ${LedgerFormat.rupees(entry.paidAmount)}"
                    } else {
                        "Paid: ₹0"
                    },
                    style = MonoStyles.SmallFigure,
                    color = if (entry.paidAmount > 0.009) ledgerColors.paid else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!entry.settled) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = ledgerColors.paidContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(onClick = onMarkPaid)
                                .testTag("mark_paid_button_${entry.id}")
                        ) {
                            Text(
                                text = "Mark Paid ✓",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ledgerColors.paid,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable(onClick = onShareEntry)
                            .testTag("share_entry_button_${entry.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share entry on WhatsApp",
                                tint = ledgerColors.whatsApp,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Share",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentItemCard(
    payment: MilkPayment,
    onDelete: () -> Unit
) {
    val ledgerColors = LocalLedgerColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_card_${payment.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ledgerColors.paid.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(ledgerColors.paidContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Payments,
                    contentDescription = null,
                    tint = ledgerColors.paid,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Payment • ${payment.modeEnum.label}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = buildString {
                        append(LedgerFormat.readableDate(payment.dateKey))
                        if (payment.note.isNotBlank()) {
                            append(" • ")
                            append(payment.note)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "+${LedgerFormat.rupees(payment.amount)}",
                style = MonoStyles.CardAmount,
                color = ledgerColors.paid
            )

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_payment_button_${payment.id}")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete payment",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    subtitle: String
) {
    val ledgerColors = LocalLedgerColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ledgerColors.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.WaterDrop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
