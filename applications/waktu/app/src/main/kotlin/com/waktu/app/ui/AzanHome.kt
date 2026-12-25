package com.waktu.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.Slider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.waktu.app.R
import com.waktu.app.alarm.AlarmSettings
import com.waktu.app.alarm.AzanAudioState
import com.waktu.app.alarm.AzanAudioStatus
import com.waktu.app.alarm.Prayer
import com.waktu.app.alarm.ReminderMode
import com.waktu.app.alarm.ReminderOptions
import com.waktu.app.data.directory.PrayerZone
import com.waktu.app.data.places.SavedPlace
import com.waktu.app.data.timetable.NextPrayer
import com.waktu.app.data.timetable.PrayerCountdown
import com.waktu.app.data.timetable.PrayerDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun AzanHomeContent(
    state: HomeUiState,
    alarmState: AlarmSettingsUiState,
    locale: Locale,
    locationMessage: String?,
    isDetectingLocation: Boolean,
    onOpenSettings: () -> Unit,
    onOpenLocation: () -> Unit,
    onSetAlarmEnabled: (Boolean) -> Unit,
    onToggleAlarm: (Prayer, Boolean) -> Unit,
    onToggleSound: (Prayer) -> Unit,
    onToggleVibrate: (Prayer) -> Unit,
    onSetAlertEnabled: (Prayer, Boolean, Int?) -> Unit,
    onSetLead: (Prayer, Int) -> Unit,
    onSelectAudio: (Prayer, Uri) -> Unit,
    onSaveAlarm: (Prayer, ReminderOptions) -> Unit,
    onPreviewAlarm: (Prayer, ReminderOptions) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomPadding)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (alarmState.expanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "waktu.",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.settings_title))
                }
            }
        } else {
            Text(
                text = stringResource(R.string.home_greeting),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            text = formatDate(state.today, locale),
            style = MaterialTheme.typography.titleMedium,
        )
        if (alarmState.expanded) {
            state.day?.hijri?.let { hijri ->
                Text(
                    text = stringResource(R.string.adzan_hijri, hijri),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        LocationHeader(
            activePlace = state.activePlace,
            zone = state.zone,
            onClick = onOpenLocation,
        )

        if (isDetectingLocation) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.adzan_location_detecting),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        locationMessage?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        state.nextPrayer?.let { next ->
            AzanHeroCard(
                next = next,
                nowMillis = state.nowMillis,
                today = state.today,
            )
        }

        val day = state.day
        if (day != null) {
            PrayerTimesPanel(
                day = day,
                alarmState = alarmState,
                isSyncing = state.isSyncing,
                onSetAlarmEnabled = onSetAlarmEnabled,
                onToggleAlarm = onToggleAlarm,
                onToggleSound = onToggleSound,
                onToggleVibrate = onToggleVibrate,
                onSetAlertEnabled = onSetAlertEnabled,
                onSetLead = onSetLead,
                onSelectAudio = onSelectAudio,
                onSaveAlarm = onSaveAlarm,
                onPreviewAlarm = onPreviewAlarm,
                onOpenSettings = onOpenSettings,
            )
            state.warningMessage?.let { CoverageWarning(message = it) }
            state.errorMessage?.let { ErrorNotice(message = it, hasStoredDay = true) }
        } else {
            when {
                state.errorMessage != null -> ErrorNotice(
                    message = state.errorMessage.orEmpty(),
                    hasStoredDay = false,
                )

                state.isLoading || state.isSyncing -> LoadingCard()
                else -> {
                    state.warningMessage?.let { CoverageWarning(message = it) }
                    NoDataNotice()
                }
            }
        }
    }

}

@Composable
private fun LocationHeader(
    activePlace: SavedPlace?,
    zone: PrayerZone,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.adzan_location_change)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics { contentDescription = description },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activePlace?.displayLabel
                        ?: stringResource(R.string.adzan_location_choose),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${zone.state} • ${zone.code} • ${zone.locality}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "▾",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun AzanHeroCard(
    next: NextPrayer,
    nowMillis: Long,
    today: LocalDate,
) {
    val primary = MaterialTheme.colorScheme.primaryContainer
    val secondary = MaterialTheme.colorScheme.tertiaryContainer
    val glow = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = primary),
    ) {
        Column {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
            ) {
                val width = size.width
                val height = size.height
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(primary, secondary, primary.copy(alpha = 0.9f)),
                    ),
                )
                drawCircle(
                    color = glow.copy(alpha = 0.22f),
                    radius = height * 0.20f,
                    center = Offset(width * 0.78f, height * 0.28f),
                )
                drawCircle(
                    color = primary,
                    radius = height * 0.16f,
                    center = Offset(width * 0.84f, height * 0.24f),
                )
                drawCircle(
                    color = glow.copy(alpha = 0.30f),
                    radius = height * 0.018f,
                    center = Offset(width * 0.12f, height * 0.22f),
                )
                val base = height * 0.82f
                drawRect(
                    color = glow.copy(alpha = 0.16f),
                    topLeft = Offset(0f, base),
                    size = Size(width, height - base),
                )
                val bodyWidth = width * 0.42f
                val left = (width - bodyWidth) / 2f
                drawRoundRect(
                    color = glow.copy(alpha = 0.34f),
                    topLeft = Offset(left, base - height * 0.30f),
                    size = Size(bodyWidth, height * 0.30f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f),
                )
                drawCircle(
                    color = glow.copy(alpha = 0.38f),
                    radius = bodyWidth * 0.27f,
                    center = Offset(width / 2f, base - height * 0.30f),
                )
                drawRoundRect(
                    color = glow.copy(alpha = 0.30f),
                    topLeft = Offset(width * 0.47f, base - height * 0.45f),
                    size = Size(width * 0.06f, height * 0.15f),
                )
                val dome = Path().apply {
                    moveTo(width * 0.30f, base - height * 0.34f)
                    quadraticTo(width * 0.30f, base - height * 0.52f, width * 0.38f, base - height * 0.52f)
                    quadraticTo(width * 0.38f, base - height * 0.34f, width * 0.30f, base - height * 0.34f)
                    close()
                }
                drawPath(dome, glow.copy(alpha = 0.26f))
                drawLine(
                    color = glow.copy(alpha = 0.30f),
                    start = Offset(width * 0.30f, base - height * 0.34f),
                    end = Offset(width * 0.30f, base),
                    strokeWidth = 5f,
                )
                drawLine(
                    color = glow.copy(alpha = 0.30f),
                    start = Offset(width * 0.38f, base - height * 0.34f),
                    end = Offset(width * 0.38f, base),
                    strokeWidth = 5f,
                )
                val minaretX = width * 0.62f
                drawLine(
                    color = glow.copy(alpha = 0.32f),
                    start = Offset(minaretX, base),
                    end = Offset(minaretX, base - height * 0.46f),
                    strokeWidth = 6f,
                )
                drawCircle(
                    color = glow.copy(alpha = 0.32f),
                    radius = 8f,
                    center = Offset(minaretX, base - height * 0.49f),
                )
                drawLine(
                    color = glow.copy(alpha = 0.18f),
                    start = Offset(0f, base),
                    end = Offset(width, base),
                    strokeWidth = 2f,
                )
            }
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.adzan_next),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(
                            R.string.adzan_next_time,
                            stringResource(next.prayer.labelRes),
                            formatTime(next.time),
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(
                            if (next.date == today) {
                                R.string.adzan_today
                            } else {
                                R.string.adzan_tomorrow
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PrayerCountdown.formatRemaining(next.triggerAtMillis - nowMillis),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(R.string.adzan_remaining),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun PrayerTimesPanel(
    day: PrayerDay,
    alarmState: AlarmSettingsUiState,
    isSyncing: Boolean,
    onSetAlarmEnabled: (Boolean) -> Unit,
    onToggleAlarm: (Prayer, Boolean) -> Unit,
    onToggleSound: (Prayer) -> Unit,
    onToggleVibrate: (Prayer) -> Unit,
    onSetAlertEnabled: (Prayer, Boolean, Int?) -> Unit,
    onSetLead: (Prayer, Int) -> Unit,
    onSelectAudio: (Prayer, Uri) -> Unit,
    onSaveAlarm: (Prayer, ReminderOptions) -> Unit,
    onPreviewAlarm: (Prayer, ReminderOptions) -> Unit,
    onOpenSettings: () -> Unit,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var editingPrayer by rememberSaveable { mutableStateOf<Prayer?>(null) }
    var alertPrompt by rememberSaveable { mutableStateOf<Prayer?>(null) }
    val simple = !alarmState.expanded
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = if (simple) 4.dp else 16.dp,
                vertical = 12.dp,
            ),
        ) {
            if (alarmState.isLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            if (simple) {
                MuteControl(alarmState, onSetAlarmEnabled)
            } else {
                WaktuTabSelector(
                    labels = listOf(
                        stringResource(R.string.adzan_time),
                        stringResource(R.string.adzan_alarm),
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
            }
            if (isSyncing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }

            if (simple || selectedTab == 0) {
                if (!simple) Text(
                    text = stringResource(R.string.adzan_time_mode_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Prayer.entries.forEachIndexed { index, prayer ->
                    TimeRow(
                        prayer = prayer,
                        time = prayer.timeOf(day),
                        settings = if (simple) alarmState.settings else null,
                        audio = if (simple) {
                            alarmState.prayerAudio[prayer] ?: alarmState.audio
                        } else {
                            null
                        },
                        onToggle = { enabled -> onToggleAlarm(prayer, enabled) },
                        onSound = { onToggleSound(prayer) },
                        onAlert = {
                            val settings = alarmState.settings
                            if (settings.leadOf(prayer) > 0) {
                                onSetAlertEnabled(prayer, false, null)
                            } else {
                                val remembered = settings.lastLeadOf(prayer)
                                if (remembered != null) {
                                    onSetAlertEnabled(prayer, true, remembered)
                                } else {
                                    alertPrompt = prayer
                                }
                            }
                        },
                        onVibrate = { onToggleVibrate(prayer) },
                        onEdit = { editingPrayer = prayer },
                    )
                    if (index != Prayer.entries.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            } else {
                AlarmList(
                    alarmState = alarmState,
                    onSetAlarmEnabled = onSetAlarmEnabled,
                    onToggleAlarm = onToggleAlarm,
                    onEditAlarm = { editingPrayer = it },
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }

    editingPrayer?.let { prayer ->
        if (simple) {
            AlarmOptionsDialog(
                prayer = prayer,
                alarmState = alarmState,
                onSelectAudio = { uri -> onSelectAudio(prayer, uri) },
                onLead = { minutes -> onSetLead(prayer, minutes) },
                onSaveAlarm = { options -> onSaveAlarm(prayer, options); editingPrayer = null },
                onDismiss = { editingPrayer = null },
            )
        } else {
            AlarmEditDialog(
                prayer = prayer,
                alarmState = alarmState,
                onSave = { options ->
                    onSaveAlarm(prayer, options)
                    editingPrayer = null
                },
                onPreview = { options -> onPreviewAlarm(prayer, options) },
                onDismiss = { editingPrayer = null },
                onOpenSettings = onOpenSettings,
            )
        }
    }
    alertPrompt?.let { prayer ->
        AlertMinutesDialog(
            prayer = prayer,
            initial = alarmState.settings.lastLeadOf(prayer) ?: 5,
            onConfirm = { minutes ->
                onSetAlertEnabled(prayer, true, minutes)
                alertPrompt = null
            },
            onDismiss = { alertPrompt = null },
        )
    }
}

@Composable
private fun MuteControl(
    state: AlarmSettingsUiState,
    onEnabled: (Boolean) -> Unit,
) {
    val muted = !state.settings.enabled
    val label = stringResource(R.string.mute_all)
    val status = stringResource(if (muted) R.string.muted else R.string.settings_enabled)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = if (muted) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
        }
        Icon(
            painterResource(if (muted) R.drawable.ic_sound_off else R.drawable.ic_sound_on),
            contentDescription = null,
            tint = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
        )
        Switch(
            checked = muted,
            onCheckedChange = { onEnabled(!it) },
            modifier = Modifier.padding(start = 8.dp).semantics {
                contentDescription = label
                stateDescription = status
            },
        )
    }
    val caps = state.alarm.capabilities
    val warning = when {
        muted -> null
        !state.explicitZone -> R.string.settings_zone_required
        !caps.notificationsAllowed || !caps.exactAlarmAllowed -> R.string.alarm_permissions_needed
        Prayer.entries.any {
            val option = state.settings.options(it)
            option.playsSound && option.mode != ReminderMode.SHORT &&
                !state.audioFor(it).hasPlayableAudio
        } -> R.string.adzan_audio_required
        else -> null
    }
    if (warning != null) {
        Text(
            text = stringResource(warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun AlarmSettingsUiState.audioFor(prayer: Prayer): AzanAudioState =
    prayerAudio[prayer] ?: audio

@Composable
private fun TimeRow(
    prayer: Prayer,
    time: LocalTime,
    settings: AlarmSettings?,
    audio: AzanAudioState?,
    onToggle: (Boolean) -> Unit,
    onSound: () -> Unit,
    onAlert: () -> Unit,
    onVibrate: () -> Unit,
    onEdit: () -> Unit,
) {
    if (settings == null || audio == null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(prayer.labelRes),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(
                        if (prayer.isObligatory) {
                            R.string.prayer_obligatory
                        } else {
                            R.string.prayer_optional
                        },
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = formatTime(time),
                fontSize = WaktuType.time,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        return
    }
    val option = settings.options(prayer)
    val rowEnabled = option.mode != ReminderMode.OFF
    val rowStatus = alarmSummary(option.mode, option.lead)
    val prayerLabel = stringResource(prayer.labelRes)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val fitsHorizontal = maxWidth >= 240.dp + 84.dp * fontScale
        if (fitsHorizontal) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                    Text(
                        text = prayerLabel,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = formatTime(time),
                        fontSize = WaktuType.time,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TimeRowControls(
                    prayerLabel = prayerLabel,
                    option = option,
                    rowEnabled = rowEnabled,
                    settingsEnabled = settings.enabled,
                    rowStatus = rowStatus,
                    onToggle = onToggle,
                    onSound = onSound,
                    onAlert = onAlert,
                    onVibrate = onVibrate,
                    onEdit = onEdit,
                    modifier = Modifier.width(240.dp),
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = prayerLabel,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = formatTime(time),
                    fontSize = WaktuType.time,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                TimeRowControls(
                    prayerLabel = prayerLabel,
                    option = option,
                    rowEnabled = rowEnabled,
                    settingsEnabled = settings.enabled,
                    rowStatus = rowStatus,
                    onToggle = onToggle,
                    onSound = onSound,
                    onAlert = onAlert,
                    onVibrate = onVibrate,
                    onEdit = onEdit,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun TimeRowControls(
    prayerLabel: String,
    option: ReminderOptions,
    rowEnabled: Boolean,
    settingsEnabled: Boolean,
    rowStatus: String,
    onToggle: (Boolean) -> Unit,
    onSound: () -> Unit,
    onAlert: () -> Unit,
    onVibrate: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controlsEnabled = settingsEnabled && rowEnabled
    val onText = stringResource(R.string.adzan_state_on)
    val offText = stringResource(R.string.adzan_state_off)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowToggle(
            checked = option.playsSound,
            enabled = controlsEnabled,
            iconOn = R.drawable.ic_sound_on,
            iconOff = R.drawable.ic_sound_off,
            description = stringResource(
                R.string.adzan_control_for,
                stringResource(R.string.adzan_sound),
                prayerLabel,
            ),
            state = if (option.playsSound) onText else offText,
            onClick = onSound,
        )
        RowToggle(
            checked = option.lead > 0,
            enabled = controlsEnabled,
            iconOn = R.drawable.ic_alert_on,
            iconOff = R.drawable.ic_alert_off,
            description = stringResource(
                R.string.adzan_control_for,
                stringResource(R.string.adzan_alert),
                prayerLabel,
            ),
            state = if (option.lead > 0) {
                stringResource(R.string.adzan_lead_minutes, option.lead)
            } else {
                offText
            },
            onClick = onAlert,
        )
        RowToggle(
            checked = option.vibrate,
            enabled = controlsEnabled,
            iconOn = R.drawable.ic_vibrate_on,
            iconOff = R.drawable.ic_vibrate_off,
            description = stringResource(
                R.string.adzan_control_for,
                stringResource(R.string.adzan_vibrate),
                prayerLabel,
            ),
            state = if (option.vibrate) onText else offText,
            onClick = onVibrate,
        )
        RowToggle(
            checked = rowEnabled,
            enabled = settingsEnabled,
            iconOn = R.drawable.ic_toggle_on,
            iconOff = R.drawable.ic_toggle_off,
            description = stringResource(R.string.adzan_alarm_toggle, prayerLabel),
            state = if (rowEnabled) onText else offText,
            onClick = { onToggle(!rowEnabled) },
        )
        IconButton(
            onClick = onEdit,
            modifier = Modifier
                .size(48.dp)
                .semantics { stateDescription = rowStatus },
        ) {
            Icon(
                painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.adzan_alarm_edit, prayerLabel),
                tint = if (rowEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun RowToggle(
    checked: Boolean,
    enabled: Boolean,
    iconOn: Int,
    iconOff: Int,
    description: String,
    state: String,
    onClick: () -> Unit,
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        checked -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    IconToggleButton(
        checked = checked,
        onCheckedChange = { onClick() },
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .semantics {
                contentDescription = description
                stateDescription = state
            },
    ) {
        Icon(
            painterResource(if (checked) iconOn else iconOff),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun AlarmList(
    alarmState: AlarmSettingsUiState,
    onSetAlarmEnabled: (Boolean) -> Unit,
    onToggleAlarm: (Prayer, Boolean) -> Unit,
    onEditAlarm: (Prayer) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val settings = alarmState.settings
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_alarm_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(
                    if (settings.enabled) R.string.settings_enabled else R.string.settings_disabled,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = settings.enabled,
            onCheckedChange = onSetAlarmEnabled,
        )
    }
    Text(
        text = stringResource(R.string.adzan_alarm_mode_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (!alarmState.explicitZone) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
            Text(
                text = stringResource(R.string.settings_zone_required),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(12.dp),
            )
        }
    }
    if (Prayer.entries.any { prayer ->
            val options = settings.options(prayer)
            options.playsSound && options.mode != ReminderMode.SHORT &&
                !alarmState.audioFor(prayer).hasPlayableAudio
        }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.adzan_audio_required),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.adzan_open_settings))
                }
            }
        }
    }

    HorizontalDivider(
        modifier = Modifier.padding(vertical = 6.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )

    Prayer.entries.forEachIndexed { index, prayer ->
        val mode = settings.modeOf(prayer)
        val lead = settings.leadOf(prayer)
        val toggleDescription = stringResource(R.string.adzan_alarm_toggle, stringResource(prayer.labelRes))
        val editDescription = stringResource(R.string.adzan_alarm_edit, stringResource(prayer.labelRes))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(prayer.labelRes),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = alarmSummary(mode = mode, lead = lead),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = mode != ReminderMode.OFF,
                onCheckedChange = { checked -> onToggleAlarm(prayer, checked) },
                enabled = settings.enabled,
                modifier = Modifier.semantics { contentDescription = toggleDescription },
            )
            TextButton(
                onClick = { onEditAlarm(prayer) },
                modifier = Modifier.semantics {
                    contentDescription = editDescription
                },
            ) {
                Text(stringResource(R.string.adzan_expand))
            }
        }
        if (index != Prayer.entries.lastIndex) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
        }
    }
    Text(
        text = stringResource(R.string.adzan_lead_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun alarmSummary(mode: ReminderMode, lead: Int): String = when {
    mode == ReminderMode.OFF -> stringResource(R.string.adzan_alarm_off)
    lead > 0 -> stringResource(
        R.string.adzan_alarm_summary,
        stringResource(mode.labelRes),
        lead,
    )
    else -> stringResource(
        R.string.adzan_alarm_summary_no_lead,
        stringResource(mode.labelRes),
    )
}

@Composable
private fun AlarmOptionsDialog(
    prayer: Prayer,
    alarmState: AlarmSettingsUiState,
    onSelectAudio: (Uri) -> Unit,
    onLead: (Int) -> Unit,
    onSaveAlarm: (ReminderOptions) -> Unit,
    onDismiss: () -> Unit,
) {
    val prayerLabel = stringResource(prayer.labelRes)
    val audio = alarmState.audioFor(prayer)
    val lead = alarmState.settings.leadOf(prayer)
    var volume by rememberSaveable(prayer) {
        mutableIntStateOf(alarmState.settings.options(prayer).volume)
    }
    var showLeads by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onSelectAudio)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.adzan_alarm_edit_title, prayerLabel))
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_azan_audio),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = when (audio.status) {
                        AzanAudioStatus.READY -> if (!audio.selection.displayName.isNullOrBlank()) {
                            stringResource(R.string.settings_audio_ready, audio.selection.displayName)
                        } else {
                            stringResource(R.string.settings_audio_ready_fallback)
                        }
                        AzanAudioStatus.NONE -> stringResource(R.string.settings_audio_none)
                        else -> stringResource(R.string.settings_audio_error)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (audio.hasPlayableAudio) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Button(onClick = { picker.launch(arrayOf("audio/*")) }) {
                    Text(
                        stringResource(
                            if (audio.selection.uri == null) {
                                R.string.settings_choose_recording
                            } else {
                                R.string.settings_change_recording
                            },
                        ),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = stringResource(R.string.adzan_lead_time),
                    style = MaterialTheme.typography.labelLarge,
                )
                Box {
                    OutlinedButton(onClick = { showLeads = true }) {
                        Text(leadLabel(lead) + "  ▾")
                    }
                    DropdownMenu(
                        expanded = showLeads,
                        onDismissRequest = { showLeads = false },
                    ) {
                        AlarmSettings.PRE_REMINDER_OPTIONS.forEach { minutes ->
                            DropdownMenuItem(
                                text = { Text(leadLabel(minutes)) },
                                onClick = {
                                    onLead(minutes)
                                    showLeads = false
                                },
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.adzan_lead_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val volumeLabel = stringResource(R.string.alarm_volume, volume)
                Text(volumeLabel, style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = volume.toFloat(),
                    onValueChange = { volume = it.toInt() },
                    valueRange = 0f..100f,
                    steps = 99,
                    modifier = Modifier.semantics { contentDescription = volumeLabel },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveAlarm(alarmState.settings.options(prayer).copy(volume = volume))
                },
            ) {
                Text(stringResource(R.string.place_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.place_cancel))
            }
        },
    )
}

@Composable
private fun AlertMinutesDialog(
    prayer: Prayer,
    initial: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val prayerLabel = stringResource(prayer.labelRes)
    var chosen by rememberSaveable(prayer) { mutableIntStateOf(initial.coerceIn(1, 30)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.adzan_alert_prompt_title, prayerLabel))
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.adzan_alert_prompt_body, prayerLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                (1..AlarmSettings.MAX_LEAD_MINUTES).forEach { minutes ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = chosen == minutes,
                                role = Role.RadioButton,
                                onClick = { chosen = minutes },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = chosen == minutes, onClick = null)
                        Text(
                            text = leadLabel(minutes),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(chosen) }) {
                Text(stringResource(R.string.place_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.place_cancel))
            }
        },
    )
}

@Composable
private fun AlarmEditDialog(
    prayer: Prayer,
    alarmState: AlarmSettingsUiState,
    onSave: (ReminderOptions) -> Unit,
    onPreview: (ReminderOptions) -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var mode by rememberSaveable(prayer) { mutableStateOf(alarmState.settings.modeOf(prayer)) }
    var lead by rememberSaveable(prayer) { mutableIntStateOf(alarmState.settings.leadOf(prayer)) }
    val saved = alarmState.settings.options(prayer)
    var volume by rememberSaveable(prayer) { mutableIntStateOf(saved.volume) }
    var shortVibration by rememberSaveable(prayer) { mutableStateOf(saved.shortVibration) }
    var showLeads by rememberSaveable { mutableStateOf(false) }
    val options = ReminderOptions(mode, lead, volume, shortVibration)
    val needsAudio = options.playsSound && mode != ReminderMode.SHORT &&
        !alarmState.audioFor(prayer).hasPlayableAudio
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.adzan_alarm_edit_title, stringResource(prayer.labelRes)))
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.adzan_mode),
                    style = MaterialTheme.typography.labelLarge,
                )
                ReminderMode.entries.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(mode == option, role = Role.RadioButton) { mode = option },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == option, onClick = null)
                        Text(
                            text = stringResource(option.labelRes),
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
                if (mode == ReminderMode.SHORT) {
                    Text(
                        text = stringResource(R.string.reminder_legacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (mode != ReminderMode.OFF) {
                    if (options.hasAudio) {
                        val label = stringResource(R.string.alarm_volume, volume)
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = volume.toFloat(),
                            onValueChange = { volume = it.toInt() },
                            valueRange = 0f..100f,
                            modifier = Modifier.semantics { contentDescription = label },
                        )
                    }
                    val vibrate = stringResource(R.string.reminder_vibrate)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(vibrate, Modifier.weight(1f))
                        Switch(
                            checked = options.vibrate,
                            onCheckedChange = {
                                val next = options.withVibration(it)
                                mode = next.mode
                                shortVibration = next.shortVibration
                            },
                            modifier = Modifier.semantics { contentDescription = vibrate },
                        )
                    }
                    Text(
                        text = stringResource(R.string.adzan_lead_time),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Box {
                        OutlinedButton(onClick = { showLeads = true }) {
                            Text(leadLabel(lead) + "  ▾")
                        }
                        DropdownMenu(expanded = showLeads, onDismissRequest = { showLeads = false }) {
                            AlarmSettings.PRE_REMINDER_OPTIONS.forEach { minutes ->
                                DropdownMenuItem(
                                    text = { Text(leadLabel(minutes)) },
                                    onClick = {
                                        lead = minutes
                                        showLeads = false
                                    },
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.adzan_lead_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (needsAudio) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = stringResource(R.string.adzan_audio_required),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(onClick = onOpenSettings) {
                                Text(stringResource(R.string.adzan_open_settings))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (mode != ReminderMode.OFF) {
                    TextButton(onClick = { onPreview(options) }) {
                        Text(stringResource(R.string.adzan_preview))
                    }
                }
                Button(onClick = { onSave(options) }) {
                    Text(stringResource(R.string.place_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.place_cancel))
            }
        },
    )
}

@Composable
private fun leadLabel(minutes: Int) = if (minutes == 0) stringResource(R.string.adzan_lead_off)
    else stringResource(R.string.adzan_lead_minutes, minutes)

@Composable
internal fun LocationSelectorDialog(
    activePlace: SavedPlace?,
    places: List<SavedPlace>,
    zone: PrayerZone,
    isDetectingLocation: Boolean,
    locationMessage: String?,
    onDetect: () -> Unit,
    onActivate: (Long) -> Unit,
    onToggleFavourite: (Long) -> Unit,
    onChooseZone: () -> Unit,
    onManage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val favourites = places.filter { it.isFavourite }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.adzan_location_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = activePlace?.displayLabel
                        ?: stringResource(R.string.adzan_no_places),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${zone.state} • ${zone.code} • ${zone.locality}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = onDetect, enabled = !isDetectingLocation) {
                    Text(
                        text = stringResource(
                            if (isDetectingLocation) {
                                R.string.adzan_location_detecting
                            } else {
                                R.string.adzan_location_detect
                            },
                        ),
                    )
                }
                locationMessage?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    text = stringResource(R.string.adzan_location_explainer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (favourites.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.adzan_location_favourites),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    favourites.forEach { place ->
                        PlaceChoiceRow(
                            place = place,
                            selected = place.isActive,
                            onActivate = { onActivate(place.id) },
                            onToggleFavourite = { onToggleFavourite(place.id) },
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.adzan_location_saved),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (places.isEmpty()) {
                    Text(
                        text = stringResource(R.string.adzan_no_places),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    places.forEach { place ->
                        PlaceChoiceRow(
                            place = place,
                            selected = place.isActive,
                            onActivate = { onActivate(place.id) },
                            onToggleFavourite = { onToggleFavourite(place.id) },
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OutlinedButton(onClick = onChooseZone, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.adzan_location_choose))
                }
                TextButton(onClick = onManage, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.adzan_manage_places))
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
private fun PlaceChoiceRow(
    place: SavedPlace,
    selected: Boolean,
    onActivate: () -> Unit,
    onToggleFavourite: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onActivate)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text(text = place.displayLabel, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "${place.zone.state} • ${place.zone.locality}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onToggleFavourite) {
            Text(
                text = if (place.isFavourite) "★" else "☆",
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
