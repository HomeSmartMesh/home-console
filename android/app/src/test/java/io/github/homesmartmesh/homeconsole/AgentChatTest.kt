package io.github.homesmartmesh.homeconsole

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentChatTest {
    private fun topic(id: String, status: String, updated: Long) = AgentTopic(id, id, "codex", status, updated)

    @Test
    fun stepsAreShortAndReadable() {
        assertEquals("I will look first.", readableStep("I will look first.\nThen act."))
        assertEquals("Run uptime -p; id", readableStep("Run: /bin/bash -lc 'uptime -p; id'"))
        assertEquals("Run pwd; cat a", readableStep("Run: /bin/bash -lc \"pwd; cat a"))
        assertEquals("Run df -h", readableStep("Bash: df -h"))
        assertEquals("Check the disk", readableStep("Bash: Check the disk"))
        assertEquals("Edit server.py, a.md", readableStep("Edit: /home/x/server.py, docs/a.md"))
        assertEquals("Note: this stays", readableStep("Note: this stays"))
    }

    @Test
    fun durationsUseTheLargestUnit() {
        assertEquals(listOf("59 s", "1 min", "1 h 2 min"), listOf(59L, 119L, 3_725L).map(::jobTime))
    }

    @Test
    fun onlyAnswersThatFinishedLaterAreNew() {
        var saved: String? = null
        val old = topic("old", "done", 100)
        val job = topic("job", "running", 90)
        val chats = ReadChats(null) { saved = it }
        assertEquals(false, chats.isNew(old))
        chats.start(listOf(old, job))
        assertEquals(listOf(false, false), listOf(old, job).map(chats::isNew))
        val done = job.copy(status = "done", updated = 120)
        assertEquals(true, chats.isNew(done))
        assertEquals(false, chats.isNew(done.copy(status = "cancelled")))
        chats.mark(done, listOf(old, done))
        val again = ReadChats(saved) {}
        assertEquals(false, again.isNew(done))
        assertEquals(true, again.isNew(done.copy(updated = 130)))
        assertEquals(true, again.isNew(topic("other", "failed", 110)))
    }

    @Test
    fun theCodeOfAPhoneIsTheOneSilentComputes() {
        // The first 60 bits of the SHA-256 in base32, as in devices.py of agent-runner.
        assertEquals("XJ4B-NP4P-AHH6", deviceCode("abc".encodeToByteArray()))
        assertEquals("LDJJ-IWNS-CMFC", deviceCode(ByteArray(91) { it.toByte() }))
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
