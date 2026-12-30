package com.example.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LinkoThemeTokens

@Composable
fun AppLockOverlay(
    title: String = "LINKO Locked",
    subtitle: String = "Enter your 4-digit PIN to continue",
    allowDismiss: Boolean = false,
    onDismiss: () -> Unit = {},
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    var entered by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val keyguard = remember(context) {
        context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }
    val deviceUnlockLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onUnlocked()
        }
    }

    fun appendDigit(digit: String) {
        if (entered.length >= 4) return
        errorMsg = null
        val next = entered + digit
        entered = next
        if (next.length == 4) {
            if (onVerifyPin(next)) {
                entered = ""
                onUnlocked()
            } else {
                errorMsg = "Incorrect PIN. Try again."
                entered = ""
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.canvas
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DotMatrixPattern(modifier = Modifier.fillMaxSize(), dotColor = c.dotMatrix.copy(alpha = 0.5f))

            if (allowDismiss) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.surface)
                            .border(1.dp, c.border, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Locked",
                            tint = c.accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    LinkoEyebrow(text = "App Lock")
                    Spacer(Modifier.height(6.dp))
                    Text(title, style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(28.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        repeat(4) { i ->
                            val filled = i < entered.length
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) c.accent else c.surfaceHigh)
                                    .border(1.5.dp, if (filled) c.accent else c.border, CircleShape)
                            )
                        }
                    }
                    if (errorMsg != null) {
                        Spacer(Modifier.height(14.dp))
                        Text(errorMsg!!, style = MaterialTheme.typography.bodySmall, color = c.accent)
                    } else {
                        Spacer(Modifier.height(30.dp))
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            row.forEach { d ->
                                PinKeyButton(label = d, onClick = { appendDigit(d) })
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (keyguard?.isDeviceSecure == true) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        @Suppress("DEPRECATION")
                                        val intent = keyguard.createConfirmDeviceCredentialIntent(
                                            "Unlock LINKO",
                                            "Verify your screen lock to open LINKO"
                                        )
                                        if (intent != null) deviceUnlockLauncher.launch(intent)
                                    }
                                    .testTag("app_lock_biometric_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Fingerprint,
                                    contentDescription = "Unlock with device security",
                                    tint = c.accent,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        } else {
                            Spacer(Modifier.size(72.dp))
                        }

                        PinKeyButton(label = "0", onClick = { appendDigit("0") })

                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .clickable {
                                    if (entered.isNotEmpty()) {
                                        entered = entered.dropLast(1)
                                        errorMsg = null
                                    }
                                }
                                .testTag("app_lock_backspace_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Backspace,
                                contentDescription = "Backspace",
                                tint = c.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(label: String, onClick: () -> Unit) {
    val c = LinkoThemeTokens.colors
    Surface(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag("pin_key_$label"),
        shape = CircleShape,
        color = c.surface,
        border = BorderStroke(1.dp, c.border)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp
                ),
                color = c.textPrimary
            )
        }
    }
}

@Composable
fun SetPinDialog(
    hasExistingPin: Boolean,
    onDismiss: () -> Unit,
    onSavePin: (String) -> Unit,
    onDisablePin: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    var firstPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var stage by remember { mutableStateOf(0) } // 0 = enter, 1 = confirm
    var error by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.border)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        LinkoEyebrow(text = "Security")
                        Text(
                            if (stage == 0) (if (hasExistingPin) "New 4-Digit PIN" else "Set App Lock PIN")
                            else "Confirm PIN",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.textPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(14.dp))
                val active = if (stage == 0) firstPin else confirmPin
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { i ->
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (i < active.length) c.accent else c.surfaceHigh)
                                .border(1.dp, if (i < active.length) c.accent else c.border, CircleShape)
                        )
                    }
                }
                if (error != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(error!!, style = MaterialTheme.typography.bodySmall, color = c.accent)
                }
                Spacer(Modifier.height(18.dp))
                val pad = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "⌫"))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pad.forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            r.forEach { key ->
                                if (key.isEmpty()) {
                                    Spacer(Modifier.size(64.dp))
                                } else {
                                    Surface(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                error = null
                                                if (key == "⌫") {
                                                    if (stage == 0 && firstPin.isNotEmpty()) firstPin = firstPin.dropLast(1)
                                                    if (stage == 1 && confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                                                } else {
                                                    if (stage == 0 && firstPin.length < 4) {
                                                        firstPin += key
                                                        if (firstPin.length == 4) stage = 1
                                                    } else if (stage == 1 && confirmPin.length < 4) {
                                                        confirmPin += key
                                                        if (confirmPin.length == 4) {
                                                            if (confirmPin == firstPin) {
                                                                onSavePin(firstPin)
                                                                onDismiss()
                                                            } else {
                                                                error = "PINs did not match."
                                                                confirmPin = ""
                                                                firstPin = ""
                                                                stage = 0
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                        shape = CircleShape,
                                        color = c.surfaceHigh,
                                        border = BorderStroke(1.dp, c.border)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(key, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (hasExistingPin) {
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(
                        onClick = {
                            onDisablePin()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, c.accent.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.accent)
                    ) {
                        Text("Disable App Lock")
                    }
                }
            }
        }
    }
}
