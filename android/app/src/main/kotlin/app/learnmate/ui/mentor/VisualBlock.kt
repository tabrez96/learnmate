package app.learnmate.ui.mentor

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.learnmate.session.mentor.ChartType
import app.learnmate.session.mentor.VISUAL_PLACEHOLDER
import app.learnmate.session.mentor.Visual
import app.learnmate.session.mentor.formatValue
import app.learnmate.session.mentor.textAlternative
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.theme.LearnmateColors
import app.learnmate.ui.theme.LearnmateTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val ChartViolet = Color(0xFF7B4FE0)
internal val ChartRose = Color(0xFFB94A9E)
private val FigureHeight = 140.dp
private val MinStepWidth = 120.dp

/** Series colour: Blue, then violet, then rose; never gold. Slices 4-6 repeat the three at 60% alpha. */
internal fun chartColor(
    index: Int,
    blue: Color,
): Color {
    val base = listOf(blue, ChartViolet, ChartRose)[index % 3]
    return if (index < 3) base else base.copy(alpha = 0.6f)
}

private sealed interface FigureLoad {
    data object Loading : FigureLoad

    data object Failed : FigureLoad

    data class Ready(
        val bitmap: ImageBitmap,
    ) : FigureLoad
}

/** The inset panel under a mentor reply: the drawing, then its caption. */
@Composable
fun VisualBlock(
    visual: Visual,
    panel: Color,
    loadFigure: suspend (Long) -> ByteArray?,
    modifier: Modifier = Modifier,
) {
    val colors = LearnmateTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .background(panel, RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("visual"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (visual) {
            Visual.Unreadable -> Caption(VISUAL_PLACEHOLDER)
            is Visual.Chart -> {
                Box(Modifier.clearAndSetSemantics { contentDescription = textAlternative(visual) }) {
                    when (visual.type) {
                        ChartType.Bar -> BarChart(visual, colors)
                        ChartType.Line -> LineChart(visual, colors)
                        ChartType.Pie -> PieChart(visual, colors)
                    }
                }
                Caption(visual.caption)
            }
            is Visual.Steps -> {
                StepDiagram(visual, colors)
                Caption(visual.caption)
            }
            is Visual.Table -> {
                TableView(visual, colors)
                Caption(visual.caption)
            }
            is Visual.Figure -> Figure(visual, loadFigure, colors)
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, color = LearnmateTheme.colors.inkSoft, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun BarChart(
    chart: Visual.Chart,
    colors: LearnmateColors,
) {
    val max = chart.values.max()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        chart.labels.zip(chart.values).forEach { (label, value) ->
            val fraction =
                when {
                    chart.unit == "%" -> value / 100
                    max > 0 -> value / max
                    else -> 0.0
                }.coerceIn(0.0, 1.0).toFloat()
            val bar = chartColor(0, colors.blue)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, color = colors.ink, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(100.dp))
                Canvas(Modifier.weight(1f).height(18.dp)) {
                    val radius = CornerRadius(9.dp.toPx())
                    drawRoundRect(colors.line, size = size, cornerRadius = radius)
                    if (fraction > 0f) drawRoundRect(bar, size = Size(size.width * fraction, size.height), cornerRadius = radius)
                }
                Text(
                    formatValue(value, chart.unit),
                    color = colors.ink,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(56.dp),
                )
            }
        }
    }
}

@Composable
private fun LineChart(
    chart: Visual.Chart,
    colors: LearnmateColors,
) {
    val measurer = rememberTextMeasurer()
    val textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.ink)
    val lineColor = chartColor(0, colors.blue)
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        val top = 20.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val low = minOf(0.0, chart.values.min())
        val high = chart.values.max()
        val n = chart.values.size
        val points =
            chart.values.mapIndexed { i, v ->
                val x = size.width * (i + 0.5f) / n
                val y = if (high == low) (top + bottom) / 2 else bottom - ((v - low) / (high - low)).toFloat() * (bottom - top)
                Offset(x, y)
            }
        drawLine(colors.line, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        points.zipWithNext().forEach { (a, b) -> drawLine(lineColor, a, b, strokeWidth = 3.dp.toPx()) }
        points.forEachIndexed { i, p ->
            drawCircle(lineColor, 5.dp.toPx(), p)
            drawCentred(measurer, formatValue(chart.values[i], chart.unit), textStyle, p.x, p.y - 10.dp.toPx(), above = true)
            drawCentred(measurer, chart.labels[i], textStyle, p.x, bottom + 4.dp.toPx(), above = false)
        }
    }
}

private fun DrawScope.drawCentred(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    x: Float,
    y: Float,
    above: Boolean,
) {
    val layout = measurer.measure(text, style)
    val left = (x - layout.size.width / 2f).coerceIn(0f, (size.width - layout.size.width).coerceAtLeast(0f))
    drawText(layout, topLeft = Offset(left, if (above) y - layout.size.height else y))
}

