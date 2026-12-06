package com.vidget.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.vidget.app.MainActivity
import com.vidget.app.R
import com.vidget.app.data.WidgetPreferencesRepository
import com.vidget.app.data.WidgetUiState
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import com.vidget.app.model.WidgetScheduleItem
import java.io.File

class JsGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = JsGlanceWidget()
}

class JsGlanceWidget : GlanceAppWidget() {

  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val repository = WidgetPreferencesRepository(context)
    val initialState = repository.getWidgetState()

    var cachedGradientKey: List<Color>? = null
    var cachedGradientBitmap: Bitmap? = null
    var cachedPhotoPath: String? = null
    var cachedPhotoBitmap: Bitmap? = null

    fun gradientBitmapFor(colors: List<Color>): Bitmap {
      val existing = cachedGradientBitmap
      if (existing != null && cachedGradientKey == colors) {
        return existing
      }
      return WidgetGradientRenderer.createDiagonalGradientBitmap(colors).also {
        cachedGradientKey = colors
        cachedGradientBitmap = it
      }
    }

    fun backgroundPhotoFor(customization: WidgetCustomization): Bitmap? {
      val path = customization.backgroundImagePath
      if (path.isNullOrBlank()) {
        cachedPhotoPath = null
        cachedPhotoBitmap = null
        return null
      }
      if (path == cachedPhotoPath && cachedPhotoBitmap != null) {
        return cachedPhotoBitmap
      }
      val decoded =
        WidgetBitmapUtils.decodeDownsampledWidgetBitmap(
          context = context,
          sourceFile = File(path),
          distinctImageCount = 1,
          maxWidthDp = 340,
          maxHeightDp = 340,
          config = Bitmap.Config.RGB_565,
        )
      cachedPhotoPath = path
      cachedPhotoBitmap = decoded
      return decoded
    }

    provideContent {
      val widgetState by repository.widgetState.collectAsState(initial = initialState)
      val widgetSize = LocalSize.current

      GlanceTheme {
        JsWidgetContent(
          context = context,
          state = widgetState,
          widgetSize = widgetSize,
          gradientProvider = ::gradientBitmapFor,
          photoProvider = ::backgroundPhotoFor,
        )
      }
    }
  }

  override fun onCompositionError(
    context: Context,
    glanceId: GlanceId,
    appWidgetId: Int,
    throwable: Throwable,
  ) {
    val fallback =
      RemoteViews(context.packageName, android.R.layout.simple_list_item_1).apply {
        setTextViewText(android.R.id.text1, context.getString(R.string.widget_error_title))
      }
    AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
  }
}

@Composable
private fun JsWidgetContent(
  context: Context,
  state: WidgetUiState,
  widgetSize: DpSize,
  gradientProvider: (List<Color>) -> Bitmap,
  photoProvider: (WidgetCustomization) -> Bitmap?,
) {
  val customPhotoBitmap = photoProvider(state.customization)

  when (state) {
    is WidgetUiState.Empty -> {
      val colors = WidgetColorUtils.resolveColorsForData(WidgetData(), state.customization)
      ScriptableFallbackCard(
        backgroundBitmap = customPhotoBitmap ?: gradientProvider(colors.gradientColors),
        hasPhotoOverlay = customPhotoBitmap != null,
        badge = "",
        title = context.getString(R.string.widget_empty_title),
        body = context.getString(R.string.widget_empty_subtitle),
        primaryColor = colors.primaryText,
        secondaryColor = colors.secondaryText,
        accentColor = colors.accent,
        showRefresh = false,
      )
    }
    is WidgetUiState.Ready -> {
      val resolvedColors = WidgetColorUtils.resolveColorsForData(state.data, state.customization)
      ScriptableReadyWidget(
        context = context,
        data = state.data,
        colors = resolvedColors,
        backgroundBitmap = customPhotoBitmap ?: gradientProvider(resolvedColors.gradientColors),
        hasPhotoOverlay = customPhotoBitmap != null,
        widgetSize = widgetSize,
      )
    }
    is WidgetUiState.Error -> {
      val baseData =
        state.lastData ?: WidgetData(backgroundColor = "#451A1A")
      val colors = WidgetColorUtils.resolveColorsForData(baseData, state.customization)
      ScriptableFallbackCard(
        backgroundBitmap = customPhotoBitmap ?: gradientProvider(colors.gradientColors),
        hasPhotoOverlay = customPhotoBitmap != null,
        badge = context.getString(R.string.widget_error_title).uppercase(),
        title = context.getString(R.string.widget_error_title),
        body = state.message,
        primaryColor = colors.primaryText,
        secondaryColor = colors.secondaryText,
        accentColor = Color(0xFFFCA5A5),
        showRefresh = true,
      )
    }
  }
}

