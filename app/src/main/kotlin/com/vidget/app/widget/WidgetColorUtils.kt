package com.vidget.app.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData

internal object WidgetColorUtils {
  val DefaultLightBackground = Color(0xFFFFFFFF)
  val DefaultDarkBackground = Color(0xFF1E293B)
  val DefaultEmptyBackground = Color(0xFFF3F4F8)
  val DefaultAccentColor = Color(0xFF38BDF8)
  val DarkContentColor = Color(0xFF1C1B1F)
  val SecondaryDarkContentColor = Color(0xFF49454F)
  val LightContentColor = Color(0xFFFFFFFF)
  val SecondaryLightContentColor = Color(0xFFDADAE3)
  val PhotoScrimColor = Color(0x660B1120)

  fun parseHexColorOrNull(raw: String?): Color? {
    val trimmed = raw?.trim().orEmpty()
    if (!trimmed.startsWith("#")) return null
    val hex = trimmed.substring(1)
    return when (hex.length) {
      3 -> {
        val r = hex[0].digitToIntOrNull(16) ?: return null
        val g = hex[1].digitToIntOrNull(16) ?: return null
        val b = hex[2].digitToIntOrNull(16) ?: return null
        Color(red = r * 17, green = g * 17, blue = b * 17)
      }
      6 -> {
        val rgb = hex.toLongOrNull(16) ?: return null
        Color((0xFF000000L or rgb).toInt())
      }
      8 -> {
        val argb = hex.toLongOrNull(16) ?: return null
        Color(argb.toInt())
      }
      else -> null
    }
  }

  fun normalizeHexOrNull(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val withHash = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
    return if (parseHexColorOrNull(withHash) != null) withHash.uppercase() else null
  }

  fun resolveBackgroundColor(raw: String?, fallback: Color = DefaultLightBackground): Color =
    parseHexColorOrNull(raw) ?: fallback

  fun resolveGradientColors(
    gradient: List<String>,
    fallbackBackground: String?,
    defaultColor: Color = DefaultDarkBackground,
  ): List<Color> {
    val parsedGradient = gradient.mapNotNull(::parseHexColorOrNull)
    if (parsedGradient.size >= 2) {
      return parsedGradient
    }
    val base = parsedGradient.firstOrNull() ?: resolveBackgroundColor(fallbackBackground, defaultColor)
    return deriveGradientColors(base)
  }

  fun deriveGradientColors(baseColor: Color): List<Color> {
    val isDark = baseColor.luminance() < 0.45f
    val endColor =
      if (isDark) {
        Color(
          red = (baseColor.red * 0.72f).coerceIn(0f, 1f),
          green = (baseColor.green * 0.76f).coerceIn(0f, 1f),
          blue = (baseColor.blue * 0.88f + 0.04f).coerceIn(0f, 1f),
          alpha = baseColor.alpha,
        )
      } else {
        Color(
          red = (baseColor.red * 0.92f).coerceIn(0f, 1f),
          green = (baseColor.green * 0.93f).coerceIn(0f, 1f),
          blue = (baseColor.blue * 0.96f).coerceIn(0f, 1f),
          alpha = baseColor.alpha,
        )
      }
    return listOf(baseColor, endColor)
  }

  fun resolvePrimaryTextColor(
    explicitHex: String?,
    backgroundColors: List<Color>,
  ): Color {
    parseHexColorOrNull(explicitHex)?.let { return it }
    val averageLuminance =
      if (backgroundColors.isEmpty()) 0f else backgroundColors.map { it.luminance() }.average().toFloat()
    return if (averageLuminance < 0.45f) LightContentColor else DarkContentColor
  }

  fun resolveSecondaryTextColor(
    explicitHex: String?,
    backgroundColors: List<Color>,
  ): Color {
    parseHexColorOrNull(explicitHex)?.let { return it }
    val averageLuminance =
      if (backgroundColors.isEmpty()) 0f else backgroundColors.map { it.luminance() }.average().toFloat()
    return if (averageLuminance < 0.45f) SecondaryLightContentColor else SecondaryDarkContentColor
  }

  fun resolveAccentColor(
    explicitHex: String?,
    backgroundColors: List<Color>,
  ): Color {
    parseHexColorOrNull(explicitHex)?.let { return it }
    val averageLuminance =
      if (backgroundColors.isEmpty()) 0f else backgroundColors.map { it.luminance() }.average().toFloat()
    return if (averageLuminance < 0.45f) DefaultAccentColor else Color(0xFF0284C7)
  }

  fun resolveColorsForData(
    data: WidgetData,
    customization: WidgetCustomization = WidgetCustomization(),
  ): ResolvedWidgetColors {
    val customBgColor = parseHexColorOrNull(customization.backgroundColorHex)
    val gradient =
      if (customBgColor != null) {
        deriveGradientColors(customBgColor)
      } else {
        resolveGradientColors(data.backgroundGradient, data.backgroundColor)
      }

    val hasCustomPhoto = !customization.backgroundImagePath.isNullOrBlank()
    val customTextColor = parseHexColorOrNull(customization.textColorHex)
    val primaryText =
      when {
        customTextColor != null -> customTextColor
        hasCustomPhoto -> LightContentColor
        else -> resolvePrimaryTextColor(data.textColor, gradient)
      }
    val secondaryText =
      when {
        customTextColor != null -> customTextColor.copy(alpha = 0.78f)
        hasCustomPhoto -> SecondaryLightContentColor
        else -> resolveSecondaryTextColor(data.secondaryTextColor, gradient)
      }
    val accent =
      if (hasCustomPhoto && customTextColor == null) {
        DefaultAccentColor
      } else {
        resolveAccentColor(data.accentColor, gradient)
      }

    return ResolvedWidgetColors(
      gradientColors = gradient,
      primaryText = primaryText,
      secondaryText = secondaryText,
      accent = accent,
    )
  }

  fun contentColorFor(backgroundColor: Color): Color =
    if (backgroundColor.luminance() < 0.45f) LightContentColor else DarkContentColor

  fun secondaryContentColorFor(backgroundColor: Color): Color =
    if (backgroundColor.luminance() < 0.45f) SecondaryLightContentColor else SecondaryDarkContentColor
}

internal data class ResolvedWidgetColors(
  val gradientColors: List<Color>,
  val primaryText: Color,
  val secondaryText: Color,
  val accent: Color,
)