@Composable
private fun PieChart(
    chart: Visual.Chart,
    colors: LearnmateColors,
) {
    val sum = chart.values.sum()
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(120.dp)) {
            var start = -90f
            chart.values.forEachIndexed { i, v ->
                val sweep = (360 * v / sum).toFloat()
                if (v > 0) drawArc(chartColor(i, colors.blue), start, sweep, useCenter = true)
                start += sweep
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            chart.labels.zip(chart.values).forEachIndexed { i, (label, value) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(10.dp).background(chartColor(i, colors.blue)))
                    Text(
                        label,
                        color = colors.ink,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        formatValue(value, chart.unit),
                        color = colors.ink,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepDiagram(
    diagram: Visual.Steps,
    colors: LearnmateColors,
) {
    val info = Modifier.semantics { collectionInfo = CollectionInfo(rowCount = diagram.steps.size, columnCount = 1) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < MinStepWidth * diagram.steps.size) {
            Column(info.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                diagram.steps.forEachIndexed { i, text ->
                    if (i > 0) {
                        Text("↓", color = colors.inkSoft, modifier = Modifier.padding(vertical = 4.dp).clearAndSetSemantics {})
                    }
                    StepBox(i, text, colors, Modifier.fillMaxWidth())
                }
            }
        } else {
            Row(info.fillMaxWidth().height(IntrinsicSize.Min)) {
                diagram.steps.forEachIndexed { i, text ->
                    if (i > 0) {
                        Text(
                            "→",
                            color = colors.inkSoft,
                            modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 6.dp).clearAndSetSemantics {},
                        )
                    }
                    StepBox(i, text, colors, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun StepBox(
    i: Int,
    text: String,
    colors: LearnmateColors,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .background(colors.card, shape)
            .border(1.dp, colors.line, shape)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {
                collectionItemInfo = CollectionItemInfo(i, 1, 0, 1)
                contentDescription = "Step ${i + 1}: $text"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(24.dp).background(colors.blueTint, CircleShape), contentAlignment = Alignment.Center) {
            Text(
                "${i + 1}",
                color = colors.blueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(text, color = colors.ink, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun TableView(
    table: Visual.Table,
    colors: LearnmateColors,
) {
    val cell = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
    Column(Modifier.semantics { collectionInfo = CollectionInfo(rowCount = table.rows.size + 1, columnCount = table.columns.size) }) {
        Row {
            table.columns.forEachIndexed { c, header ->
                Text(
                    header,
                    color = colors.inkSoft,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier =
                        Modifier
                            .weight(1f)
                            .then(cell)
                            .semantics {
                                collectionItemInfo = CollectionItemInfo(0, 1, c, 1)
                                heading()
                            },
                )
            }
        }
        table.rows.forEachIndexed { r, row ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
            Row {
                row.forEachIndexed { c, text ->
                    Text(
                        text,
                        color = colors.ink,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (c == 0) FontWeight.SemiBold else null,
                        modifier = Modifier.weight(1f).then(cell).semantics { collectionItemInfo = CollectionItemInfo(r + 1, 1, c, 1) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Figure(
    figure: Visual.Figure,
    loadFigure: suspend (Long) -> ByteArray?,
    colors: LearnmateColors,
) {
    val load by produceState<FigureLoad>(FigureLoad.Loading, figure.figureId) {
        value =
            loadFigure(figure.figureId)
                ?.let { bytes -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) } }
                ?.let { FigureLoad.Ready(it.asImageBitmap()) } ?: FigureLoad.Failed
    }
    var open by remember { mutableStateOf(false) }
    when (val l = load) {
        FigureLoad.Loading ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(FigureHeight)
                    .background(colors.line, RoundedCornerShape(12.dp))
                    .testTag("visual-loading")
                    .semantics {
                        contentDescription = textAlternative(figure)
                        stateDescription = "Loading"
                    },
            )
        FigureLoad.Failed ->
            Text(
                VISUAL_PLACEHOLDER,
                color = colors.inkSoft,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { contentDescription = "${textAlternative(figure)} $VISUAL_PLACEHOLDER" },
            )
        is FigureLoad.Ready -> {
            Image(
                l.bitmap,
                contentDescription = textAlternative(figure),
                contentScale = ContentScale.Fit,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(FigureHeight)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = "Open the whole picture") { open = true },
            )
            Caption(figure.caption)
            if (open) {
                Dialog(onDismissRequest = { open = false }) {
                    Column(
                        Modifier.fillMaxWidth().background(colors.card, RoundedCornerShape(20.dp)).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            l.bitmap,
                            contentDescription = textAlternative(figure),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GhostButton("Close", { open = false })
                    }
                }
            }
        }
    }
}
