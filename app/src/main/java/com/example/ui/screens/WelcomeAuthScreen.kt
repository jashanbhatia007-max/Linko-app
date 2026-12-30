package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.auth.signInAnonymouslyLinko
import com.example.ui.components.DotMatrixDivider
import com.example.ui.components.DotMatrixPattern
import com.example.ui.components.LinkoCard
import com.example.ui.components.LinkoEyebrow
import com.example.ui.components.LinkoLogoMark
import com.example.ui.theme.LinkoThemeTokens

@Composable
fun WelcomeAuthScreen(
    onAuthSuccess: () -> Unit,
    onOpenRecovery: () -> Unit,
    onOpenOfflineMesh: () -> Unit = {}
) {
    val c = LinkoThemeTokens.colors
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        DotMatrixPattern(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp),
            dotColor = c.dotMatrix.copy(alpha = 0.65f),
            dotRadius = 2.0f,
            spacingPx = 38f
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, c.canvas)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Brand Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LinkoLogoMark(size = 44.dp)
                    Column {
                        Text(
                            text = "LINKO",
                            style = MaterialTheme.typography.titleLarge.copy(letterSpacing = 2.sp),
                            color = c.textPrimary
                        )
                        Text(
                            text = "E2EE · P2P · NO EMAIL",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary
                        )
                    }
                }
                LinkoEyebrow(text = "v${BuildConfig.VERSION_NAME}", dotColor = c.accent)
            }

            // Hero Statement
            Column(modifier = Modifier.fillMaxWidth()) {
                LinkoEyebrow(text = "Passwordless & Private", dotColor = c.accent)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Private by\narchitecture.",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 42.sp,
                        lineHeight = 46.sp
                    ),
                    color = c.textPrimary
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "No email, phone number, or password. Claim a unique @handle and LNK ID with on-device ECDH P-256 encryption.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.textSecondary
                )

                Spacer(Modifier.height(24.dp))
                DotMatrixDivider()
                Spacer(Modifier.height(20.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FeatureRow(
                        icon = Icons.Outlined.Lock,
                        title = "On-Device E2EE",
                        detail = "Private keys stay locked in Android Keystore."
                    )
                    FeatureRow(
                        icon = Icons.Outlined.QrCode2,
                        title = "Instant QR Connect",
                        detail = "Find globally by @handle, LNK ID, or camera scan."
                    )
                    FeatureRow(
                        icon = Icons.Outlined.Shield,
                        title = "Secret Key Recovery",
                        detail = "Restore your exact identity with a hashed backup key."
                    )
                }
            }

            // Bottom Action Area
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!errorMsg.isNullOrBlank()) {
                    LinkoCard(
                        backgroundColor = c.accentSoft,
                        borderColor = c.accent.copy(alpha = 0.5f),
                        cornerRadius = 14.dp
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textPrimary
                        )
                    }
                }

                Button(
                    onClick = {
                        isLoading = true
                        errorMsg = null
                        signInAnonymouslyLinko(
                            scope = scope,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMsg = msg
                            }
                        )
                    },
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("create_identity_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.textPrimary,
                        contentColor = c.canvas
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = c.canvas,
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Initializing Session…", style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text(
                            text = "Get Started",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenRecovery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("open_recovery_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, c.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = c.textPrimary)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = c.accent
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Restore / Open Backup Key",
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                TextButton(
                    onClick = onOpenOfflineMesh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_offline_mesh_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Hub,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = c.textSecondary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Use Offline Mesh (No Internet)",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String
) {
    val c = LinkoThemeTokens.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(c.surface, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = c.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
            Text(text = detail, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
    }
}
