package app.wadatefixer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.wadatefixer.DateFixPipeline
import app.wadatefixer.UiState
import app.wadatefixer.core.ChangeStatus
import app.wadatefixer.core.Plan
import app.wadatefixer.core.PlannedChange
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val oldFormat = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm")
private val newFormat = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm:ss")

private fun format(millis: Long, zone: ZoneId, f: DateTimeFormatter) = f.format(Instant.ofEpochMilli(millis).atZone(zone))

@Composable
fun PermissionScreen(onGrant: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("All files access needed", style = MaterialTheme.typography.headlineSmall)
        Text(
            "WhatsApp's photos and videos belong to WhatsApp. To correct their \"last modified\" date, " +
                "Android requires this app to have All files access.\n\n" +
                "The app only changes the last-modified date of files named IMG-yyyyMMdd-WA… or " +
                "VID-yyyyMMdd-WA…. It never changes file contents, and nothing is changed before you " +
                "have reviewed the list.",
        )
        Button(onClick = onGrant) { Text("Open settings to allow access") }
    }
}

@Composable
fun ScanningScreen(state: UiState.Scanning, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text("Scanning storage…", style = MaterialTheme.typography.titleMedium)
        Text("${state.directories} folders scanned, ${state.matches} WhatsApp files found")
        Text("Nothing is changed during the scan.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun PreviewScreen(
    plan: Plan,
    zone: ZoneId,
    testRunSize: Int,
    onTestRun: () -> Unit,
    onApplyAll: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmAll by remember { mutableStateOf(false) }
    var showInvalid by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SummaryCard(plan) }
            if (plan.invalid.isNotEmpty()) {
                item {
                    TextButton(onClick = { showInvalid = !showInvalid }, modifier = Modifier.testTag("toggleInvalid")) {
                        Text(if (showInvalid) "Hide files with invalid dates" else "Show ${plan.invalid.size} files with invalid dates (skipped)")
                    }
                }
                if (showInvalid) {
                    items(plan.invalid, key = { "invalid:" + it.path }) { inv ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(inv.name, fontWeight = FontWeight.Medium)
                            Text(inv.reason, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (plan.toChange.isNotEmpty()) {
                item {
                    Text("Planned changes (last-modified date)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                }
                items(plan.toChange, key = { it.path }) { change -> ChangeRow(change, zone) }
            }
        }
        HorizontalDivider()
        if (plan.toChange.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Nothing to fix: every WhatsApp file already has the right date.")
                OutlinedButton(onClick = onRescan, modifier = Modifier.fillMaxWidth()) { Text("Scan again") }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onTestRun, modifier = Modifier.weight(1f).testTag("testRun")) {
                    Text("Test on ${minOf(testRunSize, plan.toChange.size)} files")
                }
                Button(onClick = { confirmAll = true }, modifier = Modifier.weight(1f).testTag("applyAll")) {
                    Text("Apply all ${plan.toChange.size}")
                }
            }
        }
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Change ${plan.toChange.size} files?") },
            text = {
                Text(
                    "The last-modified date of ${plan.toChange.size} files will be set to the date in their filename. " +
                        "File contents are not changed. A log with the original dates is saved to Download/WhatsAppDateFixer.",
                )
            },
            confirmButton = {
                Button(onClick = { confirmAll = false; onApplyAll() }, modifier = Modifier.testTag("confirmApplyAll")) { Text("Change dates") }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SummaryCard(plan: Plan) {
    Card(Modifier.fillMaxWidth().testTag("summary")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Scan result", style = MaterialTheme.typography.titleMedium)
            Text("${plan.toChange.size} to change", fontWeight = FontWeight.Bold, modifier = Modifier.testTag("countToChange"))
            Text("${plan.alreadyCorrect.size} already correct (left untouched)", modifier = Modifier.testTag("countCorrect"))
            Text("${plan.invalid.size} with an invalid date in the name (skipped)", modifier = Modifier.testTag("countInvalid"))
            Spacer(Modifier.height(4.dp))
            Text(
                "EXIF (read-only): ${plan.exifStats.withExifDate} of ${plan.matchedCount} files have an EXIF date; " +
                    "${plan.exifStats.exifDiffersFromFilename} of those differ from the filename date. " +
                    "EXIF is never changed.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("exifStats"),
            )
        }
    }
}

@Composable
private fun ChangeRow(change: PlannedChange, zone: ZoneId) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(change.name, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "${format(change.oldMillis, zone, oldFormat)}  →  ${format(change.newMillis, zone, newFormat)}",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(change.path.substringBeforeLast('/'), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun ApplyingScreen(state: UiState.Applying, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val label = when (state.phase) {
            UiState.Applying.Phase.CHANGING_DATES -> "Changing dates…"
            UiState.Applying.Phase.UPDATING_INDEX -> "Updating the media index…"
        }
        Text(label, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { if (state.total == 0) 0f else state.done.toFloat() / state.total },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text("${state.done} / ${state.total}")
        Text("Keep the app open until this finishes.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun DoneScreen(run: DateFixPipeline.RunResult, wasTest: Boolean, onRescan: () -> Unit, modifier: Modifier = Modifier) {
    val failed = run.apply.failed
    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(if (wasTest) "Test run finished" else "Finished", style = MaterialTheme.typography.titleMedium)
                        Text("${run.apply.succeeded.size} files changed", fontWeight = FontWeight.Bold, modifier = Modifier.testTag("countSucceeded"))
                        Text("${failed.size} failed", modifier = Modifier.testTag("countFailed"))
                        if (!run.mediaIndexUpdated) {
                            Text("The media index did not finish updating in time. Gallery may need a while (or a restart) to show the new dates.")
                        }
                        when {
                            run.logFile != null -> Text("Log: ${run.logFile.path}", style = MaterialTheme.typography.bodySmall)
                            run.logError != null -> Text("Could not write log: ${run.logError}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (wasTest) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Now check these files in Gallery and My Files. If the dates look right, scan again: " +
                                    "they will show as already correct, and you can apply the rest.",
                            )
                            run.apply.succeeded.forEach { Text("• ${it.change.name}", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            if (failed.isNotEmpty()) {
                item { Text("Failures", style = MaterialTheme.typography.titleMedium) }
                items(failed, key = { "failed:" + it.change.path }) { r ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(r.change.name, fontWeight = FontWeight.Medium)
                        Text(describe(r.status) + if (r.detail.isNotEmpty()) " – ${r.detail}" else "", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        HorizontalDivider()
        Button(onClick = onRescan, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("Scan again") }
    }
}

private fun describe(status: ChangeStatus) = when (status) {
    ChangeStatus.SUCCESS -> "Changed"
    ChangeStatus.FILE_MISSING -> "File no longer exists"
    ChangeStatus.SET_REJECTED -> "Android refused the change"
    ChangeStatus.VERIFY_MISMATCH -> "Date did not stick"
    ChangeStatus.ERROR -> "Error"
}

@Composable
fun FailedScreen(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Something went wrong", style = MaterialTheme.typography.headlineSmall)
        Text(message)
        Button(onClick = onRetry) { Text("Scan again") }
    }
}
