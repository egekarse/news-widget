package com.ege.newswidget

import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class ReleaseDownloadTest {
    private val release = Updates.Release(
        1, "https://example.org/Kesit.apk", 3L,
        "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
    )

    @Test fun completeFile() {
        val output = ByteArrayOutputStream()
        val progress = mutableListOf<Int>()
        copyRelease("abc".byteInputStream(), output, release) { progress.add(it) }
        assertEquals("abc", output.toString("UTF-8"))
        assertEquals(100, progress.last())
    }

    @Test fun incompleteOrWrongSizeFile() {
        for (text in listOf("", "ab", "abcd")) {
            assertThrows(IllegalStateException::class.java) {
                copyRelease(text.byteInputStream(), ByteArrayOutputStream(), release) {}
            }
        }
    }

    @Test fun wrongDigest() {
        assertThrows(IllegalStateException::class.java) {
            copyRelease("xyz".byteInputStream(), ByteArrayOutputStream(), release) {}
        }
    }
}
