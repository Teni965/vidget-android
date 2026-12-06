package com.vidget.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.view.WindowManager
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

internal object WidgetBitmapUtils {
  private const val BG_IMAGE_DIR = "widget_bg"
  private const val BG_IMAGE_MAX_DIM_PX = 720
  private const val BG_IMAGE_JPEG_QUALITY = 88

  fun calculateWidgetMemoryCapBytes(context: Context): Long {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val bounds = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
      if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
        return 6L * bounds.width().toLong() * bounds.height().toLong()
      }
    }
    val dm = context.resources.displayMetrics
    return 6L * dm.widthPixels.toLong() * dm.heightPixels.toLong()
  }

  fun decodeDownsampledWidgetBitmap(
    context: Context,
    sourceFile: File,
    distinctImageCount: Int = 1,
    maxWidthDp: Int = 340,
    maxHeightDp: Int = 340,
    config: Bitmap.Config = Bitmap.Config.RGB_565,
  ): Bitmap? {
    if (!sourceFile.exists()) return null
    val density = context.resources.displayMetrics.density
    val targetWidthPx = max(1, (maxWidthDp * density).toInt())
    val targetHeightPx = max(1, (maxHeightDp * density).toInt())
    val requestedBytesPerPixel =
      when (config) {
        Bitmap.Config.ALPHA_8 -> 1L
        Bitmap.Config.RGB_565 -> 2L
        else -> 4L
      }
    val perImageCapBytes = calculateWidgetMemoryCapBytes(context) / max(1, distinctImageCount)
    val bounds =
      BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        inPreferredConfig = config
      }
    BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    val bytesPerPixel =
      if (bounds.outConfig != null && bounds.outConfig != config) {
        4L
      } else {
        requestedBytesPerPixel
      }
    var sampleSize = 1
    while (
      (bounds.outWidth / (sampleSize * 2) >= targetWidthPx &&
        bounds.outHeight / (sampleSize * 2) >= targetHeightPx) ||
        (bounds.outWidth / sampleSize > targetWidthPx * 2) ||
        (bounds.outHeight / sampleSize > targetHeightPx * 2)
    ) {
      sampleSize *= 2
    }
    while (
      (max(1, bounds.outWidth / sampleSize).toLong() *
        max(1, bounds.outHeight / sampleSize).toLong() *
        bytesPerPixel) > perImageCapBytes
    ) {
      sampleSize *= 2
    }
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = config
      }
    return BitmapFactory.decodeFile(sourceFile.absolutePath, opts)
  }

  fun saveGalleryImageToLocalStorage(
    context: Context,
    uriString: String,
  ): String? {
    val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
    val resolver = context.contentResolver

    val bounds =
      BitmapFactory.Options().apply {
        inJustDecodeBounds = true
      }
    resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    } ?: return null

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (
      bounds.outWidth / (sampleSize * 2) >= BG_IMAGE_MAX_DIM_PX ||
        bounds.outHeight / (sampleSize * 2) >= BG_IMAGE_MAX_DIM_PX
    ) {
      sampleSize *= 2
    }

    val decodeOpts =
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
      }
    val bitmap =
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOpts)
      } ?: return null

    val dir = File(context.filesDir, BG_IMAGE_DIR).apply { mkdirs() }
    val outFile = File(dir, "widget_bg_${System.currentTimeMillis()}.jpg")
    dir.listFiles()?.forEach { existing ->
      if (existing.absolutePath != outFile.absolutePath) {
        existing.delete()
      }
    }

    return try {
      FileOutputStream(outFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, BG_IMAGE_JPEG_QUALITY, out)
      }
      outFile.absolutePath
    } finally {
      bitmap.recycle()
    }
  }

  fun deleteLocalBackgroundImage(path: String?) {
    if (path.isNullOrBlank()) return
    runCatching { File(path).delete() }
  }
}
