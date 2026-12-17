// SPDX-License-Identifier: GPL-3.0-only
// Desktop image helpers replacing the Android BitmapFactory / MediaStore / Intent parts of SSTV and WEFAX.
package uk.hamdigital.ui

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.Image
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter

/** Convert the desktop Bitmap compatibility object into a Compose/Skia bitmap. */
internal fun Bitmap.toImageBitmap(): ImageBitmap {
    val out = ByteArrayOutputStream()
    ImageIO.write(toBufferedImage(), "png", out)
    return Image.makeFromEncoded(out.toByteArray()).toComposeImageBitmap()
}

internal fun BufferedImage.toImageBitmap(): ImageBitmap {
    val out = ByteArrayOutputStream()
    ImageIO.write(this, "png", out)
    return Image.makeFromEncoded(out.toByteArray()).toComposeImageBitmap()
}

internal fun loadDesktopBitmap(file: File, maxSide: Int? = null): Bitmap? = runCatching {
    val raw = ImageIO.read(file) ?: return null
    val scale = if (maxSide != null && maxSide > 0) minOf(1.0, maxSide.toDouble() / maxOf(raw.width, raw.height)) else 1.0
    val w = maxOf(1, Math.round(raw.width * scale).toInt())
    val h = maxOf(1, Math.round(raw.height * scale).toInt())
    val scaled = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
    val g: Graphics2D = scaled.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.drawImage(raw, 0, 0, w, h, null)
    g.dispose()
    Bitmap.fromBufferedImage(scaled)
}.getOrNull()

internal fun saveDesktopPng(bitmap: Bitmap, file: File): Boolean = runCatching {
    file.parentFile?.mkdirs()
    ImageIO.write(bitmap.toBufferedImage(), "png", file)
}.getOrDefault(false)

internal fun chooseImageFile(): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "选择图片"
        fileFilter = FileNameExtensionFilter("图片 (*.png, *.jpg, *.jpeg, *.bmp)", "png", "jpg", "jpeg", "bmp")
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
}

internal fun chooseSaveImageFile(defaultName: String): File? {
    val chooser = JFileChooser().apply {
        dialogTitle = "保存图片"
        selectedFile = File(defaultName)
        fileFilter = FileNameExtensionFilter("PNG 图片 (*.png)", "png")
    }
    if (chooser.showSaveDialog(null) != JFileChooser.APPROVE_OPTION) return null
    val selected = chooser.selectedFile
    return if (selected.name.contains('.')) selected else File(selected.parentFile, selected.name + ".png")
}
