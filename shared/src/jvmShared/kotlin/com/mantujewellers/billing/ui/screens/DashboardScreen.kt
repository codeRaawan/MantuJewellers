package com.mantujewellers.billing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.calculations.BillingCalculator
import com.mantujewellers.billing.calculations.IndianFormatters
import com.mantujewellers.billing.core.ShopIdentity
import com.mantujewellers.billing.database.BillWithDetails
import com.mantujewellers.billing.database.DailyRateEntity
import com.mantujewellers.billing.database.LicenseEntity
import com.mantujewellers.billing.security.LicenseAccessState
import com.mantujewellers.billing.security.LicensePolicy
import com.mantujewellers.billing.ui.DashboardMetrics
import com.mantujewellers.billing.ui.components.MantuCard
import com.mantujewellers.billing.ui.components.MantuPrimaryButton
import com.mantujewellers.billing.ui.components.MetricTile
import com.mantujewellers.billing.ui.components.SyncStatusBadge
import com.mantujewellers.billing.ui.theme.*
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    metrics: DashboardMetrics,
    latestRate: DailyRateEntity?,
    recentBills: List<BillWithDetails>,
    pendingSyncCount: Int,
    license: LicenseEntity?,
    licenseState: LicenseAccessState,
    onSaveRates: (gold24kRupees: Long, silver999Rupees: Long) -> Unit,
    onSyncNow: () -> Unit,
    onOpenBill: (String) -> Unit
) {
    var showRateDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = ShopIdentity.SHOP_NAME,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        color = DarkMaroon
                    )
                    Text(
                        text = "Device: ${license?.deviceCode ?: "MJ-M"} · License: ${licenseState.name}",
                        fontSize = 12.sp,
                        color = MutedText
                    )
                }
                IconButton(onClick = onSyncNow) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync Now", tint = DarkMaroon)
                }
            }
        }

        if (licenseState == LicenseAccessState.GRACE_EXPIRED_LOCKED || licenseState == LicenseAccessState.REVOKED) {
            item {
                MantuCard(borderColor = ErrorRed, containerColor = ErrorRed.copy(alpha = 0.08f)) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = ErrorRed)
                        Text(
                            text = if (licenseState == LicenseAccessState.REVOKED)
                                "Yeh device revoke kar diya gaya hai. Naya bill band hai."
                            else
                                "7 din se server verification nahi hua. Internet chalu karke sync karein; naya bill abhi band hai.",
                            color = ErrorRed,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Sync & Backup Banner
        item {
            MantuCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (pendingSyncCount == 0) "Sab data cloud par synced hai"
                            else "$pendingSyncCount bill sync ke liye pending hai",
                            fontWeight = FontWeight.SemiBold,
                            color = if (pendingSyncCount == 0) SuccessGreen else WarningAmber,
                            fontSize = 14.sp
                        )
                        val graceDays = LicensePolicy.remainingGraceDays(license)
                        Text(
                            text = "Offline grace bacha hai: $graceDays din · Daily backup zaroor lein",
                            fontSize = 12.sp,
                            color = MutedText
                        )
                    }
                    TextButton(onClick = onSyncNow) {
                        Text("Sync Karo", color = DarkMaroon, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Daily Gold & Silver Rates
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Aaj Ka Bhav (Per Gram)",
                            style = MaterialTheme.typography.titleMedium,
                            color = DarkMaroon
                        )
                        TextButton(onClick = { showRateDialog = true }) {
                            Text("Rate Badlein", color = LightMaroon, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (latestRate == null) {
                        Text(
                            text = "Abhi koi rate set nahi hai. 'Rate Badlein' dabakar Gold 24K aur Silver 999 bhav daalein.",
                            color = MutedText,
                            fontSize = 14.sp
                        )
                    } else {
                        val timeStr = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault())
                            .format(Date(latestRate.createdAtEpochMs))
                        Text(
                            text = "Gold 24K: ${IndianFormatters.formatPaiseDecimal(latestRate.gold24kPaise)} | 22K: ${IndianFormatters.formatPaiseDecimal(latestRate.gold22kPaise)} | 18K: ${IndianFormatters.formatPaiseDecimal(latestRate.gold18kPaise)}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = DarkMaroon
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Silver 999: ${IndianFormatters.formatPaiseDecimal(latestRate.silver999Paise)}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = BodyText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Updated: $timeStr (${latestRate.deviceCode})",
                            fontSize = 11.sp,
                            color = MutedText
                        )
                    }
                }
            }
        }

        // Metrics Grid
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Aaj Ki Sale", IndianFormatters.formatPaiseDecimal(metrics.todaySalePaise), Modifier.weight(1f))
                MetricTile("Total Bills", "${metrics.totalBillsToday}", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("GST Bills", "${metrics.gstBillsToday}", Modifier.weight(1f))
                MetricTile("Non-GST Bills", "${metrics.nonGstBillsToday}", Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Cash Collection", IndianFormatters.formatPaiseDecimal(metrics.cashCollectionTodayPaise), Modifier.weight(1f), SuccessGreen)
                MetricTile("UPI Collection", IndianFormatters.formatPaiseDecimal(metrics.upiCollectionTodayPaise), Modifier.weight(1f), SuccessGreen)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Baaki Udhaar", IndianFormatters.formatPaiseDecimal(metrics.totalOutstandingPaise), Modifier.weight(1f), ErrorRed)
                MetricTile("Aaj Ka GST", IndianFormatters.formatPaiseDecimal(metrics.todayGstPaise), Modifier.weight(1f))
            }
        }

        // Live Feed Header
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Abhi-Abhi Kate Bill",
                style = MaterialTheme.typography.titleMedium,
                color = DarkMaroon
            )
        }

        if (recentBills.isEmpty()) {
            item {
                MantuCard {
                    Text(
                        text = "Abhi tak koi bill nahi kata hai. 'Naya Bill' tab se pehla bill banayein.",
                        modifier = Modifier.padding(16.dp),
                        color = MutedText
                    )
                }
            }
        } else {
            items(recentBills.take(15), key = { it.bill.id }) { details ->
                val bill = details.bill
                val isCancelled = bill.status == "CANCELLED"
                val firstItem = details.items.firstOrNull()?.itemName ?: "Jewellery"
                val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(bill.createdAtEpochMs))
                MantuCard(
                    modifier = Modifier.clickable { onOpenBill(bill.id) },
                    borderColor = if (isCancelled) ErrorRed else Gold
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${bill.billNumber} · ${bill.customerName}",
                                fontWeight = FontWeight.Bold,
                                color = if (isCancelled) ErrorRed else DarkMaroon,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "$firstItem · $time · ${bill.deviceCode}",
                                fontSize = 13.sp,
                                color = MutedText
                            )
                            if (isCancelled) {
                                Text(
                                    text = "CANCELLED${bill.cancelReason?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ErrorRed
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = IndianFormatters.formatPaiseDecimal(bill.grandTotalPaise),
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = if (isCancelled) ErrorRed else DarkMaroon,
                                textDecoration = if (isCancelled) androidx.compose.ui.text.style.TextDecoration.LineThrough else null
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (isCancelled) {
                                    Surface(
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                                        color = ErrorRed.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = "CANCELLED",
                                            color = ErrorRed,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                SyncStatusBadge(bill.syncStatus)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRateDialog) {
        DailyRateDialog(
            latestRate = latestRate,
            onDismiss = { showRateDialog = false },
            onSave = { g24, s999 ->
                onSaveRates(g24, s999)
                showRateDialog = false
            }
        )
    }
}

@Composable
private fun DailyRateDialog(
    latestRate: DailyRateEntity?,
    onDismiss: () -> Unit,
    onSave: (Long, Long) -> Unit
) {
    var gold24Text by remember { mutableStateOf(((latestRate?.gold24kPaise ?: 750_000L) / 100L).toString()) }
    var silver999Text by remember { mutableStateOf(((latestRate?.silver999Paise ?: 9_500L) / 100L).toString()) }

    val g24 = gold24Text.toLongOrNull() ?: 0L
    val s999 = silver999Text.toLongOrNull() ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aaj Ka Gold / Silver Bhav", color = DarkMaroon, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = gold24Text,
                    onValueChange = { gold24Text = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Gold 24K Rate (Rs / gram)", color = DarkMaroon) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = com.mantujewellers.billing.ui.components.mantuTextFieldColors()
                )
                if (g24 > 0L) {
                    val r22 = BillingCalculator.calculateGoldPurityRate(g24 * 100L, 22)
                    val r18 = BillingCalculator.calculateGoldPurityRate(g24 * 100L, 18)
                    val r14 = BillingCalculator.calculateGoldPurityRate(g24 * 100L, 14)
                    Text(
                        text = "22K: ${IndianFormatters.formatPaiseDecimal(r22)} · 18K: ${IndianFormatters.formatPaiseDecimal(r18)} · 14K: ${IndianFormatters.formatPaiseDecimal(r14)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DarkMaroon
                    )
                }
                OutlinedTextField(
                    value = silver999Text,
                    onValueChange = { silver999Text = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Silver 999 Rate (Rs / gram)", color = DarkMaroon) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = com.mantujewellers.billing.ui.components.mantuTextFieldColors()
                )
            }
        },
        confirmButton = {
            MantuPrimaryButton(
                text = "Rate Save Karo",
                enabled = g24 > 0L && s999 > 0L,
                onClick = { onSave(g24, s999) }
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Band Karein", color = DarkMaroon, fontWeight = FontWeight.Bold) }
        }
    )
}
