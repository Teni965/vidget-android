package com.vidget.app.widget

import androidx.compose.ui.graphics.Color
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WidgetColorUtilsTest {

  @Test
  fun parseHexColorOrNull_parsesShortFullAndArgbHex() {
    assertEquals(Color(0xFF112233), WidgetColorUtils.parseHexColorOrNull("#123"))
    assertEquals(Color(0xFF1E1E2E), WidgetColorUtils.parseHexColorOrNull("#1E1E2E"))
    assertEquals(Color(0x80FF0000), WidgetColorUtils.parseHexColorOrNull("#80FF0000"))
  }

  @Test
  fun parseHexColorOrNull_invalidInput_returnsNullAndResolveFallsBack() {
    assertNull(WidgetColorUtils.parseHexColorOrNull("blue"))
    assertNull(WidgetColorUtils.parseHexColorOrNull("#12345"))
    assertNull(WidgetColorUtils.parseHexColorOrNull(null))

    assertEquals(
      WidgetColorUtils.DefaultLightBackground,
      WidgetColorUtils.resolveBackgroundColor("not-a-color"),
    )
  }

  @Test
  fun normalizeHexOrNull_normalizesValidHexWithOrWithoutHash() {
    assertEquals("#0F172A", WidgetColorUtils.normalizeHexOrNull("0f172a"))
    assertEquals("#ABC", WidgetColorUtils.normalizeHexOrNull(" #abc "))
    assertNull(WidgetColorUtils.normalizeHexOrNull(""))
    assertNull(WidgetColorUtils.normalizeHexOrNull("#12345"))
  }

  @Test
  fun contentColorFor_selectsContrastingTextColor() {
    assertEquals(
      WidgetColorUtils.LightContentColor,
      WidgetColorUtils.contentColorFor(Color(0xFF1E1E2E)),
    )
    assertEquals(
      WidgetColorUtils.DarkContentColor,
      WidgetColorUtils.contentColorFor(Color(0xFFFFFFFF)),
    )
  }

  @Test
  fun resolveColorsForData_usesExplicitGradientAndCustomTextColors() {
    val resolved =
      WidgetColorUtils.resolveColorsForData(
        WidgetData(
          backgroundColor = "#000000",
          backgroundGradient = listOf("#0F172A", "#1E3A5F"),
          textColor = "#F8FAFC",
          secondaryTextColor = "#94A3B8",
          accentColor = "#38BDF8",
        )
      )

    assertEquals(listOf(Color(0xFF0F172A), Color(0xFF1E3A5F)), resolved.gradientColors)
    assertEquals(Color(0xFFF8FAFC), resolved.primaryText)
    assertEquals(Color(0xFF94A3B8), resolved.secondaryText)
    assertEquals(Color(0xFF38BDF8), resolved.accent)
  }

  @Test
  fun resolveColorsForData_appliesCustomizationOverridesAndPhotoLightText() {
    val data =
      WidgetData(
        backgroundColor = "#FFFFFF",
        backgroundGradient = listOf("#FFFFFF", "#E2E8F0"),
        textColor = "#1E293B",
      )

    val customColorResolved =
      WidgetColorUtils.resolveColorsForData(
        data = data,
        customization =
          WidgetCustomization(
            backgroundColorHex = "#064E3B",
            textColorHex = "#FDE047",
          ),
      )
    assertEquals(Color(0xFF064E3B), customColorResolved.gradientColors.first())
    assertEquals(Color(0xFFFDE047), customColorResolved.primaryText)

    val customPhotoResolved =
      WidgetColorUtils.resolveColorsForData(
        data = data,
        customization = WidgetCustomization(backgroundImagePath = "/tmp/photo.jpg"),
      )
    assertEquals(WidgetColorUtils.LightContentColor, customPhotoResolved.primaryText)
    assertEquals(WidgetColorUtils.SecondaryLightContentColor, customPhotoResolved.secondaryText)
  }

  @Test
  fun resolveGradientColors_withoutGradient_derivesTwoStopGradientFromBackground() {
    val colors =
      WidgetColorUtils.resolveGradientColors(
        gradient = emptyList(),
        fallbackBackground = "#1E293B",
      )

    assertEquals(2, colors.size)
    assertEquals(Color(0xFF1E293B), colors.first())
  }
}
