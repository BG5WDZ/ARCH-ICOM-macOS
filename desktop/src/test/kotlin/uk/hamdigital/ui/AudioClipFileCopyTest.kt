// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AudioClipFileCopyTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("archicom-clipboard").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun existingRecordingIsPublishedToClipboardAsSingleFile() {
        val recording = File(dir, "clip_123.wav").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val clipboard = RecordingClipboard()

        val result = copyAudioFileToClipboard(recording, clipboard)

        assertTrue(result.isSuccess)
        assertEquals(listOf(recording), clipboard.captured)
    }

    @Test
    fun missingFileOrDirectoryDoesNotReplaceClipboard() {
        val clipboard = RecordingClipboard()

        assertTrue(copyAudioFileToClipboard(File(dir, "missing.wav"), clipboard).isFailure)
        assertTrue(copyAudioFileToClipboard(dir, clipboard).isFailure)
        assertNull(clipboard.captured)
    }

    @Test
    fun nativeClipboardPublishesRecordingAsFinderFileUrl() {
        val recording = File(dir, "clip.wav").apply { writeBytes(byteArrayOf(7)) }
        var command: List<String>? = null
        val clipboard = OsascriptFileClipboard {
            command = it
            ClipboardCommandResult(exitCode = 0)
        }

        val result = copyAudioFileToClipboard(recording, clipboard)

        assertTrue(result.isSuccess)
        val args = checkNotNull(command)
        assertEquals("/usr/bin/osascript", args.first())
        assertTrue(args.contains("set the clipboard to (POSIX file (item 1 of argv))"))
        assertEquals(recording.absolutePath, args.last())
    }

    @Test
    fun nativeClipboardFailureIsReportedToCaller() {
        val recording = File(dir, "clip.wav").apply { writeBytes(byteArrayOf(7)) }
        val clipboard = OsascriptFileClipboard { ClipboardCommandResult(exitCode = 1, stderr = "not permitted") }

        val result = copyAudioFileToClipboard(recording, clipboard)

        assertTrue(result.isFailure)
        assertEquals("not permitted", result.exceptionOrNull()?.message)
    }

    private class RecordingClipboard : FileClipboard {
        var captured: List<File>? = null
        override fun setFiles(files: List<File>) {
            captured = files
        }
    }
}
