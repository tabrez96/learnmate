package app.learnmate.ui.mentor

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.learnmate.session.mentor.ChartType
import app.learnmate.session.mentor.VISUAL_PLACEHOLDER
import app.learnmate.session.mentor.Visual
import app.learnmate.session.mentor.textAlternative
import app.learnmate.ui.theme.DarkColors
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.LightColors
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class VisualBlockTest {
    @get:Rule val compose = createComposeRule()

    private val chart =
        Visual.Chart(
            ChartType.Bar,
            "Light soaked up by chlorophyll",
            "alt",
            listOf("Blue light", "Green light", "Red light"),
            listOf(90.0, 15.0, 75.0),
            "%",
        )
    private val steps =
        Visual.Steps("Photosynthesis in 4 steps", "alt", listOf("Roots take in water", "Leaves take in carbon dioxide", "a", "b"))
    private val table =
        Visual.Table(
            "Where a cactus makes its food",
            "alt",
            listOf("", "Most plants", "Cactus"),
            listOf(listOf("Chlorophyll is in", "Leaves", "Green stem"), listOf("Leaves are", "Wide", "Thin spines")),
        )
    private val figure = Visual.Figure("Leaf cross-section", "A leaf", 3)

    private fun show(
        visual: Visual,
        loadFigure: suspend (Long) -> ByteArray? = { null },
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                VisualBlock(visual, LightColors.paper, loadFigure)
            }
        }
    }

    private fun png(): ByteArray {
        val bitmap = Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test
    fun `chart graphic is hidden and its data table is read`() {
        show(chart)
        compose.onNode(hasContentDescription(textAlternative(chart))).assertExists()
        compose.onAllNodesWithText("Blue light").assertCountEquals(0)
        compose.onNodeWithText("Light soaked up by chlorophyll").assertIsDisplayed()
    }

    @Test
    fun `step diagram is an ordered list`() {
        show(steps)
        compose.onNode(hasCollection(4, 1)).assertExists()
        compose
            .onNode(hasContentDescription("Step 2: Leaves take in carbon dioxide"))
            .assert(SemanticsMatcher("row 1") { it.config.getOrNull(SemanticsProperties.CollectionItemInfo)?.rowIndex == 1 })
    }

    @Test
    fun `table is a real table`() {
        show(table)
        compose.onNode(hasCollection(3, 3)).assertExists()
        compose
            .onNodeWithText("Green stem")
            .assert(
                SemanticsMatcher("row 1 column 2") {
                    val info = it.config.getOrNull(SemanticsProperties.CollectionItemInfo)
                    info?.rowIndex == 1 && info.columnIndex == 2
                },
            )
        compose.onNodeWithText("Cactus").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test
    fun `notes image exposes its description and opens the whole picture`() {
        val bytes = png()
        show(figure, { bytes })
        val described =
            hasContentDescription("Picture from your notes: A leaf") and
                SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
        compose.waitUntilAtLeastOneExists(described)
        compose.onNode(described).performClick()
        compose.onNodeWithText("Close").assertIsDisplayed()
    }

    @Test
    fun `notes image that fails to load shows the placeholder`() {
        show(figure, { null })
        compose.waitUntilAtLeastOneExists(hasText(VISUAL_PLACEHOLDER))
        compose.onNodeWithText(VISUAL_PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun `failed notes image still exposes its description`() {
        show(figure, { null })
        compose.waitUntilAtLeastOneExists(hasText(VISUAL_PLACEHOLDER))
        compose
            .onNode(hasContentDescription("Picture from your notes: A leaf $VISUAL_PLACEHOLDER"))
            .assertExists()
    }

    @Test
    fun `narrow step diagram stacks its steps and stays an ordered list`() {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = true) {
                Box(Modifier.width(240.dp)) { VisualBlock(steps, LightColors.paper, { null }) }
            }
        }
        compose.onNode(hasCollection(4, 1)).assertExists()
        val step1 = compose.onNode(hasContentDescription("Step 1: Roots take in water")).getUnclippedBoundsInRoot()
        val step2 = compose.onNode(hasContentDescription("Step 2: Leaves take in carbon dioxide")).getUnclippedBoundsInRoot()
        assertEquals(step1.left, step2.left)
        assertTrue(step2.top >= step1.bottom)
    }

    @Test
    fun `notes image shows a grey panel while loading`() {
        val gate = CompletableDeferred<ByteArray?>()
        show(figure, { gate.await() })
        val loading = compose.onNodeWithTag("visual-loading")
        loading.assertIsDisplayed()
        val config = loading.fetchSemanticsNode().config
        assertEquals(textAlternative(figure), config[SemanticsProperties.ContentDescription].single())
        assertEquals("Loading", config[SemanticsProperties.StateDescription])
    }

    @Test
    fun `unreadable visual shows the placeholder`() {
        show(Visual.Unreadable)
        compose.onNodeWithText(VISUAL_PLACEHOLDER).assertIsDisplayed()
    }

    @Test
    fun `chart colours are blue violet and rose, never gold`() {
        assertEquals(
            listOf(Color(0xFF3949C8), Color(0xFF7B4FE0), Color(0xFFB94A9E)),
            (0..2).map { chartColor(it, LightColors.blue) },
        )
        val gold = listOf(Color(0xFFF2A516), Color(0xFFF57C4B))
        listOf(LightColors.blue, DarkColors.blue).forEach { blue ->
            (0..5).forEach { i -> gold.forEach { assertNotEquals(it, chartColor(i, blue).copy(alpha = 1f)) } }
        }
        assertEquals(LightColors.blue.copy(alpha = 0.6f), chartColor(3, LightColors.blue))
    }

    private fun hasCollection(
        rows: Int,
        columns: Int,
    ) = SemanticsMatcher("collection $rows x $columns") {
        val info = it.config.getOrNull(SemanticsProperties.CollectionInfo)
        info?.rowCount == rows && info.columnCount == columns
    }
}
