package com.waktu.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waktu.app.alarm.AlarmSettings
import com.waktu.app.alarm.AzanAudioStatus
import com.waktu.app.alarm.Prayer
import com.waktu.app.alarm.ReminderMode
import com.waktu.app.alarm.ReminderOptions
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.directory.PrayerZones
import com.waktu.app.data.location.LocationZoneSuggester
import com.waktu.app.data.location.ZoneSuggestionResult
import com.waktu.app.data.location.ZoneSuggestions
import com.waktu.app.data.preferences.AppLanguage
import com.waktu.app.data.preferences.AppTheme
import com.waktu.app.data.preferences.DisplayMode
import com.waktu.app.R
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.NextPrayer
import com.waktu.app.data.timetable.PrayerCountdown
import com.waktu.app.data.timetable.PrayerDay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private val LONG_DATE_FORMATTER_PATTERN = "EEEE, d MMMM yyyy"

private val FETCHED_AT_FORMATTER_PATTERN = "d MMMM yyyy, HH:mm 'MYT'"

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    bottomPadding: Dp = 0.dp,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
    alarmViewModel: AlarmSettingsViewModel = viewModel(factory = AlarmSettingsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val alarmState by alarmViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val scope = rememberCoroutineScope()
    val locationSuggester = remember(context) { LocationZoneSuggester(context) }
    var showLocationSelector by rememberSaveable { mutableStateOf(false) }
    var showPlacesDialog by rememberSaveable { mutableStateOf(false) }
    var showZonePicker by rememberSaveable { mutableStateOf(false) }
    var suggestedZones by remember { mutableStateOf<ZoneSuggestions?>(null) }
    var locationMessageRes by remember { mutableStateOf<Int?>(null) }
    var locationMessageDetail by remember { mutableStateOf<String?>(null) }
    var isDetectingLocation by remember { mutableStateOf(false) }

    fun clearLocationMessage() {
        locationMessageRes = null
        locationMessageDetail = null
    }

    fun detectZone() {
        if (isDetectingLocation) return
        clearLocationMessage()
        scope.launch {
            isDetectingLocation = true
            when (val result = locationSuggester.suggest()) {
                is ZoneSuggestionResult.Success -> {
                    suggestedZones = result.suggestions
                    showLocationSelector = false
                }

                ZoneSuggestionResult.NoPermission ->
                    locationMessageRes = R.string.adzan_location_permission

                ZoneSuggestionResult.NoRecentLocation ->
                    locationMessageRes = R.string.adzan_location_none

                ZoneSuggestionResult.GeocoderUnavailable ->
                    locationMessageRes = R.string.adzan_location_geocoder

                is ZoneSuggestionResult.Failed -> {
                    locationMessageRes = R.string.adzan_location_failed
                    locationMessageDetail = result.reason
                }
            }
            isDetectingLocation = false
        }
    }

    val locationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) detectZone() else locationMessageRes = R.string.adzan_location_denied
    }

    fun requestOrDetectZone() {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            detectZone()
        } else {
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { }
    }

    val locationMessage = locationMessageRes?.let { messageRes ->
        locationMessageDetail?.let { stringResource(messageRes, it) }
            ?: stringResource(messageRes)
    }

    AzanHomeContent(
        state = state,
        alarmState = alarmState,
        locale = locale,
        locationMessage = locationMessage,
        isDetectingLocation = isDetectingLocation,
        onOpenSettings = onOpenSettings,
        bottomPadding = bottomPadding,
        onOpenLocation = { showLocationSelector = true },
        onSetAlarmEnabled = alarmViewModel::setEnabled,
        onToggleAlarm = alarmViewModel::setPrayer,
        onToggleSound = alarmViewModel::toggleSound,
        onToggleVibrate = alarmViewModel::toggleVibrate,
        onSetAlertEnabled = alarmViewModel::setAlertEnabled,
        onSetLead = alarmViewModel::setLead,
        onSelectAudio = { prayer, uri -> alarmViewModel.selectAzanAudio(uri, prayer) },
        onSaveAlarm = alarmViewModel::setReminder,
        onPreviewAlarm = alarmViewModel::preview,
        modifier = Modifier.padding(
            horizontal = if (alarmState.expanded) 20.dp else 8.dp,
            vertical = 16.dp,
        ),
    )

    if (showLocationSelector) {
        LocationSelectorDialog(
            activePlace = state.activePlace,
            places = state.places,
            zone = state.zone,
            isDetectingLocation = isDetectingLocation,
            locationMessage = locationMessage,
            onDetect = { requestOrDetectZone() },
            onActivate = { id ->
                viewModel.activatePlace(id)
                showLocationSelector = false
            },
            onToggleFavourite = viewModel::togglePlaceFavourite,
            onChooseZone = {
                showLocationSelector = false
                showZonePicker = true
            },
            onManage = {
                showLocationSelector = false
                showPlacesDialog = true
            },
            onDismiss = { showLocationSelector = false },
        )
    }

    if (showZonePicker) {
        ZonePickerDialog(
            selectedCode = state.zone.code,
            onSelect = { code ->
                val zone = PrayerZones.byCode(code)
                if (zone != null) {
                    viewModel.addPlace(
                        label = zone.locality,
                        zoneCode = zone.code,
                        makeActive = true,
                    )
                }
                showZonePicker = false
            },
            onDismiss = { showZonePicker = false },
        )
    }

    if (showPlacesDialog) {
        PlacesDialog(
            places = state.places,
            onActivate = viewModel::activatePlace,
            onSetDefault = viewModel::setDefaultPlace,
            onToggleFavourite = viewModel::togglePlaceFavourite,
            onUpdateLabel = viewModel::updatePlaceLabel,
            onRemove = viewModel::removePlace,
            onAdd = { label, zoneCode ->
                viewModel.addPlace(label, zoneCode, makeActive = true)
            },
            onDismiss = { showPlacesDialog = false },
        )
    }

    suggestedZones?.let { suggestions ->
        ZoneSuggestionDialog(
            suggestions = suggestions,
            selectedCode = state.zone.code,
            onConfirm = { code ->
                val zone = PrayerZones.byCode(code)
                if (zone != null) {
                    viewModel.addPlace(
                        label = zone.locality,
                        zoneCode = zone.code,
                        makeActive = true,
                    )
                }
                suggestedZones = null
            },
            onDismiss = { suggestedZones = null },
        )
    }
}

