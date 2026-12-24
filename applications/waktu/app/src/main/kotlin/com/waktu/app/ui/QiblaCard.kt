package com.waktu.app.ui

import androidx.compose.ui.text.font.FontWeight

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waktu.app.R
import com.waktu.app.data.qibla.CompassAccuracy
import java.util.Locale

/**
 * Qibla compass. The arrow points to the Kaaba relative to the top of the phone,
 * using a true-north corrected rotation-vector heading. Location is only used for
 * the bearing, never to select a prayer zone.
 */
@Composable
fun QiblaCard(
    viewModel: QiblaViewModel = viewModel(factory = QiblaViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) viewModel.refreshLocation()
    }

    LifecycleStartEffect(viewModel) {
        viewModel.startCompass()
        viewModel.refreshLocation()
        onStopOrDispose { viewModel.stopCompass() }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.qibla_heading),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.qibla_compass),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            when (state.locationStatus) {
                QiblaLocationStatus.NOT_REQUESTED,
                QiblaLocationStatus.LOADING,
                -> Text(
                    text = stringResource(R.string.qibla_checking),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                QiblaLocationStatus.PERMISSION_REQUIRED -> {
                    Text(
                        text = stringResource(R.string.qibla_permission),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = {
                            permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        },
                    ) {
                        Text(stringResource(R.string.qibla_allow))
                    }
                }

                QiblaLocationStatus.UNAVAILABLE -> {
                    Text(
                        text = stringResource(R.string.qibla_unavailable),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = viewModel::refreshLocation) {
                        Text(stringResource(R.string.qibla_retry))
                    }
                }

                QiblaLocationStatus.READY -> {
                    CompassDial(
                        relativeAngle = state.relativeAngle,
                        hasSensor = state.sensorAvailable,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    state.qiblaBearing?.let { bearing ->
                        Text(
                            text = stringResource(R.string.qibla_bearing, formatDegrees(bearing)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    state.trueHeading?.let { heading ->
                        Text(
                            text = stringResource(
                                R.string.qibla_heading_value,
                                formatDegrees(heading),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    state.locationAgeMinutes?.let { age ->
                        Text(
                            text = if (age < 1) {
                                stringResource(R.string.qibla_location_age_now)
                            } else {
                                stringResource(R.string.qibla_location_age_min, age)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (age > 60) {
                            Text(
                                text = stringResource(R.string.qibla_location_stale),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    if (!state.sensorAvailable) {
                        Text(
                            text = stringResource(R.string.qibla_no_sensor),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else if (state.trueHeading == null) {
                        Text(
                            text = stringResource(R.string.qibla_waiting_sensor),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.sensorAvailable) {
                        Text(
                            text = stringResource(R.string.qibla_accuracy, state.accuracy.label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.accuracy == CompassAccuracy.LOW ||
                            state.accuracy == CompassAccuracy.UNRELIABLE ||
                            state.accuracy == CompassAccuracy.UNKNOWN
                        ) {
                            Text(
                                text = stringResource(R.string.qibla_calibrate),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            Text(
                text = stringResource(R.string.qibla_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CompassDial(
    relativeAngle: Double?,
    hasSensor: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier.size(200.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().size(200.dp)) {
            val middle = center
            val radius = size.minDimension / 2f
            drawCircle(
                color = scheme.outlineVariant,
                radius = radius - 6.dp.toPx(),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawLine(
                color = scheme.onSurfaceVariant,
                start = Offset(middle.x, middle.y - radius + 10.dp.toPx()),
                end = Offset(middle.x, middle.y - radius + 24.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
            if (relativeAngle != null) {
                rotate(degrees = relativeAngle.toFloat(), pivot = middle) {
                    val tip = Offset(middle.x, middle.y - radius * 0.70f)
                    val tail = Offset(middle.x, middle.y + radius * 0.30f)
                    drawLine(
                        color = scheme.primary,
                        start = tail,
                        end = tip,
                        strokeWidth = 8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    val head = Path().apply {
                        moveTo(tip.x, tip.y)
                        lineTo(tip.x - 14.dp.toPx(), tip.y + 26.dp.toPx())
                        lineTo(tip.x + 14.dp.toPx(), tip.y + 26.dp.toPx())
                        close()
                    }
                    drawPath(head, scheme.primary)
                }
            } else if (hasSensor) {
                drawLine(
                    color = scheme.outline,
                    start = Offset(middle.x, middle.y + radius * 0.25f),
                    end = Offset(middle.x, middle.y - radius * 0.25f),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(color = scheme.primary, radius = 7.dp.toPx(), center = middle)
        }
        Text(
            text = stringResource(R.string.qibla_north),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            style = MaterialTheme.typography.labelMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

private fun formatDegrees(value: Double): String =
    String.format(Locale.US, "%.1f°", value)
