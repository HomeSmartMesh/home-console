package io.github.homesmartmesh.homeconsole

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppUpdateTest {
    private val apk = "abc".encodeToByteArray()
    private val release = AppRelease(48, "0.18.0", "HomeApp-48.apk", 3,
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")

    private fun copy(data: String) = ByteArrayOutputStream().also {
        copyChecked(it, release) { offset, read -> read(data.encodeToByteArray().drop(offset.toInt()).toByteArray().inputStream()) }
    }.toByteArray()

    /** Gives one byte and then loses the connection. */
    private class Dropping(private val byte: Int) : InputStream() {
        private var given = false
        override fun read() = throw IOException("lost")
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (given) throw IOException("lost")
            given = true
            buffer[offset] = byte.toByte()
            return 1
        }
    }

    @Test
    fun copiesTheAnnouncedFile() = assertArrayEquals(apk, copy("abc"))

    @Test
    fun refusesAnotherSizeOrContent() {
        assertThrows(IOException::class.java) { copy("ab") }
        assertThrows(WrongDownload::class.java) { copy("abcd") }
        assertThrows(WrongDownload::class.java) { copy("abd") }
    }

    @Test
    fun continuesWhereAConnectionDropped() {
        val offsets = mutableListOf<Long>()
        val output = ByteArrayOutputStream()
        copyChecked(output, release, tries = 2) { offset, read ->
            offsets += offset
            read(Dropping(apk[offset.toInt()].toInt()))
        }
        assertArrayEquals(apk, output.toByteArray())
        assertEquals(listOf(0L, 1L, 2L), offsets)
    }

    @Test
    fun givesUpWithoutNewBytes() {
        var attempts = 0
        assertThrows(IOException::class.java) {
            copyChecked(ByteArrayOutputStream(), release, tries = 3) { _, _ -> attempts++; throw IOException("lost") }
        }
        assertEquals(3, attempts)
    }
}
