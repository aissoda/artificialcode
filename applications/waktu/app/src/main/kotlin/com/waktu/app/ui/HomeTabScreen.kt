package com.waktu.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waktu.app.R
import com.waktu.app.data.hijri.HijriCalendar
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Home tab: today's dates, month navigation and the selected day's Hijri detail. */
@Composable
fun HomeTabScreen(
    bottomPadding: Dp = 0.dp,
    plannerDate: LocalDate? = null,
    plannerEntryId: String? = null,
    onPlannerConsumed: () -> Unit = {},
    viewModel: CalendarViewModel = viewModel(factory = CalendarViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pendingPlannerDate by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPlannerEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(plannerDate, plannerEntryId) {
        if (plannerDate != null) {
            pendingPlannerDate = plannerDate.toString()
            pendingPlannerEntryId = plannerEntryId
            viewModel.selectDate(plannerDate)
        }
    }
    val dateFormatter = DateTimeFormatter.ofPattern(
        "EEEE, d MMMM yyyy",
        LocalConfiguration.current.locales[0],
    )

    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .padding(bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.home_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            TodayCard(
                today = state.today,
                hijri = homeHijri(state.todayDay?.hijri, dateFormatter.locale.language),
                formatter = dateFormatter,
            )

            HijriMonthSection(
                state = state,
                onSelectMonth = viewModel::selectMonth,
                onSelectDate = viewModel::selectDate,
            )

            SelectedDateCard(
                date = state.selectedDate,
                hijri = state.day?.hijri,
                formatter = dateFormatter,
            )
            key(state.selectedDate) {
                Agenda(
                    date = state.selectedDate,
                    formatter = dateFormatter,
                    select = viewModel::selectDate,
                    revealEntryId = pendingPlannerEntryId.takeIf {
                        pendingPlannerDate == state.selectedDate.toString()
                    },
                    revealRequested = pendingPlannerDate == state.selectedDate.toString(),
                    onRevealHandled = {
                        pendingPlannerDate = null
                        pendingPlannerEntryId = null
                        onPlannerConsumed()
                    },
                )
            }
        }
    }
}

internal fun homeHijri(raw: String?, language: String): String? {
    val date = raw?.let(HijriCalendar::parse) ?: return null
    if (language != "en") return HijriCalendar.format(date)
    val suffix = when (date.day) {
        1, 21 -> "st"
        2, 22 -> "nd"
        3, 23 -> "rd"
        else -> "th"
    }
    return "${date.day}$suffix ${HijriCalendar.monthName(date.month)} ${date.year}"
}

@Composable
private fun TodayCard(
    today: LocalDate,
    hijri: String?,
    formatter: DateTimeFormatter,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = hijri ?: stringResource(R.string.home_no_hijri),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = stringResource(R.string.home_today) + " • " + today.format(formatter),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SelectedDateCard(
    date: LocalDate,
    hijri: String?,
    formatter: DateTimeFormatter,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.home_selected_date),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = date.format(formatter),
                style = MaterialTheme.typography.titleMedium,
            )
            if (hijri != null) {
                Text(
                    text = hijri,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
