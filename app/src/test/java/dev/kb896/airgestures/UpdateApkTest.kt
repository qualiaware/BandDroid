package dev.kb896.airgestures

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateApkTest {
    @Test
    fun versionedNameIsPicked() {
        assertEquals("u1", UpdateCheck.pickApk(listOf("BandDroid-0.11.1.apk" to "u1")))
    }

    @Test
    fun unsignedAndNonApkAreSkipped() {
        assertEquals(
            "u3",
            UpdateCheck.pickApk(listOf("notes.txt" to "u1", "banddroid-unsigned.apk" to "u2", "BandDroid-0.11.1.apk" to "u3")),
        )
    }

    @Test
    fun appNamedApkIsPreferred() {
        assertEquals("u2", UpdateCheck.pickApk(listOf("other.apk" to "u1", "banddroid.apk" to "u2")))
    }

    @Test
    fun noApkIsNull() {
        assertNull(UpdateCheck.pickApk(listOf("notes.txt" to "u1")))
    }
}
