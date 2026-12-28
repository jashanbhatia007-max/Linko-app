package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.auth.signInAnonymouslyLinko
import com.example.crypto.LinkoCrypto
import com.example.data.MediaUtils
import com.example.data.RecoveryKeyDoc
import com.example.ui.LinkoViewModel
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.LinkoAvatar
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.theme.LinkoThemeTokens
import com.example.ui.theme.SignalGreen

/**
 * CRITICAL RECOVERY FLOW:
 * Stays open when Firebase signs in anonymously — NEVER redirects to Create New Profile.
 * Preserves key & backup file state across sign-in, displays the matched previous profile card,
 * and atomically transfers handle/linkoId/recoveryKey via write-only /recoveryTransfers/{oldUid}.
 */
@Composable
fun RecoveryScreen(
    isSignedIn: Boolean,
    viewModel: LinkoViewModel?,
    initialKey: String = "",
    initialBackupContent: String? = null,
    initialBackupName: String? = null,
    onKeyStateChanged: (key: String, backupContent: String?, backupName: String?) -> Unit = { _, _, _ -> },
    onSignedInKeepRecoveryOpen: () -> Unit,
    onRestoredToChats: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var secretKeyInput by remember { mutableStateOf(initialKey) }
    var backupFileName by remember { mutableStateOf(initialBackupName) }
    var backupFileContent by remember { mutableStateOf(initialBackupContent) }
    var matchedDoc by remember { mutableStateOf<RecoveryKeyDoc?>(null) }
    var pendingAutoLookup by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!text.isNullOrBlank()) {
                    backupFileContent = text
                    backupFileName = MediaUtils.queryFileName(context, uri) ?: "backup.linko-backup"
                    errorMsg = null
                    onKeyStateChanged(secretKeyInput, backupFileContent, backupFileName)
                }
            } catch (_: Exception) {
                errorMsg = "Could not read backup file."
            }
        }
    }

    // Automatically run lookup as soon as anonymous session finishes initializing
    LaunchedEffect(isSignedIn, viewModel, pendingAutoLookup) {
        if (isSignedIn && viewModel != null && pendingAutoLookup && secretKeyInput.isNotBlank()) {
            pendingAutoLookup = false
            val norm = LinkoCrypto.normalizeBackupKey(secretKeyInput)
            isBusy = true
            viewModel.lookupRecovery(norm) { res ->
                isBusy = false
                res.onSuccess { doc ->
                    if (doc == null) errorMsg = "No profile matches that secret backup key."
                    else matchedDoc = doc
                }.onFailure { errorMsg = it.localizedMessage ?: "Lookup failed." }
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.border,
        focusedTextColor = c.textPrimary,
        unfocusedTextColor = c.textPrimary,
        focusedLabelColor = c.textSecondary,
        unfocusedLabelColor = c.textTertiary,
        cursorColor = c.accent,
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surface
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("recovery_back_button")) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
            }
            Spacer(Modifier.width(4.dp))
            Column {
                LinkoEyebrow(text = "Cryptographic Recovery")
                Text("Restore Profile", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            }
        }

        Text(
            text = "Enter your secret LINKO backup key (and optionally attach your .linko-backup file to restore your E2EE private keys). We verify the SHA-256 proof server-side without ever uploading your raw key.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary
        )

        OutlinedTextField(
            value = secretKeyInput,
            onValueChange = {
                secretKeyInput = it.uppercase().take(32)
                matchedDoc = null
                errorMsg = null
                onKeyStateChanged(secretKeyInput, backupFileContent, backupFileName)
            },
            label = { Text("Secret Backup Key") },
            placeholder = { Text("LINKO-XXXX-XXXX-XXXX-XXXX") },
            leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null, tint = c.accent) },
            textStyle = MaterialTheme.typography.labelLarge,
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = fieldColors,
            modifier = Modifier.fillMaxWidth().testTag("recovery_key_input")
        )

        OutlinedButton(
            onClick = { filePicker.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("attach_backup_file_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, if (backupFileContent != null) SignalGreen else c.border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary)
        ) {
            Icon(
                if (backupFileContent != null) Icons.Outlined.CheckCircle else Icons.Outlined.UploadFile,
                contentDescription = null,
                tint = if (backupFileContent != null) SignalGreen else c.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                backupFileName ?: "Attach .linko-backup file (optional)",
                style = MaterialTheme.typography.titleSmall
            )
        }

        if (matchedDoc == null) {
            Button(
                onClick = {
                    val norm = LinkoCrypto.normalizeBackupKey(secretKeyInput)
                    if (norm.length < 16) {
                        errorMsg = "Enter a valid LINKO-XXXX-XXXX-XXXX-XXXX backup key."
                        return@Button
                    }
                    isBusy = true
                    errorMsg = null
                    onKeyStateChanged(secretKeyInput, backupFileContent, backupFileName)
                    if (!isSignedIn || viewModel == null) {
                        pendingAutoLookup = true
                        signInAnonymouslyLinko(
                            scope = scope,
                            onAuthSuccess = {
                                // Stay strictly on RecoveryScreen — never redirect to Onboarding!
                                onSignedInKeepRecoveryOpen()
                            },
                            onAuthError = { msg ->
                                pendingAutoLookup = false
                                isBusy = false
                                errorMsg = msg
                            }
                        )
                    } else {
                        viewModel.lookupRecovery(norm) { res ->
                            isBusy = false
                            res.onSuccess { doc ->
                                if (doc == null) errorMsg = "No profile matches that secret backup key."
                                else matchedDoc = doc
                            }.onFailure { errorMsg = it.localizedMessage ?: "Lookup failed." }
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("find_backup_profile_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.textPrimary, contentColor = c.canvas)
            ) {
                if (isBusy) {
                    CircularProgressIndicator(Modifier.size(18.dp), c.canvas, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Verifying Key…", style = MaterialTheme.typography.titleMedium)
                } else {
                    Text("Find My Profile", style = MaterialTheme.typography.titleMedium)
                }
            }
        }

        matchedDoc?.let { target ->
            DotMatrixDivider()
            LinkoCard(
                borderColor = SignalGreen.copy(alpha = 0.6f),
                contentPadding = PaddingValues(18.dp)
            ) {
                LinkoEyebrow(text = "Match Verified", dotColor = SignalGreen)
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LinkoAvatar(displayName = target.displayName, colorHex = target.avatarColor, size = 56.dp)
                    Column {
                        Text(target.displayName, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                        Text("@${target.handle}", style = MaterialTheme.typography.labelLarge, color = c.accent)
                        Text(target.linkoId, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        isBusy = true
                        errorMsg = null
                        viewModel?.restoreRecoveryProfile(
                            rawKey = secretKeyInput,
                            target = target,
                            encryptedBackupContent = backupFileContent
                        ) { res ->
                            isBusy = false
                            res.onSuccess { onRestoredToChats() }
                                .onFailure { errorMsg = it.localizedMessage ?: "Restore failed." }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("restore_profile_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White)
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Restoring Identity…")
                    } else {
                        Text(
                            if (backupFileContent != null) "Restore Profile & Keys" else "Restore This Profile",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }

        if (!errorMsg.isNullOrBlank()) {
            LinkoCard(backgroundColor = c.accentSoft, borderColor = c.accent.copy(alpha = 0.5f)) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
            }
        }
    }
}
