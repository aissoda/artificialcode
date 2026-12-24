package com.waktu.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.waktu.app.R
import com.waktu.app.data.preferences.PlannerStore
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
internal fun Agenda(
    date: LocalDate,
    formatter: DateTimeFormatter,
    select: (LocalDate) -> Unit,
    revealEntryId: String? = null,
    revealRequested: Boolean = revealEntryId != null,
    onRevealHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val store = remember { PlannerStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var readError by remember { mutableStateOf(false) }
    val agenda = remember(date) { store.agenda(date).catch { readError = true } }
    val entries by agenda.collectAsStateWithLifecycle(initialValue = null)
    var editing by rememberSaveable { mutableStateOf(false) }
    var id by rememberSaveable { mutableStateOf<String?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var time by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var revealHandled by remember(date, revealEntryId, revealRequested) { mutableStateOf(false) }

    LaunchedEffect(entries, revealEntryId) {
        if (!revealHandled && revealRequested && entries != null) {
            val loadedEntries = entries ?: return@LaunchedEffect
            loadedEntries.firstOrNull { it.id == revealEntryId }?.let { item ->
                id = item.id
                time = item.time
                title = item.title
                failed = false
                editing = true
            }
            revealHandled = true
            onRevealHandled()
        }
    }

    fun update(action: suspend () -> Unit) {
        saving = true
        scope.launch {
            try {
                action()
                editing = false
            } catch (_: IOException) {
                failed = true
            } catch (_: IllegalArgumentException) {
                failed = true
            } catch (_: kotlinx.serialization.SerializationException) {
                failed = true
            } finally {
                saving = false
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                stringResource(R.string.agenda),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            )
            OutlinedButton(
                onClick = {
                    DatePickerDialog(context, { _, year, month, day ->
                        select(LocalDate.of(year, month + 1, day))
                    }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) { Text(date.format(formatter) + "  ▾") }
            when {
                readError -> Text(
                    stringResource(R.string.agenda_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                entries == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                entries.isNullOrEmpty() -> Text(
                    stringResource(R.string.agenda_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            entries.orEmpty().forEach { item ->
                Surface(
                    onClick = {
                        id = item.id
                        time = item.time
                        title = item.title
                        failed = false
                        editing = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 1.dp,
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            item.time ?: stringResource(R.string.agenda_all_day),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            item.title,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 3,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.place_edit),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            OutlinedButton(
                enabled = entries != null && !readError,
                onClick = {
                    id = null
                    time = null
                    title = ""
                    failed = false
                    editing = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
            ) { Text(stringResource(R.string.agenda_add)) }
        }
    }
    if (editing) AlertDialog(
        onDismissRequest = { if (!saving) editing = false },
        title = {
            Text(
                date.format(formatter),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.agenda_title)) },
                    shape = RoundedCornerShape(12.dp),
                )
                TextButton(
                    onClick = {
                        val initial = time?.let(LocalTime::parse) ?: LocalTime.NOON
                        TimePickerDialog(context, { _, hour, minute ->
                            time = LocalTime.of(hour, minute).toString()
                        }, initial.hour, initial.minute, true).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(time ?: stringResource(R.string.agenda_set_time)) }
                if (time != null) TextButton(
                    onClick = { time = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.agenda_all_day))
                }
                id?.let { itemId ->
                    TextButton(
                        enabled = !saving,
                        onClick = { update { store.delete(date, itemId) } },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.place_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                if (failed) Text(
                    stringResource(R.string.agenda_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank() && !saving,
                onClick = { update { store.save(date, id, title, time?.let(LocalTime::parse)) } },
            ) { Text(stringResource(R.string.place_save)) }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = { editing = false }) { Text(stringResource(R.string.place_cancel)) }
        },
    )
}
