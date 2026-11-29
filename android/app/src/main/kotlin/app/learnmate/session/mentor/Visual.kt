package app.learnmate.session.mentor

import app.learnmate.data.api.ApiJson
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import java.util.Locale

enum class ChartType { Bar, Line, Pie }

sealed interface Visual {
    data class Chart(
        val type: ChartType,
        val caption: String,
        val altText: String,
        val labels: List<String>,
        val values: List<Double>,
        val unit: String?,
    ) : Visual

    data class Steps(
        val caption: String,
        val altText: String,
        val steps: List<String>,
    ) : Visual

    data class Table(
        val caption: String,
        val altText: String,
        val columns: List<String>,
        val rows: List<List<String>>,
    ) : Visual

    data class Figure(
        val caption: String,
        val altText: String,
        val figureId: Long,
    ) : Visual

    /** Present on the message but not drawable; shows [VISUAL_PLACEHOLDER]. */
    data object Unreadable : Visual
}

@Serializable
private data class VisualDto(
    val kind: String? = null,
    @SerialName("chart_type") val chartType: String? = null,
    val caption: String? = null,
    @SerialName("alt_text") val altText: String? = null,
    val labels: List<String> = emptyList(),
    val values: List<Double> = emptyList(),
    val unit: String? = null,
    val steps: List<String> = emptyList(),
    val columns: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList(),
    @SerialName("figure_id") val figureId: Long? = null,
)

private const val MAX_POINTS = 6

/** Reads the server's visual block; null when the message has none, [Visual.Unreadable] when it can't be drawn. */
fun parseVisual(json: JsonObject?): Visual? {
    if (json == null) return null
    val dto =
        try {
            ApiJson.decodeFromJsonElement(VisualDto.serializer(), json)
        } catch (_: SerializationException) {
            return Visual.Unreadable
        } catch (_: IllegalArgumentException) {
            return Visual.Unreadable
        }
    val caption = dto.caption?.takeIf { it.isNotBlank() } ?: return Visual.Unreadable
    val alt = dto.altText?.takeIf { it.isNotBlank() } ?: return Visual.Unreadable
    return when (dto.kind) {
        "chart" -> parseChart(dto, caption, alt)
        "steps" -> if (dto.steps.size in 2..5) Visual.Steps(caption, alt, dto.steps) else Visual.Unreadable
        "table" ->
            if (dto.columns.size in 1..3 && dto.rows.size in 1..4 && dto.rows.all { it.size == dto.columns.size }) {
                Visual.Table(caption, alt, dto.columns, dto.rows)
            } else {
                Visual.Unreadable
            }
        "figure" -> dto.figureId?.takeIf { it >= 1 }?.let { Visual.Figure(caption, alt, it) } ?: Visual.Unreadable
        else -> Visual.Unreadable
    }
}

private fun parseChart(
    dto: VisualDto,
    caption: String,
    alt: String,
): Visual {
    val type =
        when (dto.chartType) {
            "bar" -> ChartType.Bar
            "line" -> ChartType.Line
            "pie" -> ChartType.Pie
            else -> return Visual.Unreadable
        }
    val shapeOk =
        dto.labels.isNotEmpty() &&
            dto.labels.size == dto.values.size &&
            dto.labels.size <= MAX_POINTS &&
            dto.values.all { it.isFinite() }
    val pieOk = type != ChartType.Pie || (dto.values.all { it >= 0 } && dto.values.sum() > 0)
    return if (shapeOk && pieOk) Visual.Chart(type, caption, alt, dto.labels, dto.values, dto.unit) else Visual.Unreadable
}

fun formatValue(
    value: Double,
    unit: String?,
): String {
    val number =
        if (value ==
            Math.rint(value)
        ) {
            "%.0f".format(Locale.ROOT, value)
        } else {
            String.format(Locale.ROOT, "%.1f", value).removeSuffix(".0")
        }
    return when {
        unit.isNullOrBlank() -> number
        unit == "%" -> "$number%"
        else -> "$number $unit"
    }
}

/** What a screen reader says for a visual that has no list or table semantics of its own. */
fun textAlternative(visual: Visual): String =
    when (visual) {
        is Visual.Chart -> {
            val data = visual.labels.zip(visual.values).joinToString("; ") { (label, v) -> "$label: ${formatValue(v, visual.unit)}" }
            "${visual.type.name} chart: ${visual.caption}. $data."
        }
        is Visual.Figure -> "Picture from your notes: ${visual.altText}"
        is Visual.Steps -> visual.altText
        is Visual.Table -> visual.altText
        Visual.Unreadable -> VISUAL_PLACEHOLDER
    }