@Composable
private fun ScriptableReadyWidget(
  context: Context,
  data: WidgetData,
  colors: ResolvedWidgetColors,
  backgroundBitmap: Bitmap,
  hasPhotoOverlay: Boolean,
  widgetSize: DpSize,
) {
  val isWide = widgetSize.width >= WIDE_LAYOUT_THRESHOLD_DP.dp
  val isTall = widgetSize.height >= TALL_LAYOUT_THRESHOLD_DP.dp
  val hasScheduleLayout = data.nextItems.isNotEmpty() || data.timer.isNotBlank() || data.badge.isNotBlank()
  val weekType = WeekIndicatorUtils.resolveWeekType(data)

  Box(
    modifier =
      GlanceModifier.fillMaxSize()
        .cornerRadius(WIDGET_CORNER_RADIUS_DP.dp)
        .background(
          imageProvider = ImageProvider(backgroundBitmap),
          contentScale = if (hasPhotoOverlay) ContentScale.Crop else ContentScale.FillBounds,
        )
        .clickable(actionStartActivity<MainActivity>()),
  ) {
    Box(
      modifier =
        GlanceModifier.fillMaxSize()
          .cornerRadius(WIDGET_CORNER_RADIUS_DP.dp)
          .background(
            if (hasPhotoOverlay) WidgetColorUtils.PhotoScrimColor else Color.Transparent
          )
          .padding(if (isWide) 14.dp else 12.dp),
    ) {
      when {
        isWide && data.nextItems.isNotEmpty() -> {
          TwoColumnScriptableLayout(
            context = context,
            data = data,
            colors = colors,
            weekType = weekType,
            maxNextItems = if (isTall) 5 else 3,
            showFooter = isTall,
          )
        }
        else -> {
          CompactScriptableLayout(
            context = context,
            data = data,
            colors = colors,
            weekType = weekType,
            isTall = isTall,
            hasScheduleLayout = hasScheduleLayout,
          )
        }
      }
    }
  }
}

