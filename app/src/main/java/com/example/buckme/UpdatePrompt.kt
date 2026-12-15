package com.example.buckme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

/**
 * Hosts the update dialog for the whole app. Put it once at the root.
 * When [autoCheck] is true it checks quietly each time the app comes to the
 * foreground (the updater itself limits this to every 12 hours).
 */
@Composable
fun UpdatePrompt(updater: ApkUpdater, appName: String, autoCheck: Boolean = true) {
    val status by updater.status.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(updater, autoCheck) {
        if (autoCheck) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { updater.check(manual = false) }
    }

    when (val s = status) {
        UpdateStatus.Idle, UpdateStatus.Checking -> Unit

        UpdateStatus.UpToDate -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("You're up to date") },
            text = { Text("$appName ${updater.installedVersionName} is the latest version.") },
            confirmButton = { TextButton(onClick = updater::dismiss) { Text("OK") } },
        )

        is UpdateStatus.Available -> AlertDialog(
            onDismissRequest = updater::later,
            title = { Text("Update available") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$appName ${s.release.versionName} is ready to download. You have ${updater.installedVersionName}.")
                    if (s.release.size > 0) Text("Size: ${formatSize(s.release.size)}", style = MaterialTheme.typography.bodySmall)
                    ReleaseNotes(s.release.releaseNotes)
                }
            },
            confirmButton = { TextButton(onClick = { updater.download(s.release) }) { Text("Update") } },
            dismissButton = { TextButton(onClick = updater::later) { Text("Later") } },
        )

        is UpdateStatus.Downloading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Downloading update") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (s.percent >= 0) {
                        LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth())
                        Text("${s.percent}%")
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = updater::cancelDownload) { Text("Cancel") } },
        )

        UpdateStatus.Verifying -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Checking the update") },
            text = { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) },
            confirmButton = {},
        )

        is UpdateStatus.ReadyToInstall -> AlertDialog(
            onDismissRequest = updater::later,
            title = { Text("Ready to install") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$appName ${s.release.versionName} has been downloaded and verified.")
                    if (!updater.canInstall()) {
                        Text(
                            "First allow $appName to install updates: tap Install, turn on \"Allow from this source\", then come back and tap Install again.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text("Your data is kept.", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { updater.install() }) { Text("Install") } },
            dismissButton = { TextButton(onClick = updater::later) { Text("Later") } },
        )

        is UpdateStatus.Failed -> AlertDialog(
            onDismissRequest = updater::dismiss,
            title = { Text("Update failed") },
            text = { Text(s.message) },
            confirmButton = {
                val release = s.release
                if (release != null) TextButton(onClick = { updater.download(release) }) { Text("Try again") }
                else TextButton(onClick = { updater.check(manual = true) }) { Text("Try again") }
            },
            dismissButton = { TextButton(onClick = updater::dismiss) { Text("Close") } },
        )
    }
}

@Composable
private fun ReleaseNotes(notes: String) {
    if (notes.isBlank()) return
    Text("What's new", style = MaterialTheme.typography.labelLarge)
    Column(Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
        Text(notes, style = MaterialTheme.typography.bodyMedium)
    }
}

internal fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
