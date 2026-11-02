package io.github.urrurr.appblocker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Simple vertical bar chart. Each bar is a tap target that selects that index.
 * [enabled] == false greys a bar out (e.g. future days). [valueLabel] is shown above the
 * selected bar; the space for it is reserved up front, so selecting a bar never changes its
 * height.
 */
@Composable
fun BarChart(
    values: List<Long>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    valueLabel: ((Long) -> String)? = null,
    enabled: (Int) -> Boolean = { true },
    height: Dp = 160.dp,
) {
    val max = (values.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val colors = MaterialTheme.colorScheme
    val maxBarHeight = height - if (valueLabel != null) LABEL_SPACE else 0.dp
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.SpaceEvenly) {
            values.forEachIndexed { i, v ->
                val target = if (v <= 0) 0f else (v.toFloat() / max).coerceIn(0.03f, 1f)
                val fraction by animateFloatAsState(target, label = "bar")
                val isSelected = i == selected
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .let { if (onSelect != null && enabled(i)) it.clickable { onSelect(i) } else it },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (isSelected && v > 0 && valueLabel != null) {
                        Text(
                            valueLabel(v),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.primary,
                            maxLines = 1,
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth(0.55f)
                            .height(maxBarHeight * fraction)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                            .background(
                                when {
                                    !enabled(i) -> colors.surfaceVariant
                                    isSelected -> colors.primary
                                    else -> colors.primary.copy(alpha = 0.35f)
                                }
                            )
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEachIndexed { i, l ->
                Text(
                    l,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (enabled(i)) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
        }
    }
}

/** Room above the bars for the value of the selected bar. */
private val LABEL_SPACE = 20.dp
