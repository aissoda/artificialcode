package com.waktu.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.width

/**
 * Shared header selector: borderless, transparent, compact labels and a short active underline.
 */
@Composable
internal fun WaktuTabSelector(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showWave: Boolean = false,
) {
    if (showWave) {
        val base = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        val accent = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Canvas(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 36.dp)),
            ) {
                val first = Path().apply {
                    moveTo(0f, size.height * .58f)
                    cubicTo(size.width * .18f, size.height * .34f, size.width * .32f, size.height * .78f, size.width * .5f, size.height * .5f)
                    cubicTo(size.width * .68f, size.height * .22f, size.width * .83f, size.height * .65f, size.width, size.height * .38f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(first, base)
                val second = Path().apply {
                    moveTo(0f, size.height * .82f)
                    cubicTo(size.width * .22f, size.height * .62f, size.width * .37f, size.height * .94f, size.width * .58f, size.height * .68f)
                    cubicTo(size.width * .75f, size.height * .46f, size.width * .88f, size.height * .78f, size.width, size.height * .62f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(second, accent)
            }
            selectorRow(labels, selectedIndex, onSelect, showIndicator = true)
        }
    } else {
        selectorRow(labels, selectedIndex, onSelect, showIndicator = false)
    }
}

@Composable
private fun selectorRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    showIndicator: Boolean,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val cellWidth = maxWidth / labels.size.coerceAtLeast(1)
        val indicatorWidth = cellWidth * .32f
        val target = cellWidth * selectedIndex + (cellWidth - indicatorWidth) / 2
        val offset by animateDpAsState(target, animationSpec = tween(220), label = "tab-underline")
        Row(verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, label ->
                SelectorItem(label, index == selectedIndex, { onSelect(index) })
            }
        }
        if (showIndicator && labels.isNotEmpty()) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = offset)
                    .width(indicatorWidth)
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
            )
        }
    }
}

@Composable
private fun RowScope.SelectorItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.Tab,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                fontSize = WaktuType.tab,
                lineHeight = 21.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
