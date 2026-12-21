package com.meowcenzo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meowcenzo.NativePlayer
import com.meowcenzo.data.AppLog
import com.meowcenzo.ui.theme.Accent
import com.meowcenzo.ui.theme.SurfaceCard
import com.meowcenzo.ui.theme.TextMuted
import com.meowcenzo.ui.theme.TextPrimary
import com.meowcenzo.ui.theme.TextSecondary
import com.meowcenzo.viewmodel.PlayerViewModel

@Composable
fun DebugLogScreen(
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var refresh by remember { mutableIntStateOf(0) }

    val lastError = remember(refresh) {
        runCatching { NativePlayer.getLastError() }.getOrNull().orEmpty()
    }
    val kotlinLog = remember(refresh) { AppLog.dump() }
    val nativeLog = remember(refresh) {
        runCatching { NativePlayer.getNativeLog() }.getOrDefault("(native log unavailable)")
    }
    val combined = buildString {
        appendLine("=== LAST NATIVE ERROR ===")
        appendLine(lastError.ifBlank { "(none)" })
        appendLine()
        appendLine("=== KOTLIN LOG ===")
        appendLine(kotlinLog)
        appendLine()
        appendLine("=== NATIVE (RUST) LOG ===")
        appendLine(nativeLog)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF08080A))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "DEBUG // LOG & CRASH INFO",
                color = Accent,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "CLOSE",
                color = TextPrimary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .border(1.dp, Color(0xFF2A2A36))
                    .clickable { viewModel.showDebugLog = false }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LogButton("REFRESH") { refresh++ }
            LogButton("COPY") { clipboard.setText(AnnotatedString(combined)) }
            LogButton("CLEAR") {
                AppLog.clear()
                runCatching { NativePlayer.clearNativeLog() }
                refresh++
            }
        }

        Spacer(Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(0.dp),
            color = SurfaceCard,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF22222C))
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = "LAST NATIVE ERROR",
                    color = TextMuted,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = lastError.ifBlank { "(none)" },
                    color = if (lastError.isBlank()) TextSecondary else Color(0xFFFF6B6B),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "KOTLIN LOG (app events / crashes)",
                color = TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = kotlinLog,
                color = TextSecondary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 13.sp
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "NATIVE (RUST) LOG (decoder / AAudio events)",
                color = TextMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = nativeLog.ifBlank { "(native log empty)" },
                color = TextSecondary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun LogButton(label: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(0.dp),
        color = Color(0xFF15151C),
        modifier = Modifier
            .border(1.dp, Color(0xFF282834))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = Accent,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}