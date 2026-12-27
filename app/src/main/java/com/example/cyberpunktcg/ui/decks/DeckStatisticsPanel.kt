package com.example.cyberpunktcg.ui.decks

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.cyberpunktcg.R
import com.example.cyberpunktcg.domain.DeckStatistics
import com.example.cyberpunktcg.domain.LAST_CURVE_COST
import com.example.cyberpunktcg.ui.components.labelResId
import com.example.cyberpunktcg.ui.theme.frameColor

// Describe the Main cards of the current draft, including edits that are not saved yet.
@Composable
internal fun DeckStatisticsPanel(statistics: DeckStatistics) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), color = colors.surfaceContainerLow, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (statistics.total == 0) {
                Text(stringResource(R.string.statistics_empty))
                return@Column
            }
            StatisticsHeading(stringResource(R.string.statistics_curve))
            CostCurve(statistics.curve)
            statistics.averageCost?.let { StatisticsNote(stringResource(R.string.statistics_average, it)) }
            if (statistics.unknownCost > 0) {
                StatisticsNote(stringResource(R.string.statistics_unknown_cost, statistics.unknownCost))
            }
            HorizontalDivider(color = colors.outlineVariant)
            StatisticsHeading(stringResource(R.string.statistics_colors))
            statistics.colors.forEach { (color, count) ->
                ShareRow(stringResource(color.labelResId), count, statistics.total, color.frameColor)
            }
            HorizontalDivider(color = colors.outlineVariant)
            StatisticsHeading(stringResource(R.string.statistics_types))
            statistics.types.forEach { (type, count) ->
                ShareRow(stringResource(type.labelResId), count, statistics.total, colors.primary)
            }
            StatisticsNote(stringResource(R.string.statistics_scope))
        }
    }
}

// One hue is enough here. The number above each column carries the exact count.
@Composable
private fun CostCurve(curve: List<Int>) {
    val highest = curve.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        curve.forEachIndexed { cost, count ->
            val label = if (cost == LAST_CURVE_COST) "$cost+" else "$cost"
            val description = stringResource(R.string.statistics_curve_column, label, count)
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(if (count == 0) "" else "$count", style = MaterialTheme.typography.labelMedium)
                Box(
                    Modifier.widthIn(max = 32.dp).fillMaxWidth()
                        .height(if (count == 0) 1.dp else 96.dp * count / highest)
                        .background(
                            if (count == 0) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                        ),
                )
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ShareRow(label: String, count: Int, total: Int, color: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("$count", style = MaterialTheme.typography.labelLarge)
        }
        Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(4.dp))) {
            Box(Modifier.fillMaxWidth(count.toFloat() / total).fillMaxHeight().background(color, RoundedCornerShape(4.dp)))
        }
    }
}

@Composable
private fun StatisticsHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun StatisticsNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
