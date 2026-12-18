// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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
    fun transferableAdvertisesOnlyJavaFileListFlavor() {
        val recording = File(dir, "clip.wav").apply { writeBytes(byteArrayOf(7)) }
        val transferable = FileListTransferable(listOf(recording))

        assertTrue(transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
        assertFalse(transferable.isDataFlavorSupported(DataFlavor.stringFlavor))
        assertEquals(listOf(recording), transferable.getTransferData(DataFlavor.javaFileListFlavor))
        assertThrows(UnsupportedFlavorException::class.java) {
            transferable.getTransferData(DataFlavor.stringFlavor)
        }
    }

    private class RecordingClipboard : FileClipboard {
        var captured: List<File>? = null
        override fun setFiles(files: List<File>) {
            captured = files
        }
    }
}
