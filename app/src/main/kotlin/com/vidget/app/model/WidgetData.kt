package com.vidget.app.model

import kotlinx.serialization.Serializable

@Serializable
data class WidgetScheduleItem(
  val title: String = "",
  val subtitle: String = "",
  val time: String = "",
  val accentColor: String? = null,
)

@Serializable
data class WidgetData(
  val title: String = "",
  val text: String = "",
  val backgroundColor: String = DEFAULT_BACKGROUND_COLOR,
  val backgroundGradient: List<String> = emptyList(),
  val textColor: String? = null,
  val secondaryTextColor: String? = null,
  val accentColor: String? = null,
  val badge: String = "",
  val timer: String = "",
  val subtitle: String = "",
  val weekType: String? = null,
  val nextTitle: String = DEFAULT_NEXT_TITLE,
  val nextItems: List<WidgetScheduleItem> = emptyList(),
  val footer: String = "",
) {
  companion object {
    const val DEFAULT_BACKGROUND_COLOR = "#1E293B"
    const val DEFAULT_NEXT_TITLE = "ДАЛЬШЕ"
  }
}
