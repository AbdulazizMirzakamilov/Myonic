package com.myonic.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myonic.app.R
import com.myonic.app.core.format.Formatters
import com.myonic.app.core.update.AppUpdateInfo
import com.myonic.app.core.update.AppUpdateManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    updateManager: AppUpdateManager,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isDownloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var infoMsg by remember { mutableStateOf<String?>(null) }

    val grantPermMsg = stringResource(R.string.feat_update_grant_install_perm)
    val openLinkError = stringResource(R.string.feat_settings_open_link_error)
    val sizeText = remember(info.apkSizeBytes) {
        if (info.apkSizeBytes > 0L) {
            val mb = info.apkSizeBytes / (1024.0 * 1024.0)
            "${Formatters.numberCompact(mb)} MB"
        } else null
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.feat_update_dialog_title, info.versionName),
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                sizeText?.let {
                    Text(
                        text = stringResource(R.string.feat_update_dialog_size, it),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = info.releaseNotes.ifBlank { stringResource(R.string.feat_update_dialog_notes_empty) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = stringResource(
                                R.string.feat_update_dialog_downloading,
                                (progress * 100f).roundToInt().coerceIn(0, 100),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                infoMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                errorMsg?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            if (info.apkDownloadUrl != null) {
                Button(
                    enabled = !isDownloading,
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        errorMsg = null
                        infoMsg = null
                        isDownloading = true
                        progress = 0f
                        scope.launch {
                            val result = updateManager.downloadAndVerifyApk(info) { p ->
                                progress = p
                            }
                            isDownloading = false
                            result.onSuccess { apkFile ->
                                val launched = updateManager.installApk(context, apkFile)
                                if (!launched) {
                                    infoMsg = grantPermMsg
                                } else {
                                    onDismiss()
                                }
                            }.onFailure { err ->
                                errorMsg = err.message
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.feat_update_dialog_download_btn))
                }
            } else {
                Button(
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.htmlUrl)))
                        }.onFailure { errorMsg = openLinkError }
                    },
                ) {
                    Text(stringResource(R.string.feat_update_dialog_open_github))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isDownloading, onClick = onDismiss) {
                Text(stringResource(R.string.feat_update_dialog_later))
            }
        },
    )
}
