// SPDX-License-Identifier: GPL-3.0-only
// ARCH-ICOM macOS port (modified from ARCH-ICOM by BG2GA, 2026-12); see LICENSE and NOTICE.md.
package uk.hamdigital.engine

import uk.hamdigital.core.AppEnv
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/** Loads the arm64 native decoder dylibs from an explicit directory or from bundled JAR resources. */
internal object NativeLib {
    private val loaded = ConcurrentHashMap.newKeySet<String>()

    @Synchronized
    fun load(name: String) {
        if (name in loaded) return
        val mapped = System.mapLibraryName(name) // libhamdigital.dylib / libhamrade.dylib
        val explicit = System.getenv("ARCH_ICOM_NATIVE_DIR")?.takeIf { it.isNotBlank() }
            ?: System.getProperty("arch.icom.native.dir")?.takeIf { it.isNotBlank() }
        val direct = explicit?.let { File(it, mapped) }?.takeIf { it.isFile }
        val lib = direct ?: extractBundled(mapped)
        System.load(lib.absolutePath)
        loaded.add(name)
    }

    private fun extractBundled(mapped: String): File {
        val resource = "/native/macos-arm64/$mapped"
        val loader = NativeLib::class.java.classLoader
        val input = NativeLib::class.java.getResourceAsStream(resource)
            ?: loader?.getResourceAsStream("native/macos-arm64/$mapped")
            ?: error("Bundled native library $mapped is missing (resource $resource)")
        val dir = File(AppEnv.cacheDir, "native/macos-arm64").apply { mkdirs() }
        val target = File(dir, mapped)
        val stamp = File(dir, "$mapped.stamp")
        val fingerprint = input.use { it.readBytes() }
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(fingerprint).joinToString("") { "%02x".format(it) }
        if (!target.isFile || target.length().toInt() != fingerprint.size || stamp.takeIf { it.isFile }?.readText() != digest) {
            val tmp = File(dir, "$mapped.tmp")
            FileOutputStream(tmp).use { it.write(fingerprint) }
            tmp.setExecutable(true, false)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
                target.setExecutable(true, false)
            }
            stamp.writeText(digest)
        }
        return target
    }
}
