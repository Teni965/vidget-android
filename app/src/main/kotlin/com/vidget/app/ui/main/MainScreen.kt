package com.vidget.app.ui.main

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.vidget.app.R
import com.vidget.app.data.WidgetPreferencesRepository
import com.vidget.app.model.WidgetCustomization
import com.vidget.app.model.WidgetData
import com.vidget.app.model.WidgetScheduleItem
import com.vidget.app.ui.theme.VidgetTheme
import com.vidget.app.widget.ResolvedWidgetColors
import com.vidget.app.widget.WeekIndicatorType
import com.vidget.app.widget.WeekIndicatorUtils
import com.vidget.app.widget.WidgetColorUtils
import com.vidget.app.worker.WidgetUpdateWorker
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MainScreen(
  onItemClick: (NavKey) -> Unit,
  modifier: Modifier = Modifier,
) {
  val appContext = LocalContext.current.applicationContext
  val factory = remember(appContext) {
    MainScreenViewModel.Factory(
      repository = WidgetPreferencesRepository(appContext),
      onSchedulePeriodicWork = { WidgetUpdateWorker.schedulePeriodicRefresh(appContext) },
    )
  }
  val viewModel: MainScreenViewModel = viewModel(factory = factory)
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()

  val galleryLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
      if (uri != null) {
        viewModel.onBackgroundImageSelected(uri.toString())
      }
    }

  MainScreen(
    uiState = uiState,
    onScriptChanged = viewModel::onScriptChanged,
    onTestClick = viewModel::onTestScript,
    onResetSampleClick = viewModel::onResetSample,
    onSaveAndApplyClick = viewModel::onSaveAndApply,
    onBackgroundPresetSelected = viewModel::onBackgroundColorPresetSelected,
    onBackgroundHexChanged = viewModel::onBackgroundColorInputChanged,
    onTextPresetSelected = viewModel::onTextColorPresetSelected,
    onTextHexChanged = viewModel::onTextColorInputChanged,
    onPickBackgroundImageClick = { galleryLauncher.launch("image/*") },
    onClearBackgroundImageClick = viewModel::onClearBackgroundImage,
    modifier = modifier,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
  uiState: MainScreenUiState,
  onScriptChanged: (String) -> Unit,
  onTestClick: () -> Unit,
  onResetSampleClick: () -> Unit,
  onSaveAndApplyClick: () -> Unit,
  onBackgroundPresetSelected: (String?) -> Unit = {},
  onBackgroundHexChanged: (String) -> Unit = {},
  onTextPresetSelected: (String?) -> Unit = {},
  onTextHexChanged: (String) -> Unit = {},
  onPickBackgroundImageClick: () -> Unit = {},
  onClearBackgroundImageClick: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier,
    contentWindowInsets = WindowInsets.safeDrawing,
    topBar = {
      CenterAlignedTopAppBar(
        title = {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = stringResource(R.string.app_name),
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              text = stringResource(R.string.editor_subtitle),
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
      )
    },
  ) { innerPadding ->
    if (uiState.isLoading) {
      Box(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator()
      }
      return@Scaffold
    }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .consumeWindowInsets(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      WidgetPreviewSection(
        previewData = uiState.previewData,
        customization = uiState.customization,
        executionStatus = uiState.executionStatus,
      )

      ExecutionStatusBanner(status = uiState.executionStatus)

      WidgetCustomizationSection(
        customization = uiState.customization,
        backgroundColorInput = uiState.backgroundColorInput,
        textColorInput = uiState.textColorInput,
        isImportingImage = uiState.isImportingImage,
        imageError = uiState.imageError,
        onBackgroundPresetSelected = onBackgroundPresetSelected,
        onBackgroundHexChanged = onBackgroundHexChanged,
        onTextPresetSelected = onTextPresetSelected,
        onTextHexChanged = onTextHexChanged,
        onPickBackgroundImageClick = onPickBackgroundImageClick,
        onClearBackgroundImageClick = onClearBackgroundImageClick,
      )

      JsEditorSection(
        script = uiState.script,
        isRunning = uiState.executionStatus is ExecutionStatus.Running || uiState.isApplying,
        onScriptChanged = onScriptChanged,
        onTestClick = onTestClick,
        onResetSampleClick = onResetSampleClick,
      )

      Button(
        onClick = onSaveAndApplyClick,
        enabled = !uiState.isApplying,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
      ) {
        if (uiState.isApplying) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onPrimary,
          )
          Spacer(modifier = Modifier.width(10.dp))
        }
        Text(
          text = stringResource(R.string.editor_save_apply_button),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun WidgetPreviewSection(
  previewData: WidgetData?,
  customization: WidgetCustomization,
  executionStatus: ExecutionStatus,
) {
  val customPhotoBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = customization.backgroundImagePath) {
      val path = customization.backgroundImagePath
      value =
        if (path.isNullOrBlank()) {
          null
        } else {
          withContext(Dispatchers.IO) {
            runCatching {
              val file = File(path)
              if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
              } else {
                null
              }
            }.getOrNull()
          }
        }
    }

  val resolvedColors =
    if (previewData != null) {
      WidgetColorUtils.resolveColorsForData(previewData, customization)
    } else {
      WidgetColorUtils.resolveColorsForData(WidgetData(), customization)
    }

  val effectiveBgLabel =
    customization.backgroundColorHex
      ?: previewData?.backgroundColor

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.editor_preview_label),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      if (customPhotoBitmap != null) {
        Text(
          text = stringResource(R.string.editor_bg_image_selected),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
      } else if (!effectiveBgLabel.isNullOrBlank()) {
        Text(
          text = effectiveBgLabel,
          style = MaterialTheme.typography.labelMedium,
          fontFamily = FontFamily.Monospace,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    val weekType =
      if (previewData != null) WeekIndicatorUtils.resolveWeekType(previewData) else WeekIndicatorType.NONE
    val displayTitle =
      previewData?.let { WeekIndicatorUtils.stripWeekEmojis(it.title) }
        ?: stringResource(R.string.widget_empty_title)
    val displayBody =
      previewData?.let { WeekIndicatorUtils.stripWeekEmojis(it.subtitle.ifBlank { it.text }) }.orEmpty()
        .ifBlank {
          if (previewData == null) stringResource(R.string.widget_empty_subtitle) else ""
        }

    Card(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 136.dp)
          .border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            shape = RoundedCornerShape(24.dp),
          ),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = Color.Transparent),
      elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(24.dp)),
      ) {
        if (customPhotoBitmap != null) {
          Image(
            bitmap = customPhotoBitmap!!,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
          )
          Box(
            modifier =
              Modifier.matchParentSize()
                .background(WidgetColorUtils.PhotoScrimColor),
          )
        } else {
          Box(
            modifier =
              Modifier.matchParentSize()
                .background(Brush.linearGradient(resolvedColors.gradientColors)),
          )
        }

        Box(
          modifier = Modifier.fillMaxWidth().padding(14.dp),
        ) {
          if (previewData != null && previewData.nextItems.isNotEmpty()) {
            Row(
              modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
              verticalAlignment = Alignment.Top,
            ) {
              Column(
                modifier =
                  Modifier.weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(resolvedColors.primaryText.copy(alpha = 0.08f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (weekType != WeekIndicatorType.NONE) {
                    PreviewWeekIndicatorCircle(weekType = weekType)
                    Spacer(modifier = Modifier.width(7.dp))
                  }
                  Text(
                    text =
                      WeekIndicatorUtils.stripWeekEmojis(
                        previewData.badge.ifBlank { stringResource(R.string.widget_now_badge) }
                      ).uppercase(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = resolvedColors.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                  )
                }
                if (previewData.timer.isNotBlank()) {
                  Box(
                    modifier =
                      Modifier.clip(RoundedCornerShape(10.dp))
                        .background(resolvedColors.accent.copy(alpha = 0.24f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                  ) {
                    Text(
                      text = previewData.timer,
                      maxLines = 1,
                      color = resolvedColors.primaryText,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
                if (displayTitle.isNotBlank()) {
                  Text(
                    text = displayTitle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = resolvedColors.primaryText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                  )
                }
                if (displayBody.isNotBlank()) {
                  Text(
                    text = displayBody,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = resolvedColors.secondaryText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                  )
                }
              }

              Spacer(modifier = Modifier.width(10.dp))

              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = previewData.nextTitle.ifBlank { stringResource(R.string.widget_next_title) }.uppercase(),
                    maxLines = 1,
                    color = resolvedColors.secondaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                  )
                  PreviewRefreshOrSpinner(
                    isRunning = executionStatus is ExecutionStatus.Running,
                    color = resolvedColors.primaryText,
                  )
                }
                previewData.nextItems.take(3).forEach { item ->
                  PreviewScheduleRow(
                    item = item,
                    resolvedColors = resolvedColors,
                  )
                }
              }
            }
          } else {
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              val badgeText =
                previewData?.badge?.let(WeekIndicatorUtils::stripWeekEmojis).orEmpty()
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Row(
                  modifier = Modifier.weight(1f),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (weekType != WeekIndicatorType.NONE) {
                    PreviewWeekIndicatorCircle(weekType = weekType)
                    Spacer(modifier = Modifier.width(7.dp))
                  }
                  if (badgeText.isNotBlank()) {
                    Text(
                      text = badgeText.uppercase(),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      color = resolvedColors.accent,
                      fontSize = 11.sp,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
                PreviewRefreshOrSpinner(
                  isRunning = executionStatus is ExecutionStatus.Running,
                  color = resolvedColors.primaryText,
                )
              }
              if (displayTitle.isNotBlank()) {
                Text(
                  text = displayTitle,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  color = resolvedColors.primaryText,
                  fontSize = 16.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
              if (displayBody.isNotBlank()) {
                Text(
                  text = displayBody,
                  maxLines = 4,
                  overflow = TextOverflow.Ellipsis,
                  color = resolvedColors.secondaryText,
                  fontSize = 14.sp,
                  lineHeight = 20.sp,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PreviewWeekIndicatorCircle(weekType: WeekIndicatorType) {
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
      Modifier.size(16.dp)
        .clip(RoundedCornerShape(50))
        .background(ringColor)
        .padding(2.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .clip(RoundedCornerShape(50))
          .background(fillColor),
    )
  }
}

@Composable
private fun PreviewScheduleRow(
  item: WidgetScheduleItem,
  resolvedColors: ResolvedWidgetColors,
) {
  val itemAccent =
    WidgetColorUtils.parseHexColorOrNull(item.accentColor) ?: resolvedColors.accent
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(resolvedColors.primaryText.copy(alpha = 0.11f))
        .padding(horizontal = 9.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.width(3.dp)
          .height(20.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(itemAccent),
    )
    Spacer(modifier = Modifier.width(7.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = WeekIndicatorUtils.stripWeekEmojis(item.title).ifBlank { "—" },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = resolvedColors.primaryText,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
      )
      if (item.subtitle.isNotBlank()) {
        Text(
          text = WeekIndicatorUtils.stripWeekEmojis(item.subtitle),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = resolvedColors.secondaryText,
          fontSize = 10.sp,
        )
      }
    }
    if (item.time.isNotBlank()) {
      Spacer(modifier = Modifier.width(4.dp))
      Text(
        text = item.time,
        maxLines = 1,
        color = itemAccent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun PreviewRefreshOrSpinner(
  isRunning: Boolean,
  color: Color,
) {
  if (isRunning) {
    CircularProgressIndicator(
      modifier = Modifier.size(16.dp),
      strokeWidth = 2.dp,
      color = color,
    )
  } else {
    Box(
      modifier =
        Modifier.clip(RoundedCornerShape(10.dp))
          .background(color.copy(alpha = 0.14f))
          .padding(horizontal = 8.dp, vertical = 3.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = "↻",
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun WidgetCustomizationSection(
  customization: WidgetCustomization,
  backgroundColorInput: String,
  textColorInput: String,
  isImportingImage: Boolean,
  imageError: Boolean,
  onBackgroundPresetSelected: (String?) -> Unit,
  onBackgroundHexChanged: (String) -> Unit,
  onTextPresetSelected: (String?) -> Unit,
  onTextHexChanged: (String) -> Unit,
  onPickBackgroundImageClick: () -> Unit,
  onClearBackgroundImageClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(R.string.editor_customization_label),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )

      ColorPickerRow(
        label = stringResource(R.string.editor_bg_color_label),
        selectedHex = customization.backgroundColorHex,
        hexInput = backgroundColorInput,
        presets = MainScreenViewModel.BACKGROUND_PRESETS,
        onPresetSelected = onBackgroundPresetSelected,
        onHexChanged = onBackgroundHexChanged,
      )

      ColorPickerRow(
        label = stringResource(R.string.editor_text_color_label),
        selectedHex = customization.textColorHex,
        hexInput = textColorInput,
        presets = MainScreenViewModel.TEXT_PRESETS,
        onPresetSelected = onTextPresetSelected,
        onHexChanged = onTextHexChanged,
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = stringResource(R.string.editor_bg_image_label),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onPickBackgroundImageClick,
            enabled = !isImportingImage,
            shape = RoundedCornerShape(12.dp),
          ) {
            if (isImportingImage) {
              CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
              )
              Spacer(modifier = Modifier.width(8.dp))
            }
            Text(text = stringResource(R.string.editor_pick_image_button))
          }

          if (!customization.backgroundImagePath.isNullOrBlank()) {
            TextButton(onClick = onClearBackgroundImageClick) {
              Text(text = stringResource(R.string.editor_clear_image_button))
            }
          }
        }
        if (imageError) {
          Text(
            text = stringResource(R.string.editor_bg_image_error),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
    }
  }
}

@Composable
private fun ColorPickerRow(
  label: String,
  selectedHex: String?,
  hexInput: String,
  presets: List<String>,
  onPresetSelected: (String?) -> Unit,
  onHexChanged: (String) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        value = hexInput,
        onValueChange = onHexChanged,
        singleLine = true,
        modifier = Modifier.width(122.dp),
        textStyle =
          TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
          ),
        placeholder = {
          Text(
            text = stringResource(R.string.editor_hex_hint),
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
          )
        },
        shape = RoundedCornerShape(10.dp),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilterChip(
        selected = selectedHex == null,
        onClick = { onPresetSelected(null) },
        label = { Text(text = stringResource(R.string.editor_color_auto)) },
      )
      presets.forEach { presetHex ->
        val swatchColor = WidgetColorUtils.parseHexColorOrNull(presetHex) ?: Color.Gray
        val isSelected = selectedHex.equals(presetHex, ignoreCase = true)
        Box(
          modifier =
            Modifier.size(30.dp)
              .clip(CircleShape)
              .background(swatchColor)
              .border(
                width = if (isSelected) 3.dp else 1.dp,
                color =
                  if (isSelected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.outlineVariant
                  },
                shape = CircleShape,
              )
              .clickable { onPresetSelected(presetHex) },
        )
      }
    }
  }
}

@Composable
private fun ExecutionStatusBanner(status: ExecutionStatus) {
  when (status) {
    ExecutionStatus.Idle -> Unit
    ExecutionStatus.Running -> {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.editor_status_running),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }
    }
    is ExecutionStatus.PreviewReady -> {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.editor_status_preview_ready),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }
    }
    is ExecutionStatus.Applied -> {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = stringResource(R.string.editor_status_applied),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }
    }
    is ExecutionStatus.Error -> {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = stringResource(R.string.editor_status_error_title),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text = status.message,
            style =
              TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 17.sp,
              ),
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }
    }
  }
}

@Composable
private fun JsEditorSection(
  script: String,
  isRunning: Boolean,
  onScriptChanged: (String) -> Unit,
  onTestClick: () -> Unit,
  onResetSampleClick: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.editor_code_label),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(onClick = onResetSampleClick, enabled = !isRunning) {
          Text(text = stringResource(R.string.editor_sample_button))
        }
        OutlinedButton(onClick = onTestClick, enabled = !isRunning) {
          Text(text = stringResource(R.string.editor_test_button))
        }
      }
    }

    OutlinedTextField(
      value = script,
      onValueChange = onScriptChanged,
      modifier = Modifier.fillMaxWidth(),
      textStyle =
        TextStyle(
          fontFamily = FontFamily.Monospace,
          fontSize = 13.sp,
          lineHeight = 20.sp,
        ),
      placeholder = {
        Text(
          text = stringResource(R.string.editor_code_hint),
          fontFamily = FontFamily.Monospace,
          fontSize = 12.sp,
        )
      },
      minLines = 8,
      maxLines = 15,
      shape = RoundedCornerShape(14.dp),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
          unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    )
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainScreenPreview() {
  VidgetTheme {
    MainScreen(
      uiState =
        MainScreenUiState(
          isLoading = false,
          script = MainScreenViewModel.DEFAULT_SCRIPT,
          previewData =
            WidgetData(
              weekType = "white",
              badge = "БЕЛАЯ НЕДЕЛЯ • 11:30",
              timer = "осталось 25 мин",
              title = "Алгоритмы и структуры данных",
              subtitle = "ауд. 304 • Лекция",
              backgroundColor = "#1E293B",
              backgroundGradient = listOf("#0F172A", "#1E3A5F"),
              accentColor = "#38BDF8",
              nextItems =
                listOf(
                  WidgetScheduleItem(
                    title = "Операционные системы",
                    subtitle = "ауд. 215",
                    time = "12:15",
                    accentColor = "#A78BFA",
                  ),
                  WidgetScheduleItem(
                    title = "Базы данных",
                    subtitle = "ауд. 402",
                    time = "14:00",
                    accentColor = "#34D399",
                  ),
                ),
            ),
          executionStatus =
            ExecutionStatus.Applied(
              WidgetData(
                title = "Алгоритмы и структуры данных",
                backgroundColor = "#1E293B",
              )
            ),
        ),
      onScriptChanged = {},
      onTestClick = {},
      onResetSampleClick = {},
      onSaveAndApplyClick = {},
    )
  }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
fun MainScreenErrorPreview() {
  VidgetTheme {
    MainScreen(
      uiState =
        MainScreenUiState(
          isLoading = false,
          script = "const x = ;",
          previewData = null,
          executionStatus = ExecutionStatus.Error("SyntaxError: unexpected token in expression: ';'"),
        ),
      onScriptChanged = {},
      onTestClick = {},
      onResetSampleClick = {},
      onSaveAndApplyClick = {},
    )
  }
}
