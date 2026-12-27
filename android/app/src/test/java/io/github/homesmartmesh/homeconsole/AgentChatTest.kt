package io.github.homesmartmesh.homeconsole

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentChatTest {
    private fun info(model: String, left: Double?) = AgentInfo(model, 0, left, emptyList())
    private val status = AgentStatus("codex", mapOf("claude" to info("Opus 5.6 medium", 67.7), "codex" to info("Sol 6.2 medium", null)))

    @Test
    fun thePickerShowsTheChoiceUntilAConversationHasItsAgent() {
        assertEquals("Auto · Claude 68% · Codex ?", pickerLabel(status, "auto", null))
        assertEquals("Codex · Sol 6.2 medium · ? left", pickerLabel(status, "codex", null))
        assertEquals("Claude · Opus 5.6 medium · 68% left", pickerLabel(status, "codex", "claude"))
        assertEquals("Auto", pickerLabel(null, "auto", null))
    }

    @Test
    fun windowsAreNamedByTheirLength() {
        assertEquals(listOf("5 h", "7 days", "90 min", "Limit"), listOf(300, 10_080, 90, 0).map(::windowName))
    }

    @Test
    fun answersKeepTheirTextAndLoseTheMarks() {
        val answer = formatAnswer("## State\n**All good**, see `df -h`:\n```sh\nls *\n```\n- one\n  - two\n[docs](https://example.org) [file](/etc/x) 2 * 3 * 4")
        assertEquals("State\nAll good, see df -h:\nls *\n• one\n  • two\ndocs file 2 * 3 * 4", answer.text)
        assertEquals(2, answer.spanStyles.count { it.item.fontWeight == FontWeight.SemiBold })
        assertEquals(2, answer.spanStyles.count { it.item.fontFamily == FontFamily.Monospace })
        assertEquals(1, answer.getLinkAnnotations(0, answer.length).size)
    }

    @Test
    fun anUnfinishedMarkStaysAsWritten() {
        assertEquals("**half and `code", formatAnswer("**half and `code").text)
    }
}
