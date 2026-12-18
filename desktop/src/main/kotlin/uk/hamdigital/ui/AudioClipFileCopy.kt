// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File

internal interface FileClipboard {
    fun setFiles(files: List<File>)
}

internal object SystemFileClipboard : FileClipboard {
    override fun setFiles(files: List<File>) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(FileListTransferable(files), null)
    }
}

/** A Java file-list transferable; macOS AWT maps it to a Finder-pasteable file on the pasteboard. */
internal class FileListTransferable(files: List<File>) : Transferable {
    private val files = files.toList()

    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(DataFlavor.javaFileListFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor == DataFlavor.javaFileListFlavor

    override fun getTransferData(flavor: DataFlavor): Any {
        if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
        return files
    }
}

internal fun copyAudioFileToClipboard(file: File, clipboard: FileClipboard = SystemFileClipboard): Result<File> {
    if (!file.isFile) return Result.failure(IllegalStateException("语音文件不存在：${file.name}"))
    return runCatching {
        clipboard.setFiles(listOf(file))
        file
    }
}
