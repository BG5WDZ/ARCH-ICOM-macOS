// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import java.io.File
import java.util.concurrent.TimeUnit

internal interface FileClipboard {
    fun setFiles(files: List<File>)
}

internal data class ClipboardCommandResult(val exitCode: Int, val stderr: String = "")

internal fun interface ClipboardCommandRunner {
    fun run(command: List<String>): ClipboardCommandResult
}

/**
 * macOS Finder only pastes files from native file-URL pasteboard types. AWT maps Java's file-list flavor
 * to text/uri-list here, which Finder ignores, so write the file through StandardAdditions instead.
 */
internal class OsascriptFileClipboard(private val runner: ClipboardCommandRunner) : FileClipboard {
    override fun setFiles(files: List<File>) {
        val file = files.singleOrNull() ?: error("一次只能复制一个语音文件")
        val result = runner.run(macClipboardCommand(file.absoluteFile))
        check(result.exitCode == 0) { result.stderr.trim().ifBlank { "写入 macOS 剪贴板失败" } }
    }
}

internal fun macClipboardCommand(file: File): List<String> = listOf(
    "/usr/bin/osascript",
    "-e", "on run argv",
    "-e", "set the clipboard to (POSIX file (item 1 of argv))",
    "-e", "end run",
    file.absolutePath,
)

internal object SystemFileClipboard : FileClipboard {
    private val delegate = OsascriptFileClipboard(ClipboardCommandRunner(::runMacClipboardCommand))

    override fun setFiles(files: List<File>) = delegate.setFiles(files)
}

private fun runMacClipboardCommand(command: List<String>): ClipboardCommandResult {
    val process = ProcessBuilder(command).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    if (!process.waitFor(5, TimeUnit.SECONDS)) {
        process.destroyForcibly()
        return ClipboardCommandResult(exitCode = -1, stderr = "写入 macOS 剪贴板超时")
    }
    val stderr = process.errorStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
    return ClipboardCommandResult(process.exitValue(), stderr)
}

internal fun copyAudioFileToClipboard(file: File, clipboard: FileClipboard = SystemFileClipboard): Result<File> {
    if (!file.isFile) return Result.failure(IllegalStateException("语音文件不存在：${file.name}"))
    return runCatching {
        clipboard.setFiles(listOf(file))
        file
    }
}
