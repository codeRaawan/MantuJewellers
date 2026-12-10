package com.mantujewellers.billing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.calculations.PaymentMode
import com.mantujewellers.billing.core.InvoiceHtmlPreview
import com.mantujewellers.billing.database.BillWithDetails
import com.mantujewellers.billing.database.PaymentEntity
import com.mantujewellers.billing.printing.InvoiceRenderData
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.ui.components.MantuCard
import com.mantujewellers.billing.ui.components.MantuPrimaryButton
import com.mantujewellers.billing.ui.components.MantuSecondaryButton
import com.mantujewellers.billing.ui.components.SyncStatusBadge
import com.mantujewellers.billing.ui.components.mantuFilterChipBorder
import com.mantujewellers.billing.ui.components.mantuFilterChipColors
import com.mantujewellers.billing.ui.components.mantuTextFieldColors
import com.mantujewellers.billing.ui.theme.*
import java.time.LocalDate
import java.time.YearMonth

enum class BillListFilter(val label: String) {
    ALL("Sabhi Bills"),
    TODAY("Aaj"),
    THIS_MONTH("Is Mahine"),
    OUTSTANDING("Udhaar"),
    CANCELLED("Cancelled")
}

@Composable
fun BillsListScreen(
    allBills: List<BillWithDetails>,
    onOpenBill: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(BillListFilter.ALL) }

    val todayStr = LocalDate.now().toString()
    val monthPrefix = YearMonth.now().toString()

    val filtered = remember(allBills, searchQuery, filter) {
        allBills.filter { details ->
            val b = details.bill
            val matchesFilter = when (filter) {
                BillListFilter.ALL -> true
                BillListFilter.TODAY -> b.billDate == todayStr
                BillListFilter.THIS_MONTH -> b.billDate.startsWith(monthPrefix)
                BillListFilter.OUTSTANDING -> b.status == "ACTIVE" && b.outstandingAmountPaise > 0L
                BillListFilter.CANCELLED -> b.status == "CANCELLED"
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                b.billNumber.lowercase().contains(q) ||
                b.customerName.lowercase().contains(q) ||
                (b.customerMobile?.contains(q) == true)
            matchesFilter && matchesQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .padding(horizontal = 14.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Bills Khata",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = DarkMaroon
        )
        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Bill No., Naam ya Mobile khojein", color = MutedText) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = DarkMaroon) },
            singleLine = true,
            colors = mantuTextFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BillListFilter.entries.take(3).forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    colors = mantuFilterChipColors(),
                    border = mantuFilterChipBorder(),
                    label = { Text(f.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BillListFilter.entries.drop(3).forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    colors = mantuFilterChipColors(),
                    border = mantuFilterChipBorder(),
                    label = { Text(f.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    MantuCard {
                        Text(
                            text = "Koi bill nahi mila.",
                            modifier = Modifier.padding(16.dp),
                            color = MutedText
                        )
                    }
                }
            } else {
                items(filtered, key = { it.bill.id }) { details ->
                    val b = details.bill
                    MantuCard(
                        modifier = Modifier.clickable { onOpenBill(b.id) },
                        borderColor = if (b.status == "CANCELLED") ErrorRed else Gold
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = b.billNumber,
                                    fontWeight = FontWeight.Bold,
                                    color = DarkMaroon,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = IndianFormatters.formatPaiseDecimal(b.grandTotalPaise),
                                    fontFamily = FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = DarkMaroon
                                )
                            }
                            Text(
                                text = "${b.customerName} · ${b.billDate} · ${b.deviceCode}",
                                fontSize = 13.sp,
                                color = MutedText
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (b.status == "CANCELLED") {
                                    Text("CANCELLED: ${b.cancelReason ?: ""}", color = ErrorRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                } else if (b.outstandingAmountPaise > 0L) {
                                    Text(
                                        "Baaki: ${IndianFormatters.formatPaiseDecimal(b.outstandingAmountPaise)}",
                                        color = ErrorRed,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                } else {
                                    Text("Poora Jama", color = SuccessGreen, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                }
                                SyncStatusBadge(b.syncStatus)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillDetailAndPreviewScreen(
    details: BillWithDetails,
    renderInvoiceHtml: suspend (String, PaperSize?) -> Pair<String, InvoiceRenderData>?,
    onBack: () -> Unit,
    onExportPdf: (String, Boolean, PaperSize?) -> Unit,
    onPrintInvoice: (String, String, PaperSize) -> Unit,
    onEditBill: () -> Unit,
    onRecordPayment: (
        billId: String,
        amountRupees: Double,
        mode: PaymentMode,
        paymentDate: LocalDate,
        note: String?,
        onDone: (PaymentEntity, BillWithDetails) -> Unit
    ) -> Unit,
    onSharePaymentReceipt: (PaymentEntity, BillWithDetails) -> Unit,
    onCancelBill: (String, String) -> Unit
) {
    var selectedPaper by remember { mutableStateOf<PaperSize?>(null) }
    var renderedPair by remember { mutableStateOf<Pair<String, InvoiceRenderData>?>(null) }
    var showPaymentDialog by remember { mutableStateOf(false) }
    var showCancelDialog by remember { mutableStateOf(false) }

    LaunchedEffect(details, selectedPaper) {
        renderedPair = renderInvoiceHtml(details.bill.id, selectedPaper)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(details.bill.billNumber, color = LightGold, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = LightGold)
                    }
                },
                actions = {
                    if (details.bill.status == "ACTIVE") {
                        TextButton(onClick = onEditBill) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Bill", tint = LightGold)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit Bill", color = LightGold, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkMaroon)
            )
        },
        containerColor = CreamBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Paper size selector
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PaperSize.entries.forEach { ps ->
                    val active = (selectedPaper ?: renderedPair?.second?.paperSize ?: PaperSize.A4) == ps
                    FilterChip(
                        selected = active,
                        onClick = { selectedPaper = ps },
                        colors = mantuFilterChipColors(),
                        border = mantuFilterChipBorder(active),
                        label = { Text(ps.name, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }

            // Single Source of Truth Invoice Preview
            MantuCard(modifier = Modifier.weight(1f)) {
                val html = renderedPair?.first
                if (html == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = DarkMaroon)
                    }
                } else {
                    val activePaper = selectedPaper ?: renderedPair?.second?.paperSize ?: PaperSize.A4
                    InvoiceHtmlPreview(
                        html = html,
                        paperSize = activePaper,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Action buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val html = renderedPair?.first ?: return@OutlinedButton
                        val ps = selectedPaper ?: renderedPair?.second?.paperSize ?: PaperSize.A4
                        onPrintInvoice(html, "MantuJewellers_${details.bill.billNumber}", ps)
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Gold),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = LightGold,
                        contentColor = DarkMaroon
                    )
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Print Bill", fontWeight = FontWeight.SemiBold)
                }

                OutlinedButton(
                    onClick = { onExportPdf(details.bill.id, true, selectedPaper) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, Gold),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = IvoryCard,
                        contentColor = DarkMaroon
                    )
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Share PDF", fontWeight = FontWeight.SemiBold)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MantuSecondaryButton(
                    text = "PDF Save",
                    onClick = { onExportPdf(details.bill.id, false, selectedPaper) },
                    modifier = Modifier.weight(1f)
                )
                if (details.bill.status == "ACTIVE" && details.bill.outstandingAmountPaise > 0L) {
                    MantuPrimaryButton(
                        text = "Payment Jama Karo",
                        onClick = { showPaymentDialog = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (details.bill.status == "ACTIVE") {
                TextButton(
                    onClick = { showCancelDialog = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Bill Cancel Karo", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showPaymentDialog) {
        PaymentCollectionDialog(
            details = details,
            onDismiss = { showPaymentDialog = false },
            onSave = { amt, mode, note ->
                onRecordPayment(details.bill.id, amt, mode, LocalDate.now(), note) { pay, updated ->
                    showPaymentDialog = false
                    onSharePaymentReceipt(pay, updated)
                }
            }
        )
    }

    if (showCancelDialog) {
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            containerColor = IvoryCard,
            title = { Text("Bill Cancel Karein?", color = ErrorRed, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Bill ${details.bill.billNumber} cancel karne ka kaaran likhein (yeh delete nahi hoga):",
                        color = BodyText
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Kaaran *") },
                        colors = mantuTextFieldColors(),
                        singleLine = false
                    )
                }
            },
            confirmButton = {
                OutlinedButton(
                    enabled = reason.isNotBlank(),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, ErrorRed),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFFFDECEA),
                        contentColor = ErrorRed,
                        disabledContainerColor = androidx.compose.ui.graphics.Color(0xFFEBE4D8),
                        disabledContentColor = androidx.compose.ui.graphics.Color(0xFF6B4C35)
                    ),
                    onClick = {
                        onCancelBill(details.bill.id, reason)
                        showCancelDialog = false
                    }
                ) { Text("Cancel Confirm Karo", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showCancelDialog = false }) {
                    Text("Wapas", color = DarkMaroon, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun PaymentCollectionDialog(
    details: BillWithDetails,
    onDismiss: () -> Unit,
    onSave: (Double, PaymentMode, String?) -> Unit
) {
    val bill = details.bill
    var amountText by remember { mutableStateOf((bill.outstandingAmountPaise / 100.0).toString()) }
    var selectedMode by remember { mutableStateOf(PaymentMode.CASH) }
    var note by remember { mutableStateOf("") }

    val amountVal = amountText.toDoubleOrNull() ?: 0.0
    val maxRupees = bill.outstandingAmountPaise / 100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IvoryCard,
        title = { Text("Payment Jama Karo", color = DarkMaroon, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Bill: ${bill.billNumber} · ${bill.customerName}", fontWeight = FontWeight.SemiBold)
                Text("Grand Total: ${IndianFormatters.formatPaiseDecimal(bill.grandTotalPaise)}")
                Text("Pehle Jama: ${IndianFormatters.formatPaiseDecimal(bill.paidAmountPaise)}")
                Text(
                    "Baaki Rakam: ${IndianFormatters.formatPaiseDecimal(bill.outstandingAmountPaise)}",
                    color = ErrorRed,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PaymentMode.entries.forEach { m ->
                        FilterChip(
                            selected = selectedMode == m,
                            onClick = { selectedMode = m },
                            colors = mantuFilterChipColors(),
                            border = mantuFilterChipBorder(),
                            label = { Text(m.displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Jama Rakam (Rs)", color = DarkMaroon) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = mantuTextFieldColors()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)", color = DarkMaroon) },
                    singleLine = true,
                    colors = mantuTextFieldColors()
                )
            }
        },
        confirmButton = {
            MantuPrimaryButton(
                text = "Jama Karo & Receipt Share",
                enabled = amountVal > 0.0 && amountVal <= maxRupees + 0.001,
                onClick = { onSave(amountVal, selectedMode, note.takeIf { it.isNotBlank() }) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Band Karein", color = DarkMaroon, fontWeight = FontWeight.Bold)
            }
        }
    )
}
