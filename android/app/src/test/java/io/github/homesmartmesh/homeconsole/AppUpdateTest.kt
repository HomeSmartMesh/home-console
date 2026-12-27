package io.github.homesmartmesh.homeconsole

import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AppUpdateTest {
    private val apk = "abc".encodeToByteArray()
    private val release = AppRelease(48, "0.18.0", "HomeApp-48.apk", 3,
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")

    private fun copy(data: ByteArray, wanted: AppRelease = release) =
        ByteArrayOutputStream().also { copyChecked(data.inputStream(), it, wanted) {} }.toByteArray()

    @Test
    fun copiesTheAnnouncedFile() = assertArrayEquals(apk, copy(apk))

    @Test
    fun refusesAnotherSizeOrContent() {
        assertThrows(IOException::class.java) { copy("ab".encodeToByteArray()) }
        assertThrows(IOException::class.java) { copy("abcd".encodeToByteArray()) }
        assertThrows(IOException::class.java) { copy("abd".encodeToByteArray()) }
    }
}
