package com.mantujewellers.billing.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mantujewellers.billing.core.ShopIdentity
import com.mantujewellers.billing.ui.theme.CreamBackground
import com.mantujewellers.billing.ui.theme.DarkMaroon
import com.mantujewellers.billing.ui.theme.Gold
import com.mantujewellers.billing.ui.theme.LightGold
import kotlinx.coroutines.delay

@Composable
fun NamasteSplashScreen(onFinished: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(2200L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkMaroon)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onFinished() }
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Golden Namaste artwork
            Canvas(modifier = Modifier.size(110.dp)) {
                val w = size.width
                val h = size.height
                val cx = w / 2f

                // Radiant aura rays
                for (angle in listOf(-45f, -22f, 0f, 22f, 45f)) {
                    val rad = Math.toRadians(angle.toDouble() - 90.0)
                    val startR = w * 0.34f
                    val endR = w * 0.44f
                    drawLine(
                        color = Gold,
                        start = Offset(cx + (startR * kotlin.math.cos(rad)).toFloat(), h * 0.45f + (startR * kotlin.math.sin(rad)).toFloat()),
                        end = Offset(cx + (endR * kotlin.math.cos(rad)).toFloat(), h * 0.45f + (endR * kotlin.math.sin(rad)).toFloat()),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                }

                // Left palm
                val leftPalm = Path().apply {
                    moveTo(cx - 2f, h * 0.22f)
                    lineTo(cx - 18f, h * 0.56f)
                    lineTo(cx - 14f, h * 0.78f)
                    lineTo(cx - 2f, h * 0.78f)
                    close()
                }
                drawPath(leftPalm, color = LightGold, style = Stroke(width = 4.5f, join = StrokeJoin.Round))

                // Right palm
                val rightPalm = Path().apply {
                    moveTo(cx + 2f, h * 0.22f)
                    lineTo(cx + 18f, h * 0.56f)
                    lineTo(cx + 14f, h * 0.78f)
                    lineTo(cx + 2f, h * 0.78f)
                    close()
                }
                drawPath(rightPalm, color = LightGold, style = Stroke(width = 4.5f, join = StrokeJoin.Round))

                // Center join line
                drawLine(
                    color = Gold,
                    start = Offset(cx, h * 0.22f),
                    end = Offset(cx, h * 0.80f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = ShopIdentity.SHOP_NAME,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                letterSpacing = 3.sp,
                color = LightGold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            HorizontalDivider(
                modifier = Modifier.width(180.dp),
                thickness = 1.5.dp,
                color = Gold
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = ShopIdentity.SHOP_ADDRESS,
                fontSize = 13.sp,
                color = CreamBackground,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(28.dp))

            Text(
                text = ShopIdentity.WELCOME_MESSAGE,
                fontFamily = FontFamily.Serif,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                color = LightGold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(36.dp))

            Text(
                text = "Aage badhne ke liye kahin bhi tap karein",
                fontSize = 12.sp,
                color = CreamBackground.copy(alpha = 0.65f)
            )
        }
    }
}
