package com.mantujewellers.billing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.calculations.*
import com.mantujewellers.billing.database.BillWithDetails
import com.mantujewellers.billing.database.CustomerEntity
import com.mantujewellers.billing.database.DailyRateEntity
import com.mantujewellers.billing.security.LicenseAccessState
import com.mantujewellers.billing.ui.components.MantuCard
import com.mantujewellers.billing.ui.components.MantuPrimaryButton
import com.mantujewellers.billing.ui.components.MantuSecondaryButton
import com.mantujewellers.billing.ui.components.mantuFilterChipBorder
import com.mantujewellers.billing.ui.components.mantuFilterChipColors
import com.mantujewellers.billing.ui.components.mantuTextFieldColors
import com.mantujewellers.billing.ui.theme.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

data class DraftItemState(
    val itemName: String = "",
    val metal: MetalType = MetalType.GOLD,
    val purity: String = "22K",
    val grossWt: String = "",
    val lessWt: String = "0.000",
    val rateRupees: String = "",
    val makingType: MakingType = MakingType.PERCENTAGE,
    val makingInput: String = "10",
    val stoneRupees: String = "0",
    val huid: String = ""
)

data class DraftExchangeState(
    val metal: MetalType = MetalType.GOLD,
    val purity: String = "22K",
    val weight: String = "",
    val rateRupees: String = "",
    val deductionPercent: String = "5"
)

data class DraftPaymentState(
    val mode: PaymentMode = PaymentMode.CASH,
    val amountRupees: String = ""
)

