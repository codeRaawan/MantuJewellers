package com.mantujewellers.billing.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneOffset
import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.core.rememberBackupFilePicker
import com.mantujewellers.billing.core.ShopIdentity
import com.mantujewellers.billing.database.LicenseEntity
import com.mantujewellers.billing.database.ShopSettingsEntity
import com.mantujewellers.billing.printing.PaperSize
import com.mantujewellers.billing.reports.ReportDateFilter
import com.mantujewellers.billing.reports.ReportSummary
import com.mantujewellers.billing.ui.components.MantuCard
import com.mantujewellers.billing.ui.components.MantuPrimaryButton
import com.mantujewellers.billing.ui.components.MantuSecondaryButton
import com.mantujewellers.billing.ui.components.mantuFilterChipBorder
import com.mantujewellers.billing.ui.components.mantuFilterChipColors
import com.mantujewellers.billing.ui.components.mantuTextFieldColors
import com.mantujewellers.billing.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    computeReport: (ReportDateFilter, String?, String?) -> ReportSummary,
    onExportCsv: (ReportSummary) -> Unit,
    onExportExcel: (ReportSummary) -> Unit,
    onCreateArchive: () -> Unit
) {
    var filter by remember { mutableStateOf(ReportDateFilter.TODAY) }
    var customFrom by remember { mutableStateOf("") }
    var customTo by remember { mutableStateOf("") }
    var showCalendarPicker by remember { mutableStateOf(false) }

    val summary = remember(filter, customFrom, customTo) {
        computeReport(
            filter,
            customFrom.takeIf { it.length == 10 },
            customTo.takeIf { it.length == 10 }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text(
                text = "Vyapar Report",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = DarkMaroon
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReportDateFilter.entries.take(3).forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        colors = mantuFilterChipColors(),
                        border = mantuFilterChipBorder(),
                        label = { Text(f.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ReportDateFilter.entries.drop(3).forEach { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        colors = mantuFilterChipColors(),
                        border = mantuFilterChipBorder(),
                        label = { Text(f.label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = { showCalendarPicker = true },
                border = BorderStroke(1.5.dp, Gold),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = IvoryCard,
                    contentColor = DarkMaroon
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.DateRange, contentDescription = null, tint = DarkMaroon)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Calendar: ${summary.fromDate} to ${summary.toDate}",
                    fontWeight = FontWeight.Bold,
                    color = DarkMaroon
                )
            }
            if (filter == ReportDateFilter.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customFrom,
                        onValueChange = { customFrom = it },
                        label = { Text("From (YYYY-MM-DD)", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customTo,
                        onValueChange = { customTo = it },
                        label = { Text("To (YYYY-MM-DD)", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Sales Card
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sales (${summary.fromDate} to ${summary.toDate})", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Text("Total Sale: ${IndianFormatters.formatPaiseDecimal(summary.totalSalePaise)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Text("Active Bills: ${summary.activeBillCount} · Cancelled: ${summary.cancelledCount}")
                    Text("GST Sales: ${IndianFormatters.formatPaiseDecimal(summary.gstSalesPaise)}")
                    Text("Non-GST Sales: ${IndianFormatters.formatPaiseDecimal(summary.nonGstSalesPaise)}")
                }
            }
        }

        // Collection Card
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Collection (Actual Payment Date)", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Text("Total Collection: ${IndianFormatters.formatPaiseDecimal(summary.totalCollectionPaise)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = SuccessGreen)
                    Text("Cash: ${IndianFormatters.formatPaiseDecimal(summary.cashCollectionPaise)}")
                    Text("UPI: ${IndianFormatters.formatPaiseDecimal(summary.upiCollectionPaise)}")
                    Text("Card: ${IndianFormatters.formatPaiseDecimal(summary.cardCollectionPaise)} · Bank: ${IndianFormatters.formatPaiseDecimal(summary.bankCollectionPaise)}")
                }
            }
        }

        // Outstanding Card
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Udhaar Summary", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Text("Naya Udhaar: ${IndianFormatters.formatPaiseDecimal(summary.newUdhaarPaise)}")
                    Text("Purana Udhaar Vasooli: ${IndianFormatters.formatPaiseDecimal(summary.oldUdhaarCollectedPaise)}")
                    Text("Kul Baaki Udhaar: ${IndianFormatters.formatPaiseDecimal(summary.totalOutstandingAllTimePaise)}", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            }
        }

        // GST Summary Card
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("GST Summary", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Text("3% Slab Taxable: ${IndianFormatters.formatPaiseDecimal(summary.slab3TaxablePaise)}")
                    Text("3% CGST: ${IndianFormatters.formatPaiseDecimal(summary.slab3CgstPaise)} · SGST: ${IndianFormatters.formatPaiseDecimal(summary.slab3SgstPaise)}")
                    Text("5% Slab Taxable: ${IndianFormatters.formatPaiseDecimal(summary.slab5TaxablePaise)}")
                    Text("5% CGST: ${IndianFormatters.formatPaiseDecimal(summary.slab5CgstPaise)} · SGST: ${IndianFormatters.formatPaiseDecimal(summary.slab5SgstPaise)}")
                    HorizontalDivider(color = Gold, modifier = Modifier.padding(vertical = 4.dp))
                    Text("Total GST: ${IndianFormatters.formatPaiseDecimal(summary.totalGstPaise)}", fontWeight = FontWeight.Bold, color = DarkMaroon)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MantuPrimaryButton("Export Excel (.xlsx)", onClick = { onExportExcel(summary) }, modifier = Modifier.weight(1f))
                MantuSecondaryButton("CSV Export", onClick = { onExportCsv(summary) }, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            MantuSecondaryButton("Monthly ZIP Archive Banao", onClick = onCreateArchive)
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showCalendarPicker) {
        val dateRangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showCalendarPicker = false },
            colors = DatePickerDefaults.colors(containerColor = IvoryCard),
            confirmButton = {
                OutlinedButton(
                    enabled = dateRangeState.selectedStartDateMillis != null,
                    border = BorderStroke(1.5.dp, Gold),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = LightGold,
                        contentColor = DarkMaroon,
                        disabledContainerColor = Color(0xFFEBE4D8),
                        disabledContentColor = Color(0xFF6B4C35)
                    ),
                    onClick = {
                        val startMs = dateRangeState.selectedStartDateMillis
                        val endMs = dateRangeState.selectedEndDateMillis ?: startMs
                        if (startMs != null && endMs != null) {
                            customFrom = Instant.ofEpochMilli(startMs).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            customTo = Instant.ofEpochMilli(endMs).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            filter = ReportDateFilter.CUSTOM
                        }
                        showCalendarPicker = false
                    }
                ) {
                    Text("Apply", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCalendarPicker = false }) {
                    Text("Cancel", color = DarkMaroon, fontWeight = FontWeight.Bold)
                }
            }
        ) {
            DateRangePicker(
                state = dateRangeState,
                modifier = Modifier.height(440.dp),
                colors = DatePickerDefaults.colors(
                    containerColor = IvoryCard,
                    titleContentColor = DarkMaroon,
                    headlineContentColor = DarkMaroon,
                    weekdayContentColor = DarkMaroon,
                    selectedDayContainerColor = DarkMaroon,
                    selectedDayContentColor = Color.White,
                    todayDateBorderColor = Gold,
                    todayContentColor = DarkMaroon,
                    dayInSelectionRangeContainerColor = LightGold.copy(alpha = 0.45f),
                    dayInSelectionRangeContentColor = DarkMaroon
                )
            )
        }
    }
}

@Composable
fun SettingsScreen(
    settings: ShopSettingsEntity?,
    license: LicenseEntity?,
    onSaveSettings: (shopMobile: String?, showMobile: Boolean, paperSize: PaperSize) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: (String) -> Unit,
    onLogout: () -> Unit
) {
    var shopMobile by remember(settings) { mutableStateOf(settings?.shopMobile ?: "") }
    var showMobile by remember(settings) { mutableStateOf(settings?.showMobileOnInvoice ?: false) }
    var paperSize by remember(settings) {
        mutableStateOf(runCatching { PaperSize.valueOf(settings?.defaultPaperSize ?: "A4") }.getOrDefault(PaperSize.A4))
    }

    val pickBackupFile = rememberBackupFilePicker(onRestoreBackup)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Text(
                text = "Settings",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = DarkMaroon
            )
        }

        // Immutable Shop Identity (Read-only)
        item {
            MantuCard(containerColor = DarkMaroon) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(ShopIdentity.SHOP_NAME, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = LightGold)
                    Text(ShopIdentity.SHOP_ADDRESS, fontSize = 12.sp, color = CreamBackground)
                    Text("GSTIN: ${ShopIdentity.GSTIN}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LightGold)
                    Text("Developer: ${ShopIdentity.DEVELOPER}", fontSize = 11.sp, color = CreamBackground.copy(alpha = 0.7f))
                }
            }
        }

        // Invoice Mobile Toggle & Paper Size
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Invoice & Printer Settings", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    OutlinedTextField(
                        value = shopMobile,
                        onValueChange = { shopMobile = it.filter { ch -> ch.isDigit() }.take(10) },
                        label = { Text("Shop Mobile (Pending Confirmation)", color = DarkMaroon) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Invoice par Mobile dikhayein", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DarkMaroon)
                        Switch(
                            checked = showMobile,
                            enabled = shopMobile.length == 10,
                            onCheckedChange = { showMobile = it }
                        )
                    }
                    Text("Default Paper Size:", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaperSize.entries.forEach { ps ->
                            FilterChip(
                                selected = paperSize == ps,
                                onClick = { paperSize = ps },
                                colors = mantuFilterChipColors(),
                                border = mantuFilterChipBorder(),
                                label = { Text(ps.name, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                    MantuPrimaryButton(
                        text = "Save Settings",
                        onClick = { onSaveSettings(shopMobile, showMobile, paperSize) }
                    )
                }
            }
        }

        // Backup & Restore
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Backup & Restore", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    MantuSecondaryButton("Manual JSON Backup Banao", onClick = onCreateBackup)
                    MantuSecondaryButton("JSON Backup Restore Karo", onClick = pickBackupFile)
                }
            }
        }

        // Device & Account
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Device & License", fontWeight = FontWeight.Bold, color = DarkMaroon)
                    Text("Device Code: ${license?.deviceCode ?: "Unactivated"}")
                    Text("Hardware ID: ${license?.hardwareId ?: "N/A"}", fontSize = 12.sp, color = MutedText)
                    Text("Status: ${license?.status ?: "UNACTIVATED"}")
                    TextButton(onClick = onLogout) {
                        Text("Logout Karo", color = ErrorRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
