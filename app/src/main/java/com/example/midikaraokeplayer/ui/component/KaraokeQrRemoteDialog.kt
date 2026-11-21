package com.example.midikaraokeplayer.ui.component

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.midikaraokeplayer.ui.theme.KaraokeBorderNeon
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceVariant
import com.example.midikaraokeplayer.ui.theme.MidnightNavyPanel
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.util.QrCodeHelper

/**
 * Wireless Smartphone QR Code Remote Dialog.
 *
 * Displays a clean, high-contrast QR code for instant smartphone connection
 * to search songs, reserve, and cheer from any mobile browser.
 */
@Composable
fun KaraokeQrRemoteDialog(
    serverUrl: String,
    adminPassword: String = "BosSingAdmin",
    cachedBitmap: Bitmap? = null,
    onDismissRequest: () -> Unit
) {
    var isDoneFocused by remember { mutableStateOf(false) }
    val doneFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            doneFocusRequester.requestFocus()
        } catch (_: Exception) {}
    }

    val qrContent = if (serverUrl.contains("?")) "$serverUrl&qr=1" else if (serverUrl.endsWith("/")) "${serverUrl}?qr=1" else "$serverUrl/?qr=1"
    val qrBitmap: Bitmap? = cachedBitmap ?: remember(qrContent) {
        QrCodeHelper.generateQrBitmap(
            content = qrContent,
            width = 512,
            height = 512,
            darkColor = android.graphics.Color.BLACK,
            lightColor = android.graphics.Color.WHITE
        )
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = KaraokeSurfaceVariant,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .widthIn(max = 280.dp)
            .border(1.5.dp, KaraokeBorderNeon, RoundedCornerShape(18.dp))
            .shadow(16.dp, RoundedCornerShape(18.dp), spotColor = NeonCyan),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.2f))
                        .border(1.dp, NeonCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = "Remote",
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Remote",
                    color = SoftWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PoppinsFontFamily,
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // High-Resolution QR Code Image Container (Compact 180dp)
                Box(
                    modifier = Modifier
                        .size(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Scan QR Code",
                            modifier = Modifier.size(164.dp)
                        )
                    } else {
                        Text(
                            text = "Generating...",
                            color = Color.Black,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Scan with phone camera to connect",
                    color = SoftWhite.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismissRequest,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDoneFocused) NeonCyan else Color(0xFF1E2640),
                    contentColor = if (isDoneFocused) Color.Black else NeonCyan
                ),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = if (isDoneFocused) 2.5.dp else 1.dp,
                    color = if (isDoneFocused) Color.White else NeonCyan
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .focusRequester(doneFocusRequester)
                    .onFocusChanged { isDoneFocused = it.isFocused }
                    .scale(if (isDoneFocused) 1.03f else 1.0f)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = { onDismissRequest() },
                            onTap = { onDismissRequest() }
                        )
                    }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_ENTER,
                                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                android.view.KeyEvent.KEYCODE_DPAD_CENTER -> {
                                    onDismissRequest()
                                    return@onPreviewKeyEvent true
                                }
                            }
                        }
                        false
                    }
            ) {
                Text(
                    text = "DONE",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = PoppinsFontFamily,
                    letterSpacing = 1.sp
                )
            }
        }
    )
}
