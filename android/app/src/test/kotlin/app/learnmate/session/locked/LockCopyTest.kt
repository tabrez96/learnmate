package app.learnmate.session.locked

import org.junit.Assert.assertEquals
import org.junit.Test

class LockCopyTest {
    @Test
    fun `countdown shows minutes and padded seconds`() {
        assertEquals("0:45", countdownText(45))
        assertEquals("1:00", countdownText(60))
        assertEquals("0:05", countdownText(5))
    }

    @Test
    fun `warning title with and without a name`() {
        assertEquals("Still there, Omar?", warningTitle("Omar"))
        assertEquals("Still there?", warningTitle(" "))
    }

    @Test
    fun `warning body names the seconds`() =
        assertEquals(
            "You haven't tapped anything for a while. In 60 seconds the session locks and a parent will need the PIN to unlock it.",
            warningBody(60),
        )

    @Test
    fun `locked copy`() {
        assertEquals(
            "Nothing happened on the tablet for 5 minutes, so Learnmate locked the session at 19:12. " +
                "A parent can unlock it with the session PIN.",
            lockedReason("19:12"),
        )
    }

    @Test
    fun `pick up line with and without a name`() {
        assertEquals(
            "Omar picks up exactly where the session stopped. The minutes while locked don't count as study time.",
            pickUpLine("Omar"),
        )
        assertEquals(
            "The session picks up exactly where the session stopped. The minutes while locked don't count as study time.",
            pickUpLine(""),
        )
    }

    @Test
    fun `telegram line with and without a name`() {
        assertEquals(
            "Telegram told: \"Omar's session locked after 5 minutes with no activity (19:12).\"",
            lockedTelegramLine("Omar", "19:12"),
        )
        assertEquals(
            "Telegram told: the session locked after 5 minutes with no activity (19:12).",
            lockedTelegramLine("", "19:12"),
        )
    }
}