@Composable
fun NayaBillScreen(
    latestRate: DailyRateEntity?,
    licenseState: LicenseAccessState,
    editingBill: BillWithDetails? = null,
    onCancelEdit: (() -> Unit)? = null,
    onSearchCustomers: suspend (String) -> List<CustomerEntity>,
    onCreateBill: (
        customerName: String,
        customerMobile: String?,
        customerAddress: String?,
        billDate: LocalDate,
        calcInput: BillCalculationInput
    ) -> Unit
) {
    val scope = rememberCoroutineScope()
    val editKey = editingBill?.bill?.id

    var customerName by remember(editKey) { mutableStateOf(editingBill?.bill?.customerName ?: "") }
    var customerMobile by remember(editKey) { mutableStateOf(editingBill?.bill?.customerMobile ?: "") }
    var customerAddress by remember(editKey) { mutableStateOf(editingBill?.bill?.customerAddress ?: "") }
    var showCustomerSearch by remember { mutableStateOf(false) }
    var customerResults by remember { mutableStateOf<List<CustomerEntity>>(emptyList()) }

    fun defaultRateFor(metal: MetalType, purity: String): String {
        val r = latestRate ?: return "7500"
        val paise = when (metal) {
            MetalType.GOLD -> when (purity) {
                "24K" -> r.gold24kPaise
                "22K" -> r.gold22kPaise
                "18K" -> r.gold18kPaise
                "14K" -> r.gold14kPaise
                else -> r.gold22kPaise
            }
            MetalType.SILVER -> r.silver999Paise
        }
        return (paise / 100L).toString()
    }

    var items by remember(editKey) {
        mutableStateOf(
            if (editingBill != null && editingBill.items.isNotEmpty()) {
                editingBill.items.sortedBy { it.itemOrder }.map { item ->
                    DraftItemState(
                        itemName = item.itemName,
                        metal = runCatching { MetalType.valueOf(item.metal) }.getOrDefault(MetalType.GOLD),
                        purity = item.purity,
                        grossWt = BigDecimal.valueOf(item.grossWeightMg, 3).toPlainString(),
                        lessWt = BigDecimal.valueOf(item.lessWeightMg, 3).toPlainString(),
                        rateRupees = BigDecimal.valueOf(item.ratePerGramPaise, 2).stripTrailingZeros().toPlainString(),
                        makingType = runCatching { MakingType.valueOf(item.makingType) }.getOrDefault(MakingType.PERCENTAGE),
                        makingInput = BigDecimal.valueOf(item.makingInputScaled, 2).stripTrailingZeros().toPlainString(),
                        stoneRupees = BigDecimal.valueOf(item.stoneChargePaise, 2).stripTrailingZeros().toPlainString(),
                        huid = item.huid ?: ""
                    )
                }
            } else {
                listOf(DraftItemState(rateRupees = defaultRateFor(MetalType.GOLD, "22K")))
            }
        )
    }
    var exchanges by remember(editKey) {
        mutableStateOf<List<DraftExchangeState>>(
            editingBill?.exchanges?.map { ex ->
                DraftExchangeState(
                    metal = runCatching { MetalType.valueOf(ex.metal) }.getOrDefault(MetalType.GOLD),
                    purity = ex.purity,
                    weight = BigDecimal.valueOf(ex.weightMg, 3).toPlainString(),
                    rateRupees = BigDecimal.valueOf(ex.ratePerGramPaise, 2).stripTrailingZeros().toPlainString(),
                    deductionPercent = BigDecimal.valueOf(ex.deductionBps.toLong(), 2).stripTrailingZeros().toPlainString()
                )
            } ?: emptyList()
        )
    }
    var discountType by remember(editKey) {
        mutableStateOf(
            editingBill?.bill?.discountType?.let { runCatching { DiscountType.valueOf(it) }.getOrNull() }
                ?: DiscountType.NONE
        )
    }
    var discountValue by remember(editKey) {
        mutableStateOf(
            editingBill?.bill?.discountInputScaled?.takeIf { it > 0L }
                ?.let { BigDecimal.valueOf(it, 2).stripTrailingZeros().toPlainString() } ?: ""
        )
    }
    var gstEnabled by remember(editKey) { mutableStateOf(editingBill?.bill?.gstEnabled ?: true) }
    var payments by remember(editKey) { mutableStateOf(listOf(DraftPaymentState(PaymentMode.CASH, ""))) }
    var validationError by remember(editKey) { mutableStateOf<String?>(null) }

    // Live calculation preview
    val liveCalcResult by remember(items, exchanges, discountType, discountValue, gstEnabled, payments) {
        derivedStateOf {
            runCatching {
                val itemInputs = items.map { d ->
                    BillItemInput(
                        itemName = d.itemName.ifBlank { "Item" },
                        metal = d.metal,
                        purity = d.purity,
                        grossWeightGrams = d.grossWt.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        lessWeightGrams = d.lessWt.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        ratePerGramPaise = ((d.rateRupees.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                            .multiply(BigDecimal("100"))).toLong(),
                        makingType = d.makingType,
                        makingInput = d.makingInput.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        stoneChargePaise = ((d.stoneRupees.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                            .multiply(BigDecimal("100"))).toLong(),
                        huid = d.huid.takeIf { it.isNotBlank() }
                    )
                }
                val exInputs = exchanges.map { ex ->
                    ExchangeItemInput(
                        metal = ex.metal,
                        purity = ex.purity,
                        weightGrams = ex.weight.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        ratePerGramPaise = ((ex.rateRupees.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                            .multiply(BigDecimal("100"))).toLong(),
                        deductionPercent = ex.deductionPercent.toBigDecimalOrNull() ?: BigDecimal.ZERO
                    )
                }
                val payInputs = payments.mapNotNull { p ->
                    val amt = p.amountRupees.toBigDecimalOrNull() ?: return@mapNotNull null
                    if (amt <= BigDecimal.ZERO) return@mapNotNull null
                    PaymentEntryInput(p.mode, amt.multiply(BigDecimal("100")).toLong())
                }
                BillingCalculator.calculateBill(
                    BillCalculationInput(
                        items = itemInputs,
                        exchanges = exInputs,
                        discountType = discountType,
                        discountValue = discountValue.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        gstEnabled = gstEnabled,
                        payments = payInputs
                    )
                )
            }.getOrNull()
        }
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (editingBill != null) "Edit Bill (${editingBill.bill.billNumber})" else "Naya Bill Banao",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = DarkMaroon
                )
                if (editingBill != null && onCancelEdit != null) {
                    TextButton(onClick = onCancelEdit) {
                        Text("Cancel", color = ErrorRed, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Customer Card
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Grahak Ki Jankari", style = MaterialTheme.typography.titleMedium, color = DarkMaroon)
                        TextButton(onClick = {
                            scope.launch {
                                customerResults = onSearchCustomers("")
                                showCustomerSearch = true
                            }
                        }) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = LightMaroon)
                            Spacer(Modifier.width(4.dp))
                            Text("Purana Grahak", color = LightMaroon)
                        }
                    }

                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("Grahak Ka Naam * (Hindi/English)", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customerMobile,
                        onValueChange = { customerMobile = it.filter { ch -> ch.isDigit() }.take(10) },
                        label = { Text("Mobile Number (10 digits, optional)", color = DarkMaroon) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = customerAddress,
                        onValueChange = { customerAddress = it },
                        label = { Text("Pata / Address (optional)", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Items
        itemsIndexed(items) { idx, item ->
            val purities = if (item.metal == MetalType.GOLD) {
                listOf("24K", "22K", "18K", "14K")
            } else {
                listOf("999")
            }
            val grossBd = item.grossWt.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val lessBd = item.lessWt.toBigDecimalOrNull() ?: BigDecimal.ZERO
            val netBd = grossBd.subtract(lessBd).max(BigDecimal.ZERO)
            val liveItemCalc = runCatching {
                BillingCalculator.calculateItem(
                    BillItemInput(
                        itemName = item.itemName.ifBlank { "Item" },
                        metal = item.metal,
                        purity = item.purity,
                        grossWeightGrams = grossBd,
                        lessWeightGrams = lessBd,
                        ratePerGramPaise = ((item.rateRupees.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                            .multiply(BigDecimal("100"))).toLong(),
                        makingType = item.makingType,
                        makingInput = item.makingInput.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                        stoneChargePaise = ((item.stoneRupees.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                            .multiply(BigDecimal("100"))).toLong(),
                        huid = item.huid.takeIf { it.isNotBlank() }
                    )
                )
            }.getOrNull()

            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Item #${idx + 1}", fontWeight = FontWeight.Bold, color = DarkMaroon, fontSize = 16.sp)
                        if (items.size > 1) {
                            IconButton(onClick = { items = items.toMutableList().also { it.removeAt(idx) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = ErrorRed)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = item.itemName,
                        onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(itemName = v) } },
                        label = { Text("Item Ka Naam * (e.g. Gold Chain)", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetalType.entries.forEach { m ->
                            FilterChip(
                                selected = item.metal == m,
                                onClick = {
                                    val newPurity = if (m == MetalType.GOLD) "22K" else "999"
                                    items = items.toMutableList().also {
                                        it[idx] = item.copy(metal = m, purity = newPurity, rateRupees = defaultRateFor(m, newPurity))
                                    }
                                },
                                colors = mantuFilterChipColors(),
                                border = mantuFilterChipBorder(),
                                label = { Text(m.displayName, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        purities.forEach { p ->
                            FilterChip(
                                selected = item.purity == p,
                                onClick = {
                                    items = items.toMutableList().also {
                                        it[idx] = item.copy(purity = p, rateRupees = defaultRateFor(item.metal, p))
                                    }
                                },
                                colors = mantuFilterChipColors(),
                                border = mantuFilterChipBorder(),
                                label = { Text(p, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = item.grossWt,
                            onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(grossWt = v) } },
                            label = { Text("Gross Wt (g)", color = DarkMaroon) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = mantuTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = item.lessWt,
                            onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(lessWt = v) } },
                            label = { Text("Less Wt (g)", color = DarkMaroon) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = mantuTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Net Weight (Auto): ${IndianFormatters.formatWeight(netBd)} g",
                        fontWeight = FontWeight.SemiBold,
                        color = DarkMaroon,
                        fontSize = 14.sp
                    )

                    OutlinedTextField(
                        value = item.rateRupees,
                        onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(rateRupees = v) } },
                        label = { Text("Rate / gram (Rs)", color = DarkMaroon) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MakingType.entries.forEach { mt ->
                            FilterChip(
                                selected = item.makingType == mt,
                                onClick = { items = items.toMutableList().also { it[idx] = item.copy(makingType = mt) } },
                                colors = mantuFilterChipColors(),
                                border = mantuFilterChipBorder(item.makingType == mt),
                                label = { Text("Making ${mt.displayName}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = item.makingInput,
                            onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(makingInput = v) } },
                            label = { Text("Making (${item.makingType.displayName})", color = DarkMaroon) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = mantuTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = item.stoneRupees,
                            onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(stoneRupees = v) } },
                            label = { Text("Stone (Rs)", color = DarkMaroon) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = mantuTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = item.huid,
                        onValueChange = { v -> items = items.toMutableList().also { it[idx] = item.copy(huid = v) } },
                        label = { Text("HUID / Hallmark No. (optional)", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (liveItemCalc != null) {
                        Text(
                            text = "Item Total: ${IndianFormatters.formatPaiseDecimal(liveItemCalc.itemAmountPaise)}",
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = SuccessGreen
                        )
                    }
                }
            }
        }

        item {
            MantuSecondaryButton(
                text = "+ Aur Item Jodein",
                onClick = {
                    items = items + DraftItemState(rateRupees = defaultRateFor(MetalType.GOLD, "22K"))
                }
            )
        }

        // Discount & GST
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("GST Bill (3% Metal, 5% Making)", fontWeight = FontWeight.Bold, color = DarkMaroon)
                        Switch(
                            checked = gstEnabled,
                            onCheckedChange = { gstEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = LightGold,
                                checkedTrackColor = DarkMaroon,
                                uncheckedThumbColor = DarkMaroon,
                                uncheckedTrackColor = CreamBackground,
                                uncheckedBorderColor = Gold
                            )
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DiscountType.entries.forEach { dt ->
                            FilterChip(
                                selected = discountType == dt,
                                onClick = { discountType = dt },
                                colors = mantuFilterChipColors(),
                                border = mantuFilterChipBorder(discountType == dt),
                                label = { Text(when (dt) { DiscountType.NONE -> "No Discount"; DiscountType.FIXED -> "Rs Chhoot"; DiscountType.PERCENTAGE -> "% Chhoot" }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }

                    if (discountType != DiscountType.NONE) {
                        OutlinedTextField(
                            value = discountValue,
                            onValueChange = { discountValue = it },
                            label = { Text(if (discountType == DiscountType.FIXED) "Discount Amount (Rs)" else "Discount (%)", color = DarkMaroon) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = mantuTextFieldColors(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Payments (No UPI QR Code)
        if (editingBill != null) {
            item {
                MantuCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Payments", fontWeight = FontWeight.Bold, color = DarkMaroon)
                        Text(
                            text = "Already Paid: ${IndianFormatters.formatPaiseDecimal(editingBill.bill.paidAmountPaise)} (Payment jama/manage karne ke liye Bill Detail kholein)",
                            fontSize = 13.sp,
                            color = MutedText
                        )
                    }
                }
            }
        } else {
        item {
            MantuCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Payment Jama", fontWeight = FontWeight.Bold, color = DarkMaroon)
                        TextButton(onClick = { payments = payments + DraftPaymentState(PaymentMode.UPI, "") }) {
                            Text("+ Aur Mode", color = LightMaroon, fontWeight = FontWeight.Bold)
                        }
                    }
                    payments.forEachIndexed { idx, p ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                PaymentMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = p.mode == mode,
                                        onClick = { payments = payments.toMutableList().also { it[idx] = p.copy(mode = mode) } },
                                        colors = mantuFilterChipColors(),
                                        border = mantuFilterChipBorder(p.mode == mode),
                                        label = { Text(mode.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = p.amountRupees,
                                    onValueChange = { v -> payments = payments.toMutableList().also { it[idx] = p.copy(amountRupees = v) } },
                                    label = { Text("${p.mode.displayName} Rakam (Rs)", color = DarkMaroon) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    colors = mantuTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                                if (payments.size > 1) {
                                    IconButton(onClick = { payments = payments.toMutableList().also { it.removeAt(idx) } }) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = ErrorRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Live Summary
        if (liveCalcResult != null) {
            val calc = liveCalcResult!!
            item {
                MantuCard(containerColor = DarkMaroon) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Bill Hisaab", color = LightGold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Subtotal: ${IndianFormatters.formatPaiseDecimal(calc.subtotalPaise)}", color = CreamBackground)
                        if (calc.discountAmountPaise > 0L) {
                            Text("Discount: -${IndianFormatters.formatPaiseDecimal(calc.discountAmountPaise)}", color = CreamBackground)
                        }
                        if (calc.gstEnabled) {
                            Text("Total GST: ${IndianFormatters.formatPaiseDecimal(calc.totalGstPaise)}", color = CreamBackground)
                        }
                        if (calc.exchangeValuePaise > 0L) {
                            Text("Exchange: -${IndianFormatters.formatPaiseDecimal(calc.exchangeValuePaise)}", color = CreamBackground)
                        }
                        HorizontalDivider(color = Gold, modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "GRAND TOTAL: ${IndianFormatters.formatPaiseDecimal(calc.grandTotalPaise)}",
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 22.sp,
                            color = LightGold
                        )
                        Text(
                            text = "Paid: ${IndianFormatters.formatPaiseDecimal(calc.totalPaidPaise)} · Balance Due: ${IndianFormatters.formatPaiseDecimal(calc.balanceDuePaise)}",
                            color = CreamBackground,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        if (!validationError.isNullOrBlank()) {
            item {
                Text(text = validationError!!, color = ErrorRed, fontWeight = FontWeight.Bold)
            }
        }

        item {
            val canBill = licenseState != LicenseAccessState.GRACE_EXPIRED_LOCKED &&
                licenseState != LicenseAccessState.REVOKED
            MantuPrimaryButton(
                text = if (editingBill != null) "Update Bill & Preview" else "Save Bill & Preview",
                enabled = canBill,
                onClick = {
                    validationError = null
                    if (customerName.isBlank()) {
                        validationError = "Grahak ka naam likhna zaroori hai."
                        return@MantuPrimaryButton
                    }
                    if (customerMobile.isNotBlank() && customerMobile.length != 10) {
                        validationError = "Mobile number 10 digit ka hona chahiye."
                        return@MantuPrimaryButton
                    }
                    val built = runCatching {
                        val itemInputs = items.map { d ->
                            BillItemInput(
                                itemName = d.itemName,
                                metal = d.metal,
                                purity = d.purity,
                                grossWeightGrams = d.grossWt.toBigDecimalOrNull() ?: throw IllegalArgumentException("Sahi Gross Weight daalein"),
                                lessWeightGrams = d.lessWt.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                                ratePerGramPaise = ((d.rateRupees.toBigDecimalOrNull() ?: throw IllegalArgumentException("Sahi Rate daalein"))
                                    .multiply(BigDecimal("100"))).toLong(),
                                makingType = d.makingType,
                                makingInput = d.makingInput.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                                stoneChargePaise = ((d.stoneRupees.toBigDecimalOrNull() ?: BigDecimal.ZERO)
                                    .multiply(BigDecimal("100"))).toLong(),
                                huid = d.huid.takeIf { it.isNotBlank() }
                            )
                        }
                        val exInputs = exchanges.map { ex ->
                            ExchangeItemInput(
                                metal = ex.metal,
                                purity = ex.purity,
                                weightGrams = ex.weight.toBigDecimalOrNull() ?: throw IllegalArgumentException("Exchange weight sahi daalein"),
                                ratePerGramPaise = ((ex.rateRupees.toBigDecimalOrNull() ?: throw IllegalArgumentException("Exchange rate sahi daalein"))
                                    .multiply(BigDecimal("100"))).toLong(),
                                deductionPercent = ex.deductionPercent.toBigDecimalOrNull() ?: BigDecimal.ZERO
                            )
                        }
                        val payInputs = payments.mapNotNull { p ->
                            val amt = p.amountRupees.toBigDecimalOrNull() ?: return@mapNotNull null
                            if (amt <= BigDecimal.ZERO) return@mapNotNull null
                            PaymentEntryInput(p.mode, amt.multiply(BigDecimal("100")).toLong())
                        }
                        BillCalculationInput(
                            items = itemInputs,
                            exchanges = exInputs,
                            discountType = discountType,
                            discountValue = discountValue.toBigDecimalOrNull() ?: BigDecimal.ZERO,
                            gstEnabled = gstEnabled,
                            payments = payInputs
                        )
                    }
                    built.onSuccess { input ->
                        val targetDate = editingBill?.bill?.billDate
                            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                            ?: LocalDate.now()
                        onCreateBill(
                            customerName,
                            customerMobile.takeIf { it.isNotBlank() },
                            customerAddress.takeIf { it.isNotBlank() },
                            targetDate,
                            input
                        )
                    }.onFailure { err ->
                        validationError = err.message ?: "Bill details check karein"
                    }
                }
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showCustomerSearch) {
        var dialogQuery by remember { mutableStateOf(customerName) }
        val filteredCustomers = remember(customerResults, dialogQuery) {
            val q = dialogQuery.trim()
            if (q.isEmpty()) customerResults
            else customerResults.filter {
                it.name.contains(q, ignoreCase = true) ||
                    (it.mobile?.contains(q, ignoreCase = true) == true) ||
                    (it.address?.contains(q, ignoreCase = true) == true)
            }
        }
        AlertDialog(
            onDismissRequest = { showCustomerSearch = false },
            containerColor = IvoryCard,
            title = { Text("Purana Grahak Chunein", color = DarkMaroon, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dialogQuery,
                        onValueChange = { dialogQuery = it },
                        label = { Text("Naam ya Mobile khojein", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (filteredCustomers.isEmpty()) {
                        Text("Koi purana grahak nahi mila.", color = MutedText)
                    } else {
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredCustomers.size) { i ->
                                val c = filteredCustomers[i]
                                TextButton(
                                    onClick = {
                                        customerName = c.name
                                        customerMobile = c.mobile ?: ""
                                        customerAddress = c.address ?: ""
                                        showCustomerSearch = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${c.name} (${c.mobile ?: "No Mobile"})",
                                        color = DarkMaroon,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCustomerSearch = false }) {
                    Text("Band Karein", color = DarkMaroon, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
