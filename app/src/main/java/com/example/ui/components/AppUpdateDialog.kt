package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AppUpdateConfig
import com.example.ui.theme.LinkoThemeTokens
import com.example.updates.LinkoUpdateManager
import com.example.updates.UpdateDownloadState
import java.util.Locale

@Composable
fun AppUpdateDialog(
    config: AppUpdateConfig,
    downloadState: UpdateDownloadState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val targetVersion = config.latestVersionName.ifBlank { "Build ${config.latestVersionCode}" }

    AlertDialog(
        onDismissRequest = {
            if (!config.forceUpdate && downloadState !is UpdateDownloadState.Downloading) onDismiss()
        },
        containerColor = c.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.SystemUpdate, null, tint = c.accent)
                Text(
                    if (config.forceUpdate) "Update Required" else "Update Available",
                    color = c.textPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "LINKO v${LinkoUpdateManager.CURRENT_VERSION_NAME} → v$targetVersion",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary
                )
                if (config.releaseNotes.isNotBlank()) {
                    Text(
                        config.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                } else {
                    Text(
                        "New features and improvements are ready to install.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary
                    )
                }

                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        Spacer(Modifier.height(4.dp))
                        if (downloadState.progress >= 0) {
                            LinearProgressIndicator(
                                progress = { downloadState.progress / 100f },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = c.accent,
                                trackColor = c.border
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = c.accent,
                                trackColor = c.border
                            )
                        }
                        val readMb = downloadState.bytesRead / (1024.0 * 1024.0)
                        val label = if (downloadState.totalBytes > 0L) {
                            val totalMb = downloadState.totalBytes / (1024.0 * 1024.0)
                            String.format(Locale.US, "Downloading %.1f / %.1f MB (%d%%)", readMb, totalMb, downloadState.progress)
                        } else {
                            String.format(Locale.US, "Downloading %.1f MB…", readMb)
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    is UpdateDownloadState.ReadyToInstall -> {
                        Text(
                            "Download complete. Tap Install Now to finish updating.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent
                        )
                    }
                    is UpdateDownloadState.Error -> {
                        Text(
                            downloadState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = c.accent
                        )
                    }
                    UpdateDownloadState.Idle -> {}
                }
            }
        },
        confirmButton = {
            when (downloadState) {
                is UpdateDownloadState.Downloading -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Downloading…") }
                }
                is UpdateDownloadState.ReadyToInstall -> {
                    Button(
                        onClick = onInstall,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("install_update_button")
                    ) { Text("Install Now") }
                }
                else -> {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("download_update_button")
                    ) {
                        Icon(Icons.Outlined.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Update Now")
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (downloadState is UpdateDownloadState.Error) {
                    OutlinedButton(
                        onClick = onOpenBrowser,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("open_update_browser_button")
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open Link")
                    }
                }
                if (!config.forceUpdate && downloadState !is UpdateDownloadState.Downloading) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.padding(end = 2.dp)
                    ) {
                        Text("Later", color = c.textSecondary)
                    }
                }
            }
        }
    )
}
