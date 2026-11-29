package app.learnmate.session.mentor

import app.learnmate.data.api.ApiJson
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class VisualTest {
    private fun json(text: String) = ApiJson.parseToJsonElement(text) as JsonObject

    private fun chart(
        type: String = "bar",
        labels: String = """["A","B"]""",
        values: String = "[1,2]",
        unit: String = "null",
    ) = """{"kind":"chart","chart_type":"$type","caption":"Cap","alt_text":"Alt","labels":$labels,"values":$values,"unit":$unit}"""

    private fun unreadable(text: String) = assertEquals(Visual.Unreadable, parseVisual(json(text)), text)

    @Test
    fun `null json gives no visual`() = assertNull(parseVisual(null))

    @Test
    fun `bar line and pie charts parse`() {
        listOf("bar" to ChartType.Bar, "line" to ChartType.Line, "pie" to ChartType.Pie).forEach { (name, type) ->
            assertEquals(
                Visual.Chart(type, "Cap", "Alt", listOf("A", "B"), listOf(1.0, 2.0), "%"),
                parseVisual(json(chart(name, unit = "\"%\""))),
            )
        }
    }

    @Test
    fun `steps table and figure parse`() {
        assertEquals(
            Visual.Steps("Cap", "Alt", listOf("a", "b")),
            parseVisual(json("""{"kind":"steps","caption":"Cap","alt_text":"Alt","steps":["a","b"]}""")),
        )
        assertEquals(
            Visual.Table("Cap", "Alt", listOf("", "X"), listOf(listOf("r", "1"))),
            parseVisual(json("""{"kind":"table","caption":"Cap","alt_text":"Alt","columns":["","X"],"rows":[["r","1"]]}""")),
        )
        assertEquals(
            Visual.Figure("Cap", "Alt", 3),
            parseVisual(json("""{"kind":"figure","caption":"Cap","alt_text":"Alt","figure_id":3}""")),
        )
    }

    @Test
    fun `unknown kind or chart type is unreadable`() {
        unreadable("""{"kind":"map","caption":"Cap","alt_text":"Alt"}""")
        unreadable(chart("donut"))
    }

    @Test
    fun `broken shapes are unreadable`() {
        unreadable("""{"kind":"chart","chart_type":"bar","alt_text":"Alt","labels":["A"],"values":[1]}""")
        unreadable("""{"kind":"chart","chart_type":"bar","caption":"Cap","alt_text":" ","labels":["A"],"values":[1]}""")
        unreadable(chart(values = "[1]"))
        unreadable(chart(labels = """["a","b","c","d","e","f","g"]""", values = "[1,2,3,4,5,6,7]"))
        unreadable(chart(labels = "[]", values = "[]"))
        unreadable(chart("pie", values = "[-1,2]"))
        unreadable(chart("pie", values = "[0,0]"))
        unreadable(chart(values = "\"12\""))
        unreadable("""{"kind":"steps","caption":"Cap","alt_text":"Alt","steps":["a"]}""")
        unreadable("""{"kind":"steps","caption":"Cap","alt_text":"Alt","steps":["a","b","c","d","e","f"]}""")
        unreadable("""{"kind":"table","caption":"Cap","alt_text":"Alt","columns":["X","Y"],"rows":[["r"]]}""")
        unreadable("""{"kind":"table","caption":"Cap","alt_text":"Alt","columns":["X"],"rows":[["1"],["2"],["3"],["4"],["5"]]}""")
        unreadable("""{"kind":"figure","caption":"Cap","alt_text":"Alt","figure_id":0}""")
        unreadable("""{"kind":"figure","caption":"Cap","alt_text":"Alt"}""")
    }

    @Test
    fun `formatValue prints whole numbers, one decimal and units`() {
        assertEquals("90%", formatValue(90.0, "%"))
        assertEquals("2.3", formatValue(2.25, null))
        assertEquals("12 cm", formatValue(12.0, "cm"))
        assertEquals("3", formatValue(3.0, ""))
        assertEquals("3", formatValue(2.96, null))
    }

    @Test
    fun `chart text alternative is its data table`() {
        val chart =
            Visual.Chart(
                ChartType.Bar,
                "Light soaked up by chlorophyll, by colour (about)",
                "alt",
                listOf("Blue light", "Green light", "Red light"),
                listOf(90.0, 15.0, 75.0),
                "%",
            )
        assertEquals(
            "Bar chart: Light soaked up by chlorophyll, by colour (about). Blue light: 90%; Green light: 15%; Red light: 75%.",
            textAlternative(chart),
        )
    }

    @Test
    fun `figure text alternative carries the description`() {
        assertEquals("Picture from your notes: A leaf", textAlternative(Visual.Figure("Cap", "A leaf", 1)))
        assertEquals("Alt", textAlternative(Visual.Steps("Cap", "Alt", listOf("a", "b"))))
        assertEquals(VISUAL_PLACEHOLDER, textAlternative(Visual.Unreadable))
    }
}
