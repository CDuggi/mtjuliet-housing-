package io.github.serifdrms.heyclaude.ui

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.phrases.DeviceAction
import io.github.serifdrms.heyclaude.phrases.DeviceActions
import io.github.serifdrms.heyclaude.phrases.Phrase
import io.github.serifdrms.heyclaude.phrases.PhraseAction
import io.github.serifdrms.heyclaude.phrases.PhraseResult
import io.github.serifdrms.heyclaude.phrases.PhraseRunner
import io.github.serifdrms.heyclaude.phrases.PhraseStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class InstalledApp(val packageName: String, val label: String)

private fun installedApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

/** One card per phrase, plus the form for adding another. */
@Composable
fun PhrasesSection(canRecord: Boolean) {
    val context = LocalContext.current
    val store = remember { PhraseStore(context) }
    val scope = rememberCoroutineScope()
    val device = remember { DeviceActions(context.applicationContext) }
    DisposableEffect(Unit) { onDispose { device.close() } }
    var phrases by remember { mutableStateOf(store.all()) }

    phrases.forEach { phrase ->
        key(phrase.id) {
            VoiceCard(
                title = "\u201C${phrase.text}\u201D",
                phraseText = phrase.text,
                intro = stringResource(R.string.phrase_intro, phrase.text),
                saved = stringResource(R.string.phrase_saved, phrase.text),
                profile = remember { store.profile(phrase) },
                others = { otherProfiles(store, phrase) },
                canRecord = canRecord,
            ) {
                val deviceAction = phrase.deviceAction
                Text(
                    when {
                        deviceAction != null -> stringResource(R.string.phrase_does, stringResource(deviceAction.label))
                        phrase.action == PhraseAction.NAVIGATE ->
                            stringResource(R.string.phrase_goes_to, phrase.targetLabel)
                        else -> stringResource(R.string.phrase_opens, phrase.targetLabel)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (deviceAction != null) device.run(deviceAction)
                            else scope.launch {
                                val result = withContext(Dispatchers.IO) { PhraseRunner.run(context, phrase) }
                                if (result == PhraseResult.FAILED) {
                                    Toast.makeText(context, R.string.phrase_failed, Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                    ) { Text(stringResource(R.string.phrase_test)) }
                    TextButton(
                        onClick = {
                            store.remove(phrase)
                            phrases = store.all()
                            restartIfRunning(context)
                        },
                    ) { Text(stringResource(R.string.phrase_remove)) }
                }
            }
        }
    }

    if (phrases.size < Phrase.MAX_PHRASES) {
        AddPhraseCard(existing = phrases) {
            store.add(it)
            phrases = store.all()
        }
    }
}

private fun otherProfiles(store: PhraseStore, phrase: Phrase) =
    store.all().filter { it.id != phrase.id }.map(store::profile) + store.wakeWordProfile()

@Composable
private fun AddPhraseCard(existing: List<Phrase>, onAdd: (Phrase) -> Unit) {
    var text by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(PhraseAction.NAVIGATE) }
    var address by remember { mutableStateOf("") }
    var app by remember { mutableStateOf<InstalledApp?>(null) }
    var device by remember { mutableStateOf<DeviceAction?>(null) }
    var choosing by remember { mutableStateOf(false) }

    SectionCard(title = stringResource(R.string.add_title)) {
        Text(stringResource(R.string.add_intro), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.add_phrase)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceRow(stringResource(R.string.add_navigate), null, action == PhraseAction.NAVIGATE) {
            action = PhraseAction.NAVIGATE
        }
        ChoiceRow(stringResource(R.string.add_open), null, action == PhraseAction.OPEN_APP) {
            action = PhraseAction.OPEN_APP
        }
        ChoiceRow(stringResource(R.string.add_device), null, action == PhraseAction.DEVICE) {
            action = PhraseAction.DEVICE
        }
        if (action == PhraseAction.DEVICE) {
            DeviceAction.entries.forEach { option ->
                val suggestion = stringResource(option.suggestion)
                FilterChip(
                    selected = device == option,
                    onClick = {
                        device = option
                        text = suggestion
                    },
                    label = { Text(stringResource(option.label)) },
                )
            }
        } else if (action == PhraseAction.NAVIGATE) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(stringResource(R.string.add_address)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            OutlinedButton(onClick = { choosing = true }) {
                Text(app?.label ?: stringResource(R.string.add_choose_app))
            }
        }

        // A single short word is too easy to say by accident.
        val phraseOk = text.trim().split(Regex("\\s+")).size >= 2 &&
            existing.none { it.text.equals(text.trim(), ignoreCase = true) }
        val chosen = app
        val chosenDevice = device
        val ready = phraseOk && when (action) {
            PhraseAction.NAVIGATE -> address.isNotBlank()
            PhraseAction.OPEN_APP -> chosen != null
            PhraseAction.DEVICE -> chosenDevice != null
        }
        Button(
            enabled = ready,
            onClick = {
                val id = System.currentTimeMillis().toString()
                onAdd(
                    when (action) {
                        PhraseAction.NAVIGATE -> Phrase(id, text.trim(), action, address.trim())
                        PhraseAction.OPEN_APP -> Phrase(id, text.trim(), action, chosen!!.packageName, chosen.label)
                        PhraseAction.DEVICE -> Phrase(id, text.trim(), action, chosenDevice!!.name)
                    },
                )
                text = ""
                address = ""
                app = null
                device = null
            },
        ) { Text(stringResource(R.string.add_button)) }
        Text(
            stringResource(R.string.add_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (choosing) {
        AppChooser(
            onDismiss = { choosing = false },
            onChoose = {
                app = it
                choosing = false
            },
        )
    }
}

@Composable
private fun AppChooser(onDismiss: () -> Unit, onChoose: (InstalledApp) -> Unit) {
    val context = LocalContext.current
    val apps by produceState(emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) { installedApps(context) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_choose_app)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps, key = { it.packageName }) { app ->
                    Text(
                        app.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onChoose(app) }
                            .padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.voice_cancel)) } },
    )
}
