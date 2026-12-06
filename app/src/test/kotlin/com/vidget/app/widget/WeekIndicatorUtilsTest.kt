package com.vidget.app.widget

import com.vidget.app.model.WidgetData
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekIndicatorUtilsTest {

  @Test
  fun resolveWeekType_prefersExplicitWeekType() {
    assertEquals(
      WeekIndicatorType.WHITE,
      WeekIndicatorUtils.resolveWeekType(WidgetData(weekType = "white", badge = "🔘 СЕЙЧАС")),
    )
    assertEquals(
      WeekIndicatorType.GREY,
      WeekIndicatorUtils.resolveWeekType(WidgetData(weekType = "серая", badge = "⚪ СЕЙЧАС")),
    )
    assertEquals(
      WeekIndicatorType.WHITE,
      WeekIndicatorUtils.resolveWeekType(WidgetData(weekType = "Белая")),
    )
    assertEquals(
      WeekIndicatorType.GREY,
      WeekIndicatorUtils.resolveWeekType(WidgetData(weekType = "gray")),
    )
  }

  @Test
  fun resolveWeekType_fallsBackToEmojisOrNone() {
    assertEquals(
      WeekIndicatorType.WHITE,
      WeekIndicatorUtils.resolveWeekType(WidgetData(badge = "⚪ БЕЛАЯ НЕДЕЛЯ")),
    )
    assertEquals(
      WeekIndicatorType.GREY,
      WeekIndicatorUtils.resolveWeekType(WidgetData(badge = "🔘 СЕРАЯ НЕДЕЛЯ")),
    )
    assertEquals(
      WeekIndicatorType.GREY,
      WeekIndicatorUtils.resolveWeekType(WidgetData(title = "⚫ Неделя 1")),
    )
    assertEquals(
      WeekIndicatorType.NONE,
      WeekIndicatorUtils.resolveWeekType(WidgetData(badge = "СЕЙЧАС", title = "Алгоритмы")),
    )
  }

  @Test
  fun stripWeekEmojis_removesEmojisAndExtraWhitespace() {
    assertEquals(
      "БЕЛАЯ НЕДЕЛЯ • 12:30",
      WeekIndicatorUtils.stripWeekEmojis("⚪  БЕЛАЯ НЕДЕЛЯ • 12:30"),
    )
    assertEquals(
      "СЕРАЯ НЕДЕЛЯ",
      WeekIndicatorUtils.stripWeekEmojis("🔘 СЕРАЯ НЕДЕЛЯ ⚫"),
    )
  }
}
