package com.vidget.app.widget

import androidx.compose.ui.graphics.Color
import com.vidget.app.model.WidgetData

enum class WeekIndicatorType {
  NONE,
  WHITE,
  GREY,
}

internal object WeekIndicatorUtils {
  val WhiteWeekColor = Color(0xFFFFFFFF)
  val WhiteWeekRingColor = Color(0x550F172A)
  val GreyWeekColor = Color(0xFF64748B)
  val GreyWeekRingColor = Color(0x80FFFFFF)

  private val weekEmojiRegex = Regex("[⚪🔘⚫]")

  fun resolveWeekType(data: WidgetData): WeekIndicatorType {
    parseExplicitWeekType(data.weekType)?.let { return it }
    val combined = "${data.badge} ${data.title} ${data.subtitle} ${data.text}"
    return when {
      combined.contains("⚪") -> WeekIndicatorType.WHITE
      combined.contains("🔘") || combined.contains("⚫") -> WeekIndicatorType.GREY
      else -> WeekIndicatorType.NONE
    }
  }

  fun parseExplicitWeekType(raw: String?): WeekIndicatorType? {
    val normalized = raw?.trim()?.lowercase().orEmpty()
    return when (normalized) {
      "white", "белая", "even", "чётная", "четная" -> WeekIndicatorType.WHITE
      "grey", "gray", "серая", "dark", "тёмная", "темная", "odd", "нечётная", "нечетная" ->
        WeekIndicatorType.GREY
      else -> null
    }
  }

  fun stripWeekEmojis(raw: String): String =
    raw.replace(weekEmojiRegex, "").replace(Regex("\\s{2,}"), " ").trim()
}
