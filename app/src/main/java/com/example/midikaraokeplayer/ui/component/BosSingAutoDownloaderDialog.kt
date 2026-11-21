package com.example.midikaraokeplayer.ui.component

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.midikaraokeplayer.ui.theme.KaraokeBorderNeon
import com.example.midikaraokeplayer.ui.theme.KaraokeSurfaceVariant
import com.example.midikaraokeplayer.ui.theme.NeonCyan
import com.example.midikaraokeplayer.ui.theme.NeonGold
import com.example.midikaraokeplayer.ui.theme.PoppinsFontFamily
import com.example.midikaraokeplayer.ui.theme.SoftWhite
import com.example.midikaraokeplayer.ui.theme.VividNeonGreen
import com.example.midikaraokeplayer.util.GDriveDownloaderManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale

/**
 * Automated Google Drive Downloader & Extractor Dialog.
 * Appears when /sdcard/BosSing/ songs.idx & songs.blob are missing on fresh installs.
 * Shows real-time percentage progress, live file extraction tracking, and explicit completion confirmation.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun BosSingAutoDownloaderDialog(
    downloadId: Long = -1L,
    isDownloading: Boolean = false,
    isExtracting: Boolean = false,
    isComplete: Boolean = false,
    isFailed: Boolean = false,
    errorMessage: String = "",
    extractingFileName: String = "",
    extractingProgressPct: Int = 0,
    extractedSongsCount: Int = 0,
    targetStoragePath: String = "/storage/emulated/0/BosSing",
    directProgressPct: Int = 0,
    directDownloadedMbStr: String = "0 MB",
    directTotalMbStr: String = "-- MB",
    hasStoragePermission: Boolean = true,
    onRequestPermission: () -> Unit = {},
    onStartDownload: () -> Unit,
    onSelectLocalZip: () -> Unit,
    onRetry: () -> Unit = onStartDownload,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var progressPct by remember { mutableIntStateOf(0) }
    var downloadedMbStr by remember { mutableStateOf("0 MB") }
    var totalMbStr by remember { mutableStateOf("-- MB") }

    val effectivePct = if (directProgressPct > 0) directProgressPct else progressPct
    val effectiveDownloadedMb = if (directDownloadedMbStr != "0 MB") directDownloadedMbStr else downloadedMbStr
    val effectiveTotalMb = if (directTotalMbStr != "-- MB") directTotalMbStr else totalMbStr

    LaunchedEffect(downloadId, isDownloading) {
        if (isDownloading && downloadId > 0L) {
            while (isActive && isDownloading) {
                val prog = GDriveDownloaderManager.getDownloadProgress(context, downloadId)
                if (prog.progressPercent > 0) {
                    progressPct = prog.progressPercent
                }
                val dMb = (prog.bytesDownloaded / (1024.0 * 1024.0))
                val tMb = (prog.totalBytes / (1024.0 * 1024.0))
                if (dMb > 0) downloadedMbStr = String.format(Locale.US, "%.1f MB", dMb)
                if (tMb > 0) totalMbStr = String.format(Locale.US, "%.1f MB", tMb)
                delay(300L)
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isDownloading && !isExtracting) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading && !isExtracting,
            dismissOnClickOutside = !isDownloading && !isExtracting,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .width(360.dp)
                .border(
                    1.5.dp,
                    when {
                        isComplete -> VividNeonGreen
                        isFailed -> Color(0xFFFF5252)
                        isExtracting -> NeonGold
                        else -> KaraokeBorderNeon
                    },
                    RoundedCornerShape(20.dp)
                )
                .shadow(
                    20.dp,
                    RoundedCornerShape(20.dp),
                    spotColor = when {
                        isComplete -> VividNeonGreen
                        isFailed -> Color(0xFFFF5252)
                        isExtracting -> NeonGold
                        else -> NeonCyan
                    }
                ),
            shape = RoundedCornerShape(20.dp),
            color = KaraokeSurfaceVariant
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. TITLE HEADER & ICON
                val headerColor = when {
                    isComplete -> VividNeonGreen
                    isFailed -> Color(0xFFFF5252)
                    isExtracting -> NeonGold
                    else -> NeonCyan
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(headerColor.copy(alpha = 0.2f))
                            .border(1.dp, headerColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isComplete -> Icons.Default.CheckCircle
                                isFailed -> Icons.Default.ErrorOutline
                                isExtracting -> Icons.Default.FolderZip
                                else -> Icons.Default.CloudDownload
                            },
                            contentDescription = "Status",
                            tint = headerColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = when {
                            isComplete -> "Ready to Sing!"
                            isFailed -> "Download Incomplete"
                            isExtracting -> "Setting Up Songs..."
                            isDownloading -> "Downloading Songs..."
                            else -> "Karaoke Song Pack"
                        },
                        color = SoftWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = PoppinsFontFamily,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 2. MAIN STATE VIEWS
                when {
                    isComplete -> {
                        Text(
                            text = "🎉 Setup Complete!",
                            color = VividNeonGreen,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, VividNeonGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "✅ Song Library Ready",
                                    color = SoftWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "✅ Audio & Sound Effects Loaded",
                                    color = SoftWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "✅ Saved for Offline Playback",
                                    color = Color(0xFF00E676),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VividNeonGreen,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Text("🎤 START SINGING", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    isFailed -> {
                        Text(
                            text = "⚠️ Download Interrupted",
                            color = Color(0xFFFF5252),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = errorMessage.ifBlank { "Please check your internet connection and make sure your device has enough free space." },
                            color = SoftWhite.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (!hasStoragePermission) {
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFFB300),
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(38.dp)
                            ) {
                                Text("📁 ALLOW STORAGE ACCESS", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Text("🔄 RETRY DOWNLOAD", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onSelectLocalZip,
                            border = BorderStroke(1.dp, NeonGold),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(38.dp)
                        ) {
                            Text("📁 CHOOSE LOCAL FILE", color = NeonGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedButton(
                            onClick = onDismiss,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(34.dp)
                        ) {
                            Text("✕ CLOSE", color = SoftWhite.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    isExtracting -> {
                        Text(
                            text = "📦 Setting Up Song Library... ($extractingProgressPct%)",
                            color = NeonGold,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (extractingProgressPct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = NeonGold,
                            trackColor = Color(0xFF1E283C)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Preparing songs and sound effects...",
                            color = SoftWhite.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Almost ready! Please keep the app open.",
                            color = Color(0xFF8F9CAE),
                            fontSize = 10.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    isDownloading -> {
                        Text(
                            text = "☁️ Downloading Songs... ($effectivePct%)",
                            color = NeonCyan,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { (effectivePct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp)),
                            color = NeonCyan,
                            trackColor = Color(0xFF1E283C)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "$effectiveDownloadedMb / $effectiveTotalMb",
                            color = SoftWhite.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Please wait while songs are downloading...",
                            color = Color(0xFF8F9CAE),
                            fontSize = 10.5.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    else -> {
                        Text(
                            text = "Download the song pack to start singing, or choose a file from your device.",
                            color = SoftWhite.copy(alpha = 0.85f),
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Medium
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        if (!hasStoragePermission) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFFFB300).copy(alpha = 0.15f),
                                border = BorderStroke(1.dp, Color(0xFFFFB300)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "⚠️ Storage Access Needed",
                                        color = Color(0xFFFFB300),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Storage access is needed to save your songs for offline use.",
                                        color = SoftWhite.copy(alpha = 0.9f),
                                        fontSize = 10.5.sp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onRequestPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFFFB300),
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(38.dp)
                            ) {
                                Text("📁 ALLOW STORAGE ACCESS", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        Button(
                            onClick = onStartDownload,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(42.dp)
                        ) {
                            Text("☁️ DOWNLOAD SONGS", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onSelectLocalZip,
                            border = BorderStroke(1.dp, NeonGold),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(38.dp)
                        ) {
                            Text("📁 CHOOSE LOCAL FILE", color = NeonGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
