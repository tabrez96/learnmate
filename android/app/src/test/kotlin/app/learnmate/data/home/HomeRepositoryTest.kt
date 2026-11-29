package app.learnmate.data.home

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.ApiJson
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.HomeDto
import app.learnmate.data.api.TodayDto
import app.learnmate.data.api.httpError
import app.learnmate.domain.Grade
import app.learnmate.domain.GradeBand
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class HomeRepositoryTest {
    private val api = FakeLearnmateApi()
    private val repo = HomeRepository(api)

    @Test
    fun `home returns the api response`() {
        assertEquals(api.home, runBlocking { repo.home() })
        assertEquals(listOf("home"), api.calls)
    }

    @Test
    fun `recentTests passes the limit`() {
        assertEquals(api.recentTests, runBlocking { repo.recentTests(30) })
        assertEquals(listOf(30), api.recentLimits)
    }

    @Test
    fun `home parses the server json`() {
        val json =
            """
            {"child_name":"Sam","grade":7,
             "level":{"number":2,"title":"Starter","next_title":"Learner","floor":200,"next_at":400,"to_next":80},
             "streak_days":3,"points":320,"sessions_this_week":2,"days_this_week":3,
             "average_grade":null,
             "today":{"status":"none","score_pct":null,"band":null,"missed":false},
             "recent_tests":[
               {"id":1,"type":"daily","topic":"Photosynthesis","finished_at":"2026-01-05T10:00:00","status":"done","score_pct":80,"band":"B"},
               {"id":2,"type":"weekly","topic":null,"finished_at":null,"status":"missed","score_pct":null,"band":null}],
             "next_exam":null,"telegram_handle":"@parent"}
            """.trimIndent()
        val home = ApiJson.decodeFromString<HomeDto>(json)
        assertEquals("Sam", home.childName)
        assertEquals(2, home.sessionsThisWeek)
        assertEquals(3, home.daysThisWeek)
        assertNull(home.averageGrade)
        assertNull(home.nextExam)
        assertEquals("@parent", home.telegramHandle)
        assertEquals(Grade.Scored(80, GradeBand.B), home.recentTests[0].grade)
        assertEquals(Grade.Missed, home.recentTests[1].grade)
    }

    @Test
    fun `today grade`() {
        assertEquals(Grade.Scored(80, GradeBand.B), TodayDto("done", 80, "B").grade)
        assertNull(TodayDto("none").grade)
        assertEquals(Grade.Missed, TodayDto("done", missed = true).grade)
    }

    @Test
    fun `home before setup is NotFound`() {
        api.failures["home"] = httpError(404, """{"detail":"Family not set up"}""")
        assertThrows(ApiError.NotFound::class.java) { runBlocking { repo.home() } }
    }
}
