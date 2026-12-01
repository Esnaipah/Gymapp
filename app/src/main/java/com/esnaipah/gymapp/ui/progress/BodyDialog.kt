package com.esnaipah.gymapp.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.db.BodyEntryEntity
import com.esnaipah.gymapp.ui.components.fmtKg
import java.time.LocalDate

/** Diàleg per registrar pes i mesures. [full] = false només demana el pes (accés ràpid). */
@Composable
fun BodyEntryDialog(
    initial: BodyEntryEntity?,
    full: Boolean,
    onSave: (BodyEntryEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    fun s(v: Double?) = v?.let { fmtKg(it) } ?: ""
    var weight by rememberSaveable { mutableStateOf(s(initial?.weight)) }
    var fat by rememberSaveable { mutableStateOf(s(initial?.bodyFat)) }
    var waist by rememberSaveable { mutableStateOf(s(initial?.waist)) }
    var chest by rememberSaveable { mutableStateOf(s(initial?.chest)) }
    var arm by rememberSaveable { mutableStateOf(s(initial?.arm)) }
    var thigh by rememberSaveable { mutableStateOf(s(initial?.thigh)) }
    var hips by rememberSaveable { mutableStateOf(s(initial?.hips)) }
    fun d(t: String) = t.replace(',', '.').toDoubleOrNull()

    @Composable
    fun field(label: Int, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
        OutlinedTextField(
            value, onChange, label = { Text(stringResource(label)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (full) R.string.body_entry_title else R.string.body_quick_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                field(R.string.body_weight, weight, { weight = it }, Modifier.fillMaxWidth())
                if (full) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        field(R.string.body_fat, fat, { fat = it }, Modifier.weight(1f))
                        field(R.string.body_waist, waist, { waist = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        field(R.string.body_chest, chest, { chest = it }, Modifier.weight(1f))
                        field(R.string.body_arm, arm, { arm = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        field(R.string.body_thigh, thigh, { thigh = it }, Modifier.weight(1f))
                        field(R.string.body_hips, hips, { hips = it }, Modifier.weight(1f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val base = initial ?: BodyEntryEntity(date = LocalDate.now().toEpochDay())
                onSave(base.copy(weight = d(weight), bodyFat = d(fat), waist = d(waist), chest = d(chest), arm = d(arm), thigh = d(thigh), hips = d(hips)))
                onDismiss()
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
