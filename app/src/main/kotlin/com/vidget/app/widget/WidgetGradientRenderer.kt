package com.vidget.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

internal object WidgetGradientRenderer {
  private const val GRADIENT_BITMAP_SIZE_PX = 96

  fun createDiagonalGradientBitmap(colors: List<Color>): Bitmap {
    val safeColors =
      when {
        colors.isEmpty() ->
          intArrayOf(
            WidgetColorUtils.DefaultDarkBackground.toArgb(),
            WidgetColorUtils.DefaultDarkBackground.toArgb(),
          )
        colors.size == 1 -> intArrayOf(colors[0].toArgb(), colors[0].toArgb())
        else -> colors.map { it.toArgb() }.toIntArray()
      }

    val bitmap =
      Bitmap.createBitmap(
        GRADIENT_BITMAP_SIZE_PX,
        GRADIENT_BITMAP_SIZE_PX,
        Bitmap.Config.RGB_565,
      )
    val canvas = Canvas(bitmap)
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            0f,
            GRADIENT_BITMAP_SIZE_PX.toFloat(),
            GRADIENT_BITMAP_SIZE_PX.toFloat(),
            safeColors,
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(
      0f,
      0f,
      GRADIENT_BITMAP_SIZE_PX.toFloat(),
      GRADIENT_BITMAP_SIZE_PX.toFloat(),
      paint,
    )
    return bitmap
  }
}
