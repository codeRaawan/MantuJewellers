package com.mantujewellers.billing.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.core.ShopIdentity
import com.mantujewellers.billing.ui.components.MantuCard
import com.mantujewellers.billing.ui.components.MantuPrimaryButton
import com.mantujewellers.billing.ui.components.MantuSecondaryButton
import com.mantujewellers.billing.ui.components.mantuFilterChipBorder
import com.mantujewellers.billing.ui.components.mantuFilterChipColors
import com.mantujewellers.billing.ui.components.mantuTextFieldColors
import com.mantujewellers.billing.ui.theme.*

@Composable
fun LoginScreen(
    isLoading: Boolean,
    errorMessage: String?,
    initialUrl: String,
    initialAnonKey: String,
    onSaveServerConfig: (String, String) -> Unit,
    onLogin: (String, String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var showServerSetup by remember { mutableStateOf(initialUrl.isBlank() || initialAnonKey.isBlank()) }
    var sbUrl by remember { mutableStateOf(initialUrl) }
    var sbKey by remember { mutableStateOf(initialAnonKey) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = ShopIdentity.SHOP_NAME,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            letterSpacing = 2.sp,
            color = DarkMaroon
        )
        Text(
            text = "GST Billing & Hisaab",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = DarkMaroon
        )

        Spacer(modifier = Modifier.height(24.dp))

        MantuCard {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Staff / Owner Login",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = DarkMaroon
                )
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email / Username", color = DarkMaroon) },
                    singleLine = true,
                    colors = mantuTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password", color = DarkMaroon) },
                    singleLine = true,
                    colors = mantuTextFieldColors(),
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password",
                                tint = DarkMaroon
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage,
                        color = ErrorRed,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                MantuPrimaryButton(
                    text = if (isLoading) "Check ho raha hai..." else "Login Karo",
                    enabled = !isLoading && email.isNotBlank() && password.isNotBlank(),
                    onClick = { onLogin(email, password) }
                )

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(
                    onClick = { showServerSetup = !showServerSetup },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = if (showServerSetup) "Server Setup Chhupayein" else "Supabase Server Setup",
                        color = DarkMaroon,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (showServerSetup) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = sbUrl,
                        onValueChange = { sbUrl = it },
                        label = { Text("Supabase Project URL", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = sbKey,
                        onValueChange = { sbKey = it },
                        label = { Text("Supabase Anon Key", color = DarkMaroon) },
                        singleLine = true,
                        colors = mantuTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    MantuSecondaryButton(
                        text = "Server Config Save Karo",
                        onClick = { onSaveServerConfig(sbUrl, sbKey) }
                    )
                }
            }
        }
    }
}

@Composable
fun DeviceActivationScreen(
    isLoading: Boolean,
    errorMessage: String?,
    onActivate: (activationKey: String, deviceCode: String) -> Unit,
    onLogout: () -> Unit
) {
    var activationKey by remember { mutableStateOf("") }
    var selectedCode by remember { mutableStateOf("MJ-M") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreamBackground)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Device Activation",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = DarkMaroon
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Is phone ko MANTU JEWELLERS license se jodein (Max 3 devices: MJ-M, MJ-O, MJ-L)",
            fontSize = 14.sp,
            color = DarkMaroon
        )
        Spacer(modifier = Modifier.height(20.dp))

        MantuCard {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Device Role Chunein", fontWeight = FontWeight.Bold, color = DarkMaroon)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = selectedCode == "MJ-M",
                        onClick = { selectedCode = "MJ-M" },
                        colors = mantuFilterChipColors(),
                        border = mantuFilterChipBorder(),
                        label = { Text("Shop Phone (MJ-M)", fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = selectedCode == "MJ-O",
                        onClick = { selectedCode = "MJ-O" },
                        colors = mantuFilterChipColors(),
                        border = mantuFilterChipBorder(),
                        label = { Text("Owner Phone (MJ-O)", fontWeight = FontWeight.Bold) }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = activationKey,
                    onValueChange = { activationKey = it },
                    label = { Text("Activation Key", color = DarkMaroon) },
                    singleLine = true,
                    colors = mantuTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = errorMessage, color = ErrorRed, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(18.dp))

                MantuPrimaryButton(
                    text = if (isLoading) "Verify ho raha hai..." else "Device Activate Karo",
                    enabled = !isLoading && activationKey.isNotBlank(),
                    onClick = { onActivate(activationKey, selectedCode) }
                )

                Spacer(modifier = Modifier.height(10.dp))
                TextButton(onClick = onLogout, modifier = Modifier.align(Alignment.End)) {
                    Text("Dusre account se login karein", color = DarkMaroon, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
