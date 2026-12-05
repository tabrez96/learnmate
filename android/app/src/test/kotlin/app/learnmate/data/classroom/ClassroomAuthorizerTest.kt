package app.learnmate.data.classroom

import app.learnmate.data.api.ClassroomRequestDto
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ClassroomAuthorizerTest {
    @Test
    fun `granted result hides the token in toString`() {
        assertFalse(ClassroomAuthResult.Granted("tok-123").toString().contains("tok-123"))
    }

    @Test
    fun `classroom request hides the token in toString`() {
        val text = ClassroomRequestDto("https://classroom.google.com/c/x/a/y", "tok-123").toString()
        assertFalse(text.contains("tok-123"))
        assertTrue(text.contains("https://classroom.google.com/c/x/a/y"))
    }
}
