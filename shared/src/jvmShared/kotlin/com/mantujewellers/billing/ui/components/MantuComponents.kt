package com.mantujewellers.billing.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.ui.theme.*

@Composable
fun mantuTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = DarkMaroon,
    unfocusedBorderColor = Gold,
    focusedLabelColor = DarkMaroon,
    unfocusedLabelColor = MutedText,
    focusedTextColor = BodyText,
    unfocusedTextColor = BodyText,
    cursorColor = DarkMaroon,
    focusedContainerColor = IvoryCard,
    unfocusedContainerColor = IvoryCard
)

@Composable
fun mantuFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = IvoryCard,
    labelColor = DarkMaroon,
    iconColor = DarkMaroon,
    selectedContainerColor = DarkMaroon,
    selectedLabelColor = LightGold,
    selectedLeadingIconColor = LightGold
)

@Composable
fun mantuFilterChipBorder(selected: Boolean = false) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = Gold,
    selectedBorderColor = DarkMaroon,
    borderWidth = 1.2.dp,
    selectedBorderWidth = 1.5.dp
)

@Composable
fun MantuCard(
    modifier: Modifier = Modifier,
    borderColor: Color = Gold,
    containerColor: Color = IvoryCard,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        content = content
    )
}

@Composable
fun MantuPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, if (enabled) Gold else Color(0xFFCBBBA0)),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = LightGold,
            contentColor = DarkMaroon,
            disabledContainerColor = Color(0xFFEBE4D8),
            disabledContentColor = Color(0xFF6B4C35)
        )
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MantuSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        border = BorderStroke(1.5.dp, Gold),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = IvoryCard,
            contentColor = DarkMaroon,
            disabledContainerColor = Color(0xFFF2E8D5),
            disabledContentColor = Color(0xFF6B4C35)
        )
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = DarkMaroon
) {
    MantuCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = DarkMaroon.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = valueColor
            )
        }
    }
}

@Composable
fun SyncStatusBadge(status: String) {
    val (bg, fg, label) = when (status) {
        "SYNCED" -> Triple(SuccessGreen.copy(alpha = 0.14f), SuccessGreen, "Synced")
        "FAILED" -> Triple(ErrorRed.copy(alpha = 0.14f), ErrorRed, "Sync Failed")
        else -> Triple(WarningAmber.copy(alpha = 0.16f), WarningAmber, "Sync Pending")
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text = label, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
