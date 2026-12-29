package com.waktu.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.waktu.app.R

@Composable
internal fun SalahScreen(
    qibla: Boolean,
    onSelect: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: Dp,
) {
    Surface(Modifier.fillMaxSize(), color = androidx.compose.ui.graphics.Color.Transparent) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            WaktuTabSelector(
                labels = listOf(
                    stringResource(R.string.tab_adzan),
                    stringResource(R.string.tab_qibla),
                ),
                selectedIndex = if (qibla) 1 else 0,
                onSelect = { onSelect(it == 1) },
                showIndicator = true,
            )
            if (qibla) {
                QiblaTabScreen(bottomPadding = bottomPadding)
            } else {
                HomeScreen(
                    onOpenSettings = onOpenSettings,
                    bottomPadding = bottomPadding,
                )
            }
        }
    }
}