@Composable
private fun CompactScriptableLayout(
  context: Context,
  data: WidgetData,
  colors: ResolvedWidgetColors,
  weekType: WeekIndicatorType,
  isTall: Boolean,
  hasScheduleLayout: Boolean,
) {
  val rawBadge =
    data.badge.ifBlank {
      if (hasScheduleLayout) context.getString(R.string.widget_now_badge) else ""
    }
  val headerBadge = WeekIndicatorUtils.stripWeekEmojis(rawBadge)
  val mainTitle = WeekIndicatorUtils.stripWeekEmojis(data.title)
  val details = WeekIndicatorUtils.stripWeekEmojis(data.subtitle.ifBlank { data.text })

  Column(
    modifier = GlanceModifier.fillMaxSize(),
    verticalAlignment = Alignment.Top,
  ) {
    Row(
      modifier = GlanceModifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (weekType != WeekIndicatorType.NONE) {
        WeekIndicatorCircle(weekType = weekType)
        Spacer(modifier = GlanceModifier.width(7.dp))
      }
      Text(
        text = headerBadge.uppercase(),
        maxLines = 1,
        style =
          TextStyle(
            color = ColorProvider(colors.accent),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          ),
        modifier = GlanceModifier.defaultWeight(),
      )
      RefreshBadge(color = colors.primaryText)
    }

    if (data.timer.isNotBlank()) {
      Spacer(modifier = GlanceModifier.height(6.dp))
      TimerPill(
        timer = data.timer,
        accentColor = colors.accent,
        textColor = colors.primaryText,
      )
    }

    if (mainTitle.isNotBlank()) {
      Spacer(modifier = GlanceModifier.height(6.dp))
      Text(
        text = mainTitle,
        maxLines = if (details.isBlank()) 3 else 2,
        style =
          TextStyle(
            color = ColorProvider(colors.primaryText),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
          ),
      )
    }

    if (details.isNotBlank()) {
      Spacer(modifier = GlanceModifier.height(4.dp))
      Text(
        text = details,
        maxLines = if (isTall) 3 else 2,
        style =
          TextStyle(
            color = ColorProvider(colors.secondaryText),
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
          ),
      )
    }

    if (isTall && data.nextItems.isNotEmpty()) {
      Spacer(modifier = GlanceModifier.height(10.dp))
      Column(
        modifier =
          GlanceModifier.fillMaxWidth()
            .cornerRadius(16.dp)
            .background(colors.primaryText.copy(alpha = 0.08f))
            .padding(8.dp),
      ) {
        Text(
          text = data.nextTitle.ifBlank { context.getString(R.string.widget_next_title) }.uppercase(),
          maxLines = 1,
          style =
            TextStyle(
              color = ColorProvider(colors.secondaryText),
              fontSize = 10.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
        Spacer(modifier = GlanceModifier.height(5.dp))
        data.nextItems.take(3).forEachIndexed { index, item ->
          if (index > 0) {
            Spacer(modifier = GlanceModifier.height(4.dp))
          }
          NextScheduleRow(
            item = item,
            colors = colors,
            compact = true,
          )
        }
      }
    }

    if (data.footer.isNotBlank() && (!isTall || data.nextItems.isEmpty())) {
      Spacer(modifier = GlanceModifier.defaultWeight())
      Text(
        text = data.footer,
        maxLines = 1,
        style =
          TextStyle(
            color = ColorProvider(colors.secondaryText),
            fontSize = 11.sp,
          ),
      )
    }
  }
}

@Composable
private fun TwoColumnScriptableLayout(
  context: Context,
  data: WidgetData,
  colors: ResolvedWidgetColors,
  weekType: WeekIndicatorType,
  maxNextItems: Int,
  showFooter: Boolean,
) {
  val leftBadge =
    WeekIndicatorUtils.stripWeekEmojis(
      data.badge.ifBlank { context.getString(R.string.widget_now_badge) }
    )
  val mainTitle = WeekIndicatorUtils.stripWeekEmojis(data.title)
  val details = WeekIndicatorUtils.stripWeekEmojis(data.subtitle.ifBlank { data.text })

  Row(
    modifier = GlanceModifier.fillMaxSize(),
    verticalAlignment = Alignment.Top,
  ) {
    // Левая колонка: текущая пара и таймер на мягкой полупрозрачной подложке
    Column(
      modifier =
        GlanceModifier.defaultWeight()
          .fillMaxHeight()
          .cornerRadius(16.dp)
          .background(colors.primaryText.copy(alpha = 0.08f))
          .padding(10.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (weekType != WeekIndicatorType.NONE) {
          WeekIndicatorCircle(weekType = weekType)
          Spacer(modifier = GlanceModifier.width(7.dp))
        }
        Text(
          text = leftBadge.uppercase(),
          maxLines = 1,
          style =
            TextStyle(
              color = ColorProvider(colors.accent),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
      }

      if (data.timer.isNotBlank()) {
        Spacer(modifier = GlanceModifier.height(6.dp))
        TimerPill(
          timer = data.timer,
          accentColor = colors.accent,
          textColor = colors.primaryText,
        )
      }

      if (mainTitle.isNotBlank()) {
        Spacer(modifier = GlanceModifier.height(8.dp))
        Text(
          text = mainTitle,
          maxLines = 2,
          style =
            TextStyle(
              color = ColorProvider(colors.primaryText),
              fontSize = 16.sp,
              fontWeight = FontWeight.Bold,
            ),
        )
      }

      if (details.isNotBlank()) {
        Spacer(modifier = GlanceModifier.height(4.dp))
        Text(
          text = details,
          maxLines = if (showFooter) 4 else 2,
          style =
            TextStyle(
              color = ColorProvider(colors.secondaryText),
              fontSize = 12.sp,
            ),
        )
      }

      if (showFooter && data.footer.isNotBlank()) {
        Spacer(modifier = GlanceModifier.defaultWeight())
        Text(
          text = data.footer,
          maxLines = 1,
          style =
            TextStyle(
              color = ColorProvider(colors.secondaryText),
              fontSize = 11.sp,
            ),
        )
      }
    }

    Spacer(modifier = GlanceModifier.width(10.dp))

    // Правая колонка: список «Дальше»
    Column(
      modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
      verticalAlignment = Alignment.Top,
    ) {
      Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = data.nextTitle.ifBlank { context.getString(R.string.widget_next_title) }.uppercase(),
          maxLines = 1,
          style =
            TextStyle(
              color = ColorProvider(colors.secondaryText),
              fontSize = 11.sp,
              fontWeight = FontWeight.Bold,
            ),
          modifier = GlanceModifier.defaultWeight(),
        )
        RefreshBadge(color = colors.primaryText)
      }

      Spacer(modifier = GlanceModifier.height(6.dp))

      data.nextItems.take(maxNextItems).forEachIndexed { index, item ->
        if (index > 0) {
          Spacer(modifier = GlanceModifier.height(5.dp))
        }
        NextScheduleRow(
          item = item,
          colors = colors,
          compact = false,
        )
      }
    }
  }
}

@Composable
private fun WeekIndicatorCircle(weekType: WeekIndicatorType) {
  val fillColor =
    when (weekType) {
      WeekIndicatorType.WHITE -> WeekIndicatorUtils.WhiteWeekColor
      WeekIndicatorType.GREY -> WeekIndicatorUtils.GreyWeekColor
      WeekIndicatorType.NONE -> return
    }
  val ringColor =
    when (weekType) {
      WeekIndicatorType.WHITE -> WeekIndicatorUtils.WhiteWeekRingColor
      WeekIndicatorType.GREY -> WeekIndicatorUtils.GreyWeekRingColor
      WeekIndicatorType.NONE -> return
    }

  Box(
    modifier =
      GlanceModifier.size(16.dp)
        .cornerRadius(50.dp)
        .background(ringColor)
        .padding(2.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        GlanceModifier.fillMaxSize()
          .cornerRadius(50.dp)
          .background(fillColor),
    ) {}
  }
}

@Composable
private fun TimerPill(
  timer: String,
  accentColor: Color,
  textColor: Color,
) {
  Box(
    modifier =
      GlanceModifier.cornerRadius(10.dp)
        .background(accentColor.copy(alpha = 0.24f))
        .padding(horizontal = 9.dp, vertical = 4.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Text(
      text = timer,
      maxLines = 1,
      style =
        TextStyle(
          color = ColorProvider(textColor),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        ),
    )
  }
}

@Composable
private fun NextScheduleRow(
  item: WidgetScheduleItem,
  colors: ResolvedWidgetColors,
  compact: Boolean,
) {
  val itemAccent = WidgetColorUtils.parseHexColorOrNull(item.accentColor) ?: colors.accent
  Row(
    modifier =
      GlanceModifier.fillMaxWidth()
        .cornerRadius(12.dp)
        .background(colors.primaryText.copy(alpha = 0.11f))
        .padding(horizontal = 9.dp, vertical = if (compact) 5.dp else 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        GlanceModifier.width(3.dp)
          .height(if (compact) 14.dp else 20.dp)
          .cornerRadius(2.dp)
          .background(itemAccent),
    ) {}
    Spacer(modifier = GlanceModifier.width(7.dp))
    Column(modifier = GlanceModifier.defaultWeight()) {
      Text(
        text = WeekIndicatorUtils.stripWeekEmojis(item.title).ifBlank { "—" },
        maxLines = 1,
        style =
          TextStyle(
            color = ColorProvider(colors.primaryText),
            fontSize = if (compact) 11.sp else 12.sp,
            fontWeight = FontWeight.Medium,
          ),
      )
      if (!compact && item.subtitle.isNotBlank()) {
        Text(
          text = WeekIndicatorUtils.stripWeekEmojis(item.subtitle),
          maxLines = 1,
          style =
            TextStyle(
              color = ColorProvider(colors.secondaryText),
              fontSize = 10.sp,
            ),
        )
      }
    }
    if (item.time.isNotBlank()) {
      Spacer(modifier = GlanceModifier.width(4.dp))
      Text(
        text = item.time,
        maxLines = 1,
        style =
          TextStyle(
            color = ColorProvider(itemAccent),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
          ),
      )
    }
  }
}

@Composable
private fun RefreshBadge(color: Color) {
  Box(
    modifier =
      GlanceModifier.cornerRadius(10.dp)
        .background(color.copy(alpha = 0.14f))
        .clickable(actionRunCallback<RefreshWidgetAction>())
        .padding(horizontal = 8.dp, vertical = 3.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "↻",
      style =
        TextStyle(
          color = ColorProvider(color),
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        ),
    )
  }
}

@Composable
private fun ScriptableFallbackCard(
  backgroundBitmap: Bitmap,
  hasPhotoOverlay: Boolean,
  badge: String,
  title: String,
  body: String,
  primaryColor: Color,
  secondaryColor: Color,
  accentColor: Color,
  showRefresh: Boolean,
) {
  Box(
    modifier =
      GlanceModifier.fillMaxSize()
        .cornerRadius(WIDGET_CORNER_RADIUS_DP.dp)
        .background(
          imageProvider = ImageProvider(backgroundBitmap),
          contentScale = if (hasPhotoOverlay) ContentScale.Crop else ContentScale.FillBounds,
        )
        .clickable(actionStartActivity<MainActivity>()),
  ) {
    Column(
      modifier =
        GlanceModifier.fillMaxSize()
          .cornerRadius(WIDGET_CORNER_RADIUS_DP.dp)
          .background(
            if (hasPhotoOverlay) WidgetColorUtils.PhotoScrimColor else Color.Transparent
          )
          .padding(14.dp),
      verticalAlignment = Alignment.Top,
    ) {
      if (badge.isNotBlank() || showRefresh) {
        Row(
          modifier = GlanceModifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = badge,
            maxLines = 1,
            style =
              TextStyle(
                color = ColorProvider(accentColor),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
              ),
            modifier = GlanceModifier.defaultWeight(),
          )
          if (showRefresh) {
            RefreshBadge(color = primaryColor)
          }
        }
        Spacer(modifier = GlanceModifier.height(6.dp))
      }

      Text(
        text = title,
        maxLines = 1,
        style =
          TextStyle(
            color = ColorProvider(primaryColor),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
          ),
      )

      Spacer(modifier = GlanceModifier.height(4.dp))

      Text(
        text = body,
        maxLines = 4,
        style =
          TextStyle(
            color = ColorProvider(secondaryColor),
            fontSize = 13.sp,
          ),
      )
    }
  }
}

private const val WIDGET_CORNER_RADIUS_DP = 24
private const val WIDE_LAYOUT_THRESHOLD_DP = 210
private const val TALL_LAYOUT_THRESHOLD_DP = 190

class RefreshWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    WidgetPreferencesRepository(context).refreshWidgetFromSavedScript()
  }
}
