package com.pulse.bluetoothdisable.privacy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulse.bluetoothdisable.R

internal val ColorScheme.policyDialogBackground: Color
    get() = if (surface.luminance() < 0.5f) surfaceContainerHigh else surface

@Composable
internal fun PolicyDialog(first: Boolean, onRead: () -> Unit, onDecline: () -> Unit) {
    var finalDecline by remember(first) { mutableStateOf(false) }
    Dialog(onDismissRequest = {}, properties = DialogProperties(
        dismissOnBackPress = false, dismissOnClickOutside = false, usePlatformDefaultWidth = false
    )) {
        Surface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.policyDialogBackground,
            shape = if (first || finalDecline) RoundedCornerShape(28.dp) else RoundedCornerShape(0.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (first || finalDecline) {
                    Text(stringResource(if (finalDecline) R.string.pc_decline_title else R.string.pc_first_title),
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                }
                Text(stringResource(if (finalDecline) R.string.pc_decline_message else if (first) R.string.pc_first_message else R.string.pc_update_message),
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = if (first && !finalDecline) 14.sp else 16.sp,
                    lineHeight = if (first && !finalDecline) 20.sp else 22.sp,
                    color = if (first && !finalDecline) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(24.dp))
                if (!finalDecline) {
                    PolicyButton(R.string.pc_read, onRead)
                }
                if (!first || finalDecline) {
                    if (!finalDecline) Spacer(Modifier.height(8.dp))
                    PolicyButton(R.string.pc_accept, onRead, Color(0xFF4CAF50))
                }
                if (!first || finalDecline) {
                    Spacer(Modifier.height(8.dp))
                    PolicyButton(R.string.pc_decline, { if (finalDecline) onDecline() else finalDecline = true }, Color(0xFFE53935), bottomPadding = if (finalDecline) 0 else 12)
                }
                if (first && !finalDecline) {
                    // Device Owner recovery must remain reachable even before acceptance.
                    TextButton(onClick = { finalDecline = true }) { Text(stringResource(R.string.pc_decline)) }
                }
            }
        }
    }
}

@Composable
private fun PolicyButton(label: Int, action: () -> Unit, color: Color? = null, bottomPadding: Int = 0) {
    Button(onClick = action, modifier = Modifier.fillMaxWidth().padding(bottom = bottomPadding.dp), shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(12.dp),
        colors = if (color == null) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White)) {
        Text(stringResource(label), fontWeight = FontWeight.SemiBold)
    }
}
