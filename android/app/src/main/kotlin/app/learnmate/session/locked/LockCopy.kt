package app.learnmate.session.locked

/** Seconds the "Still there?" warning counts down before the lock. */
const val WARNING_SECONDS = 60

fun warningTitle(name: String): String = if (name.isBlank()) "Still there?" else "Still there, $name?"

fun warningBody(seconds: Int): String =
    "You haven't tapped anything for a while. In $seconds seconds the session locks and a parent will need the PIN to unlock it."

/** `45` becomes `0:45`. */
fun countdownText(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

fun lockedReason(time: String): String =
    "Nothing happened on the tablet for 5 minutes, so Learnmate locked the session at $time. A parent can unlock it with the session PIN."

fun pickUpLine(name: String): String {
    val who = if (name.isBlank()) "The session picks up" else "$name picks up"
    return "$who exactly where the session stopped. The minutes while locked don't count as study time."
}

fun lockedTelegramLine(
    name: String,
    time: String,
): String =
    if (name.isBlank()) {
        "Telegram told: the session locked after 5 minutes with no activity ($time)."
    } else {
        "Telegram told: \"$name's session locked after 5 minutes with no activity ($time).\""
    }
