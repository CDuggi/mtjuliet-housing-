package io.github.serifdrms.heyclaude.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.serifdrms.heyclaude.R
import io.github.serifdrms.heyclaude.locked.PinStore
import io.github.serifdrms.heyclaude.settings.AppSettings
import io.github.serifdrms.heyclaude.settings.LockedListening

@Composable
internal fun LockedCard(settings: AppSettings, hasVoice: Boolean) {
    val context = LocalContext.current
    val pins = remember { PinStore(context) }
    var mode by remember { mutableStateOf(settings.lockedListening) }
    var unlockOn by remember { mutableStateOf(settings.voiceUnlock && pins.exists()) }
    var pin by remember { mutableStateOf("") }
    var repeated by remember { mutableStateOf("") }

    LifecycleResumeEffect(Unit) {
        // The service turns this off after failed attempts.
        unlockOn = settings.voiceUnlock && pins.exists()
        onPauseOrDispose {
            pin = ""
            repeated = ""
        }
    }

    fun choose(value: LockedListening) {
        mode = value
        settings.lockedListening = value
    }

    SectionCard(title = stringResource(R.string.locked_title)) {
        Text(stringResource(R.string.locked_intro), style = MaterialTheme.typography.bodyMedium)
        ChoiceRow(stringResource(R.string.locked_off), null, mode == LockedListening.OFF) {
            choose(LockedListening.OFF)
        }
        ChoiceRow(stringResource(R.string.locked_charging), null, mode == LockedListening.CHARGING) {
            choose(LockedListening.CHARGING)
        }
        ChoiceRow(
            stringResource(R.string.locked_always), stringResource(R.string.locked_always_note),
            mode == LockedListening.ALWAYS,
        ) { choose(LockedListening.ALWAYS) }

        if (mode == LockedListening.OFF) return@SectionCard

        Text(stringResource(R.string.unlock_title), style = MaterialTheme.typography.titleMedium)
        if (unlockOn) {
            Text(stringResource(R.string.unlock_on), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(
                onClick = {
                    settings.voiceUnlock = false
                    pins.delete()
                    unlockOn = false
                },
            ) { Text(stringResource(R.string.unlock_turn_off)) }
            return@SectionCard
        }

        Text(stringResource(R.string.unlock_warning), style = MaterialTheme.typography.bodyMedium)
        if (!hasVoice) {
            Text(stringResource(R.string.unlock_needs_voice), color = MaterialTheme.colorScheme.error)
            return@SectionCard
        }
        PinField(pin, R.string.unlock_pin) { pin = it }
        PinField(repeated, R.string.unlock_pin_again) { repeated = it }
        Button(
            enabled = PinStore.isValid(pin) && pin == repeated,
            onClick = {
                pins.save(pin)
                pin = ""
                repeated = ""
                settings.unlockFailures = 0
                settings.voiceUnlock = true
                unlockOn = true
            },
        ) { Text(stringResource(R.string.unlock_turn_on)) }
    }
}

@Composable
private fun PinField(value: String, label: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}
