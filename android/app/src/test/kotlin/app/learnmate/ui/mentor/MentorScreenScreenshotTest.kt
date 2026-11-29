package app.learnmate.ui.mentor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import app.learnmate.session.mentor.ChartType
import app.learnmate.session.mentor.ChatItem
import app.learnmate.session.mentor.MentorUiState
import app.learnmate.session.mentor.Visual
import app.learnmate.ui.theme.LearnmateTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class MentorScreenScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val steps = listOf("What plants need", "Where it happens", "Chlorophyll", "The word equation", "Day and night", "Quick review")

    private fun lesson(
        stepIndex: Int,
        items: List<ChatItem>,
    ) = MentorUiState(
        loading = false,
        ready = true,
        topic = "Photosynthesis",
        stepTitles = steps,
        stepIndex = stepIndex,
        teachingFrom = "Teaching from: Science notes, chapter 4",
        outsideAllowed = true,
        items = items,
    )

    private val notesBytes: ByteArray by lazy {
        val bitmap = Bitmap.createBitmap(640, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFFFFFDF5.toInt())
        val ruled = Paint().apply { color = 0xFFB9C8E6.toInt() }
        repeat(5) { canvas.drawRect(0f, 20f + it * 22f, 640f, 22f + it * 22f, ruled) }
        val outline =
            Paint().apply {
                color = 0xFF2B3A8C.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
        repeat(12) { canvas.drawRoundRect(RectF(20f + it * 50f, 20f, 60f + it * 50f, 100f), 10f, 10f, outline) }
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private val mainState =
        lesson(
            2,
            listOf(
                ChatItem.Student("1", "Green!"),
                ChatItem.Mentor("2", "Yes! +10 That's why leaves look green.", "From: Science notes, p.32"),
                ChatItem.Mentor(
                    "3",
                    "Chlorophyll soaks up blue and red light. Green bounces off, so that's what you see.",
                    "From: Science notes, p.32",
                    visual =
                        Visual.Chart(
                            ChartType.Bar,
                            "Light soaked up by chlorophyll, by colour (about)",
                            "Bar chart of light soaked up",
                            listOf("Blue light", "Green light", "Red light"),
                            listOf(90.0, 15.0, 75.0),
                            "%",
                        ),
                ),
                ChatItem.Student("4", "Where in the leaf is the chlorophyll?"),
                ChatItem.Mentor(
                    "5",
                    "Mostly in the palisade cells, near the top of the leaf. Here it is in your notes:",
                    "From: Science notes, p.31",
                    visual =
                        Visual.Figure(
                            "Leaf cross-section, cropped from your notes. Tap to see the whole page.",
                            "A leaf cross-section with a row of tall palisade cells full of chlorophyll near the top and a stoma at the bottom.",
                            3,
                        ),
                ),
            ),
        )

    private val visualAnswerState =
        lesson(
            3,
            listOf(
                ChatItem.Mentor("1", "Great, you've got chlorophyll. Now let's put it all together.", "From: Science notes, p.34"),
                ChatItem.Mentor(
                    "2",
                    "Here's the whole recipe, one step at a time.",
                    "From: Science notes, p.34",
                    visual =
                        Visual.Steps(
                            "Photosynthesis in 4 steps",
                            "Four steps",
                            listOf(
                                "Roots take in water",
                                "Leaves take in carbon dioxide",
                                "Chlorophyll catches sunlight",
                                "The plant makes glucose and gives off oxygen",
                            ),
                        ),
                ),
                ChatItem.Student("3", "Do cactus plants have chlorophyll too?"),
                ChatItem.Outside(
                    "4",
                    "Yes! A cactus keeps its chlorophyll in its green stem, because its leaves are spines.",
                    "Source: Britannica Kids, \"Cactus\"",
                    visual =
                        Visual.Table(
                            "Where a cactus makes its food",
                            "Table",
                            listOf("", "Most plants", "Cactus"),
                            listOf(
                                listOf("Chlorophyll is in", "Leaves", "Green stem"),
                                listOf("Leaves are", "Wide and flat", "Thin spines"),
                            ),
                        ),
                ),
            ),
        )

    private val chartsState =
        lesson(
            2,
            listOf(
                ChatItem.Mentor(
                    "1",
                    "Hours of study this week.",
                    null,
                    visual =
                        Visual.Chart(
                            ChartType.Line,
                            "Study hours, Monday to Friday",
                            "Line chart",
                            listOf("Mon", "Tue", "Wed", "Thu", "Fri"),
                            listOf(2.0, 3.0, 5.0, 4.0, 6.0),
                            "h",
                        ),
                ),
                ChatItem.Mentor(
                    "2",
                    "What a plant uses.",
                    null,
                    visual =
                        Visual.Chart(
                            ChartType.Pie,
                            "Share of what a plant uses",
                            "Pie chart",
                            listOf("Water", "Carbon dioxide", "Light"),
                            listOf(40.0, 35.0, 25.0),
                            "%",
                        ),
                ),
            ),
        )

    private fun snap(
        name: String,
        state: MentorUiState,
        dark: Boolean,
    ) {
        compose.setContent { Screen(state, dark) }
        // Figures decode off the main thread: wait until none is still a grey loading panel.
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("visual-loading").fetchSemanticsNodes().isEmpty() }
        compose.onRoot().captureRoboImage("src/test/screenshots/mentor/$name.png")
    }

    @Composable
    private fun Screen(
        state: MentorUiState,
        dark: Boolean,
    ) = LearnmateTheme(darkTheme = dark, compact = false) {
        MentorScreen(state, dark, 26, {}, {}, { _, _ -> }, {}, {}, { _, _ -> }, {}, {}, {}, loadFigure = { notesBytes })
    }

    @Test
    fun mentorLight() = snap("mentorLight", mainState, dark = false)

    @Test
    fun mentorDark() = snap("mentorDark", mainState, dark = true)

    @Test
    fun visualAnswerLight() = snap("visualAnswerLight", visualAnswerState, dark = false)

    @Test
    fun visualAnswerDark() = snap("visualAnswerDark", visualAnswerState, dark = true)

    @Test
    fun chartsLight() = snap("chartsLight", chartsState, dark = false)
}