@Composable
private fun ZoneSuggestionDialog(
    suggestions: ZoneSuggestions,
    selectedCode: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adzan_confirm_area_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val locality = suggestions.localityQuery?.let { " ($it)" } ?: ""
                Text(
                    text = stringResource(
                        R.string.adzan_confirm_area_text,
                        suggestions.state,
                        locality,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                ) {
                    items(suggestions.zones, key = { it.code }) { zone ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = zone.code == selectedCode,
                                    onClick = { onConfirm(zone.code) },
                                )
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = zone.code == selectedCode,
                                onClick = null,
                            )
                            Column(modifier = Modifier.padding(start = 6.dp)) {
                                Text(text = zone.code, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = zone.locality,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.place_cancel))
            }
        },
    )
}

@Composable
internal fun LoadingCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        Text(
            text = stringResource(R.string.status_loading),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
internal fun ErrorNotice(message: String, hasStoredDay: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.status_error_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
            if (hasStoredDay) {
                Text(
                    text = stringResource(R.string.status_showing_cached),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Text(
                    text = stringResource(R.string.status_no_cached),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
internal fun CoverageWarning(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.status_coverage_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(text = message, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun NoDataNotice() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = stringResource(R.string.status_no_data),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
internal fun ZonePickerDialog(
    selectedCode: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = PrayerZones.groupedByState.mapNotNull { (state, zones) ->
        if (zones.isEmpty()) null else state to zones
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.zone_picker_title)) },
        text = {
            Column {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    groups.forEach { (state, zones) ->
                        item(key = "state-$state") {
                            Text(
                                text = state,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            )
                        }
                        items(zones, key = { it.code }) { zone ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = zone.code == selectedCode,
                                        onClick = {
                                            onSelect(zone.code)
                                            onDismiss()
                                        },
                                    )
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = zone.code == selectedCode,
                                    onClick = null,
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(start = 4.dp),
                                ) {
                                    Text(
                                        text = zone.code,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = zone.locality,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.zone_picker_close))
            }
        },
    )
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    bottomPadding: Dp = 0.dp,
    viewModel: AlarmSettingsViewModel = viewModel(factory = AlarmSettingsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var chosenLanguageTag by rememberSaveable { mutableStateOf<String?>(null) }
    var showDataSource by rememberSaveable { mutableStateOf(false) }
    var viewMenu by remember { mutableStateOf(false) }
    var showTimetable by rememberSaveable { mutableStateOf(false) }
    val selectedLanguage = chosenLanguageTag?.let(AppLanguage::fromTag) ?: state.language

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.refreshCapabilities() }

    val audioPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::selectAzanAudio) }

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshCapabilities()
        onPauseOrDispose { }
    }

    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .padding(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onBack) {
                    Text(stringResource(R.string.settings_back))
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SettingsFilterChips(
                        labels = AppLanguage.entries.map { stringResource(it.labelRes) },
                        selectedIndex = AppLanguage.entries.indexOf(selectedLanguage),
                        onSelect = { index ->
                            val language = AppLanguage.entries[index]
                            chosenLanguageTag = language.tag
                            viewModel.setLanguage(language)
                        },
                    )
                    Text(
                        text = stringResource(R.string.settings_language_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.settings_view), style = MaterialTheme.typography.titleMedium)
                    Box {
                        OutlinedButton(onClick = { viewMenu = true }) {
                            Text(stringResource(R.string.view_timetable) + "  ▾")
                        }
                        DropdownMenu(expanded = viewMenu, onDismissRequest = { viewMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.view_timetable)) },
                                onClick = {
                                    viewMenu = false
                                    showTimetable = true
                                },
                            )
                        }
                    }
                    if (showTimetable) {
                        SettingsFilterChips(
                            labels = listOf(
                                stringResource(R.string.view_simple),
                                stringResource(R.string.view_expanded),
                            ),
                            selectedIndex = if (state.expanded) 1 else 0,
                            onSelect = { viewModel.setExpanded(it == 1) },
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ThemeSwatchGrid(
                        selectedTheme = state.theme,
                        darkTheme = state.mode.isDark(isSystemInDarkTheme()),
                        onSelect = viewModel::setTheme,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    Text(
                        text = stringResource(R.string.settings_display_mode),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SettingsFilterChips(
                        labels = DisplayMode.entries.map { mode ->
                            stringResource(
                                when (mode) {
                                    DisplayMode.SYSTEM -> R.string.mode_system
                                    DisplayMode.LIGHT -> R.string.mode_light
                                    DisplayMode.DARK -> R.string.mode_dark
                                },
                            )
                        },
                        selectedIndex = DisplayMode.entries.indexOf(state.mode),
                        onSelect = { viewModel.setMode(DisplayMode.entries[it]) },
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_alarm_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.settings_alarm_note),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = stringResource(R.string.settings_alarm_moved),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        text = stringResource(R.string.settings_azan_audio),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = when (state.audio.status) {
                            AzanAudioStatus.NONE -> stringResource(R.string.settings_audio_none)
                            AzanAudioStatus.READY -> stringResource(
                                R.string.settings_audio_ready,
                                state.audio.selection.displayName
                                    ?: stringResource(R.string.settings_audio_ready_fallback),
                            )
                            else -> state.audio.message
                                ?: stringResource(R.string.settings_audio_error)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.audio.status == AzanAudioStatus.READY) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                            Text(
                                stringResource(
                                    if (state.audio.selection.uri == null) {
                                        R.string.settings_choose_recording
                                    } else {
                                        R.string.settings_change_recording
                                    },
                                ),
                            )
                        }
                        if (state.audio.selection.uri != null) {
                            TextButton(onClick = viewModel::clearAzanAudio) {
                                Text(stringResource(R.string.settings_remove_recording))
                            }
                        }
                        if (state.audio.hasPlayableAudio) {
                            TextButton(
                                onClick = {
                                    viewModel.preview(Prayer.DHUHR, ReminderOptions(ReminderMode.FULL))
                                },
                            ) {
                                Text(stringResource(R.string.settings_test_azan))
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.settings_azan_audio_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (Prayer.entries.any { prayer ->
                            val option = state.settings.options(prayer)
                            option.playsSound && option.mode != ReminderMode.SHORT &&
                                !(state.prayerAudio[prayer] ?: state.audio).hasPlayableAudio
                        }
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_azan_audio_missing),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    state.previewError?.let { error ->
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_schedule_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    state.alarm.nextAlarm?.let { next ->
                        Text(
                            text = stringResource(
                                R.string.settings_next_alarm,
                                stringResource(next.prayer.labelRes),
                                formatDate(next.date, locale),
                                formatTime(next.time),
                                next.zoneCode,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    state.alarm.statusMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_data_source),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.settings_data_source_summary),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { showDataSource = !showDataSource }) {
                            Text(
                                stringResource(
                                    if (showDataSource) {
                                        R.string.adzan_collapse
                                    } else {
                                        R.string.adzan_expand
                                    },
                                ),
                            )
                        }
                    }
                    if (showDataSource) {
                        Text(
                            text = stringResource(R.string.settings_data_source_official),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_data_source_zone,
                                state.zone.locality,
                                state.zone.state,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        val sourceDay = state.sourceDay
                        if (sourceDay != null) {
                            Text(
                                text = stringResource(
                                    R.string.settings_data_source_day,
                                    formatDate(sourceDay.date, locale),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = stringResource(
                                    R.string.settings_data_source_sync,
                                    formatFetchedAt(sourceDay.fetchedAt, locale),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = stringResource(
                                    R.string.settings_data_source_url,
                                    sourceDay.sourceUrl,
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.settings_data_source_no_sync),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(
                            text = stringResource(R.string.settings_data_source_fresh),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = stringResource(R.string.settings_quran_credits_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.settings_quran_credits_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = stringResource(R.string.settings_quran_calligraphy_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.settings_quran_calligraphy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.settings_permissions),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            PermissionCard(
                title = stringResource(R.string.permission_exact),
                description = stringResource(R.string.permission_exact_desc),
                allowed = state.alarm.capabilities.exactAlarmAllowed,
                actionLabel = stringResource(R.string.permission_allow),
                onAction = {
                    openSafely(
                        context,
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${context.packageName}"),
                        ),
                    )
                },
            )

            PermissionCard(
                title = stringResource(R.string.permission_fullscreen),
                description = stringResource(R.string.permission_fullscreen_desc),
                allowed = state.alarm.capabilities.fullScreenAllowed,
                actionLabel = stringResource(R.string.permission_allow),
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        openSafely(
                            context,
                            Intent(
                                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    } else {
                        openAppDetails(context)
                    }
                },
            )

            PermissionCard(
                title = stringResource(R.string.permission_notifications),
                description = stringResource(R.string.permission_notifications_desc),
                allowed = state.alarm.capabilities.notificationsAllowed,
                actionLabel = stringResource(R.string.permission_allow),
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openNotificationSettings(context)
                    }
                },
                secondaryActionLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.alarm.capabilities.notificationsAllowed) {
                    stringResource(R.string.permission_open_settings)
                } else {
                    null
                },
                onSecondaryAction = { openNotificationSettings(context) },
            )

            Text(
                text = stringResource(R.string.settings_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    allowed: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        if (allowed) R.string.permission_allowed else R.string.permission_required,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (allowed) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!allowed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onAction) {
                        Text(actionLabel)
                    }
                    if (secondaryActionLabel != null && onSecondaryAction != null) {
                        TextButton(onClick = onSecondaryAction) {
                            Text(secondaryActionLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchGrid(
    selectedTheme: AppTheme,
    darkTheme: Boolean,
    onSelect: (AppTheme) -> Unit,
    modifier: Modifier = Modifier,
) {
    val themes = AppTheme.entries
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val twoColumns = maxWidth >= 256.dp * fontScale
        Column(
            modifier = Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (twoColumns) {
                themes.chunked(2).forEach { rowThemes ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowThemes.forEach { theme ->
                            ThemeSwatchButton(
                                theme = theme,
                                selected = theme == selectedTheme,
                                darkTheme = darkTheme,
                                onClick = { onSelect(theme) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (rowThemes.size < 2) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            } else {
                themes.forEach { theme ->
                    ThemeSwatchButton(
                        theme = theme,
                        selected = theme == selectedTheme,
                        darkTheme = darkTheme,
                        onClick = { onSelect(theme) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchButton(
    theme: AppTheme,
    selected: Boolean,
    darkTheme: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(theme.labelRes())
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.background
                },
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline
                },
                shape = shape,
            )
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = label
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeSwatch(
            theme = theme,
            darkTheme = darkTheme,
            selected = selected,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThemeSwatch(
    theme: AppTheme,
    darkTheme: Boolean,
    selected: Boolean,
) {
    val scheme = colorsFor(theme, darkTheme)
    val checkColor = MaterialTheme.colorScheme.onPrimary
    val rear = if (darkTheme) scheme.primaryContainer else scheme.primary
    val front = if (darkTheme) scheme.primary else scheme.primaryContainer
    Box(
        modifier = Modifier.size(36.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 3.dp, top = 3.dp)
                .size(21.dp)
                .background(rear),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 3.dp, bottom = 3.dp)
                .size(21.dp)
                .background(front),
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(14.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(8.dp)) {
                    val mark = Path().apply {
                        moveTo(size.width * 0.08f, size.height * 0.52f)
                        lineTo(size.width * 0.38f, size.height * 0.82f)
                        lineTo(size.width * 0.92f, size.height * 0.18f)
                    }
                    drawPath(
                        path = mark,
                        color = checkColor,
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}

private fun AppTheme.labelRes(): Int = when (this) {
    AppTheme.SAGE -> R.string.theme_sage
    AppTheme.SKY -> R.string.theme_sky
    AppTheme.LAVENDER -> R.string.theme_lavender
    AppTheme.SAKURA -> R.string.theme_sakura
    AppTheme.PEACH -> R.string.theme_peach
    AppTheme.LAGOON -> R.string.theme_lagoon
    AppTheme.SAND -> R.string.theme_sand
    AppTheme.MOONLIGHT -> R.string.theme_moonlight
}

@Composable
private fun SettingsFilterChips(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                label = { Text(label) },
            )
        }
    }
}

private fun openNotificationSettings(context: Context) {
    openSafely(
        context,
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

private fun openAppDetails(context: Context) {
    openSafely(
        context,
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ),
    )
}

private fun openSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        openAppDetailsFallback(context)
    }
}

private fun openAppDetailsFallback(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: ActivityNotFoundException) {
        // No system settings screen is available on this device.
    }
}

internal fun formatDate(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofPattern(LONG_DATE_FORMATTER_PATTERN, locale))

internal fun formatTime(time: LocalTime): String = time.format(TIME_FORMATTER)

private fun formatFetchedAt(instant: Instant, locale: Locale): String =
    instant.atZone(MalaysiaTime.zone)
        .format(DateTimeFormatter.ofPattern(FETCHED_AT_FORMATTER_PATTERN, locale))
