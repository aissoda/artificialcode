package com.waktu.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.waktu.app.R
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.places.SavedPlace

@Composable
fun PlaceCard(
    activePlace: SavedPlace?,
    zone: PrayerZone,
    hasPlaces: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.place_active),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePlace?.displayLabel ?: stringResource(
                            if (hasPlaces) R.string.place_none_active else R.string.place_none_saved,
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${zone.code} • ${zone.locality}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    text = stringResource(R.string.place_manage),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (activePlace != null) {
                val defaultLabel = stringResource(R.string.place_default)
                val favouriteLabel = stringResource(R.string.place_favourite)
                Text(
                    text = buildString {
                        append(zone.state)
                        if (activePlace.isDefault) append(" • ").append(defaultLabel)
                        if (activePlace.isFavourite) append(" • ").append(favouriteLabel)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!activePlace.isConfirmed) {
                    Text(
                        text = stringResource(R.string.place_unconfirmed_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
fun PlacesDialog(
    places: List<SavedPlace>,
    onActivate: (Long) -> Unit,
    onSetDefault: (Long) -> Unit,
    onToggleFavourite: (Long) -> Unit,
    onUpdateLabel: (Long, String) -> Unit,
    onRemove: (Long) -> Unit,
    onAdd: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<SavedPlace?>(null) }
    var deleting by remember { mutableStateOf<SavedPlace?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.place_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.place_dialog_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (places.isEmpty()) {
                    Text(
                        text = stringResource(R.string.place_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(places, key = { it.id }) { place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = place.isActive,
                                onClick = { onActivate(place.id) },
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 4.dp),
                            ) {
                                val defaultLabel = stringResource(R.string.place_default)
                                val favouriteLabel = stringResource(R.string.place_favourite)
                                val unconfirmedLabel = stringResource(R.string.place_unconfirmed)
                                Text(
                                    text = place.displayLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${place.zoneCode} • ${place.zone.locality}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = buildString {
                                        if (place.isDefault) append(defaultLabel)
                                        if (place.isDefault && place.isFavourite) append(" • ")
                                        if (place.isFavourite) append(favouriteLabel)
                                        if (!place.isConfirmed) append(" • ").append(unconfirmedLabel)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!place.isConfirmed) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                )
                            }
                            IconButton(onClick = { onToggleFavourite(place.id) }) {
                                Text(
                                    text = if (place.isFavourite) "★" else "☆",
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            TextButton(
                                onClick = { onSetDefault(place.id) },
                                enabled = !place.isDefault,
                            ) {
                                Text(stringResource(R.string.place_default))
                            }
                            TextButton(onClick = { editing = place }) {
                                Text(stringResource(R.string.place_edit))
                            }
                            TextButton(onClick = { deleting = place }) {
                                Text(stringResource(R.string.place_delete))
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                TextButton(onClick = { adding = true }) {
                    Text(stringResource(R.string.place_add))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.place_close)) }
        },
    )

    editing?.let { place ->
        EditPlaceDialog(
            place = place,
            onSave = { label ->
                onUpdateLabel(place.id, label)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    deleting?.let { place ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.place_delete_title)) },
            text = {
                Text(
                    text = stringResource(R.string.place_delete_text, place.displayLabel),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemove(place.id)
                        deleting = null
                    },
                ) { Text(stringResource(R.string.place_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.place_cancel))
                }
            },
        )
    }

    if (adding) {
        AddPlaceDialog(
            onAdd = { label, zoneCode ->
                onAdd(label, zoneCode)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun EditPlaceDialog(
    place: SavedPlace,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by rememberSaveable(place.id) { mutableStateOf(place.label) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.place_edit_label)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.place_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(
                        R.string.place_zone_stays,
                        place.zoneCode,
                        place.zone.locality,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(label) },
                enabled = label.isNotBlank(),
            ) { Text(stringResource(R.string.place_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.place_cancel)) }
        },
    )
}

@Composable
private fun AddPlaceDialog(
    onAdd: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var label by rememberSaveable { mutableStateOf("") }
    var zoneCode by rememberSaveable { mutableStateOf(PrayerZones.default.code) }
    var showZonePicker by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.place_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.place_label_example)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(
                        R.string.place_zone_current,
                        zoneCode,
                        PrayerZones.byCode(zoneCode)?.locality.orEmpty(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                TextButton(onClick = { showZonePicker = true }) {
                    Text(stringResource(R.string.place_choose_area))
                }
                Text(
                    text = stringResource(R.string.place_new_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(label, zoneCode) },
                enabled = label.isNotBlank(),
            ) { Text(stringResource(R.string.place_add_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.place_cancel)) }
        },
    )

    if (showZonePicker) {
        ZonePickerDialog(
            selectedCode = zoneCode,
            onSelect = { code ->
                zoneCode = code
                if (label.isBlank()) label = PrayerZones.byCode(code)?.locality.orEmpty()
            },
            onDismiss = { showZonePicker = false },
        )
    }
}
