package com.liar.jmcomicplus.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.liar.jmcomicplus.data.network.appVersion
import com.liar.jmcomicplus.data.update.ReleaseInfo
import com.liar.jmcomicplus.data.update.UpdateState
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.update_available_title
import com.liar.jmcomicplus.generated.resources.update_check_failed
import com.liar.jmcomicplus.generated.resources.update_check_failed_hint
import com.liar.jmcomicplus.generated.resources.update_checking
import com.liar.jmcomicplus.generated.resources.update_download_failed
import com.liar.jmcomicplus.generated.resources.update_download_failed_status
import com.liar.jmcomicplus.generated.resources.update_download_percent
import com.liar.jmcomicplus.generated.resources.update_downloading
import com.liar.jmcomicplus.generated.resources.update_failed_title
import com.liar.jmcomicplus.generated.resources.update_later
import com.liar.jmcomicplus.generated.resources.update_notes
import com.liar.jmcomicplus.generated.resources.update_notes_empty
import com.liar.jmcomicplus.generated.resources.update_ok
import com.liar.jmcomicplus.generated.resources.update_open_github
import com.liar.jmcomicplus.generated.resources.update_retry
import com.liar.jmcomicplus.generated.resources.update_start
import com.liar.jmcomicplus.generated.resources.update_up_to_date
import com.liar.jmcomicplus.generated.resources.update_version_format
import com.liar.jmcomicplus.di.AppContainer
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
@Composable
fun UpdateScreen(
    onDismiss: () -> Unit,
    viewModel: UpdateViewModel = viewModel { UpdateViewModel(AppContainer.updateRepository) },
) {
    val updateState by viewModel.state.collectAsStateWithLifecycle()
    val download by viewModel.download.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current

    when (val state = updateState) {
        is UpdateState.Available -> UpdateAvailableContent(
            release = state.release,
            onOpenGithub = { uriHandler.openUri(state.release.releaseUrl) },
            onStartUpdate = {
                if (viewModel.canDownloadAndInstall) {
                    viewModel.startDownload()
                } else {
                    uriHandler.openUri(state.release.releaseUrl)
                }
            },
            onDismiss = onDismiss,
        )

        is UpdateState.Failed -> StatusPane(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(Res.string.update_check_failed),
            message = stringResource(Res.string.update_check_failed_hint),
            actionText = stringResource(Res.string.update_retry),
            onAction = viewModel::retryCheck,
            onDismiss = onDismiss,
        )

        UpdateState.UpToDate -> StatusPane(
            icon = Icons.Outlined.CheckCircle,
            title = stringResource(Res.string.update_up_to_date),
            message = stringResource(Res.string.update_version_format, appVersion()),
            actionText = null,
            onAction = null,
            onDismiss = onDismiss,
        )

        UpdateState.Idle, UpdateState.Checking -> LoadingPane(stringResource(Res.string.update_checking))
    }

    when (val state = download) {
        is DownloadState.Downloading -> DownloadDialog(progress = state.progress)
        is DownloadState.Failed -> AlertDialog(
            onDismissRequest = viewModel::dismissDownload,
            title = { Text(stringResource(Res.string.update_failed_title)) },
            text = {
                Text(
                    if (state.httpStatus != null) {
                        stringResource(Res.string.update_download_failed_status, state.httpStatus)
                    } else {
                        stringResource(Res.string.update_download_failed)
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissDownload) {
                    Text(stringResource(Res.string.update_ok))
                }
            },
        )

        DownloadState.Idle -> Unit
    }
}

@Composable
private fun UpdateAvailableContent(
    release: ReleaseInfo,
    onOpenGithub: () -> Unit,
    onStartUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(32.dp))
        Icon(
            imageVector = Icons.Outlined.SystemUpdate,
            contentDescription = null,
            modifier = Modifier.size(88.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(Res.string.update_available_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = release.tag,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(20.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .mouseDragScroll(Orientation.Vertical, scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(Res.string.update_notes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = release.notes.ifBlank { stringResource(Res.string.update_notes_empty) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        OutlinedButton(
            onClick = onOpenGithub,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(Res.string.update_open_github))
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onStartUpdate,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(Res.string.update_start))
        }
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(onClick = onDismiss) { Text(stringResource(Res.string.update_later)) }
    }
}

@Composable
private fun StatusPane(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    message: String,
    actionText: String?,
    onAction: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(72.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionText != null && onAction != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onAction) { Text(actionText) }
        }
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onDismiss) { Text(stringResource(Res.string.update_later)) }
    }
}

@Composable
private fun LoadingPane(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(40.dp))
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DownloadDialog(progress: Float?) {
    AlertDialog(
        onDismissRequest = {   },
        title = { Text(stringResource(Res.string.update_downloading)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (progress == null) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(Res.string.update_download_percent, (progress * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {},
    )
}
