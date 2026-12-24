package com.waktu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.waktu.app.R
import com.waktu.app.data.hijri.HijriMonthRef
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HIJRI_DAY_LABEL_RES = listOf(
    R.string.hijri_day_1,
    R.string.hijri_day_2,
    R.string.hijri_day_3,
    R.string.hijri_day_4,
    R.string.hijri_day_5,
    R.string.hijri_day_6,
    R.string.hijri_day_7,
)

private fun hijriMonthLabelRes(month: Int): Int? = when (month) {
    1 -> R.string.hijri_month_1
    2 -> R.string.hijri_month_2
    3 -> R.string.hijri_month_3
    4 -> R.string.hijri_month_4
    5 -> R.string.hijri_month_5
    6 -> R.string.hijri_month_6
    7 -> R.string.hijri_month_7
    8 -> R.string.hijri_month_8
    9 -> R.string.hijri_month_9
    10 -> R.string.hijri_month_10
    11 -> R.string.hijri_month_11
    12 -> R.string.hijri_month_12
    else -> null
}

/**
 * Hijri month grid rendered strictly from cached JAKIM rows. Missing dates stay
 * blank and are called out; nothing is inferred from a tabular calendar.
 */
@Composable
fun HijriMonthSection(
    state: CalendarUiState,
    onSelectMonth: (HijriMonthRef) -> Unit,
    onSelectDate: ((LocalDate) -> Unit)? = null,
) {
    val view = state.monthView
    val locale = LocalConfiguration.current.locales[0]
    val dateFormatter = remember(locale) {
        DateTimeFormatter.ofPattern("d MMMM yyyy", locale ?: Locale.getDefault())
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (view == null) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.calendar_month),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(
                        if (state.isLoading) R.string.calendar_loading else R.string.calendar_empty,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val index = state.months.indexOf(view.month)
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        enabled = index > 0,
                        onClick = { onSelectMonth(state.months[index - 1]) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_chevron_left),
                            contentDescription = stringResource(R.string.calendar_previous),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val monthLabelRes = hijriMonthLabelRes(view.month.month)
                        Text(
                            text = if (monthLabelRes != null) {
                                stringResource(
                                    R.string.hijri_month_year,
                                    stringResource(monthLabelRes),
                                    view.month.year,
                                )
                            } else {
                                view.label
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                    IconButton(
                        enabled = index in 0 until state.months.lastIndex,
                        onClick = { onSelectMonth(state.months[index + 1]) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_chevron_right),
                            contentDescription = stringResource(R.string.calendar_next),
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    HIJRI_DAY_LABEL_RES.forEach { labelRes ->
                        Text(
                            text = stringResource(labelRes),
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                view.weeks.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { cell ->
                            Box(modifier = Modifier.weight(1f).padding(2.dp)) {
                                if (cell != null) {
                                    val isSelected = cell.gregorianDate == state.selectedDate
                                    val isToday = cell.gregorianDate == state.today
                                    val clickModifier = onSelectDate?.let { select ->
                                        Modifier.clickable { select(cell.gregorianDate) }
                                    } ?: Modifier
                                    val background = when {
                                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                                        isToday -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> Color.Transparent
                                    }
                                    val contentColor = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                        isToday -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val secondaryContentColor = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                        isToday -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    val description = stringResource(
                                        R.string.calendar_select_date,
                                        cell.gregorianDate.format(dateFormatter),
                                        if (isToday) {
                                            stringResource(R.string.home_today)
                                        } else {
                                            hijriMonthLabelRes(view.month.month)?.let {
                                                stringResource(it)
                                            } ?: view.month.month.toString()
                                        },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .then(clickModifier)
                                            .semantics(mergeDescendants = true) {
                                                contentDescription = description
                                                selected = isSelected
                                            }
                                            .background(background)
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = cell.hijriDay.toString(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = if (isToday || isSelected) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Medium
                                                },
                                                color = contentColor,
                                            )
                                            Text(
                                                text = cell.gregorianDate.dayOfMonth.toString(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = secondaryContentColor,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (!view.isComplete) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.calendar_partial),
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                if (view.hasDuplicateOrGap) {
                    Text(
                        text = stringResource(R.string.calendar_gap),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
