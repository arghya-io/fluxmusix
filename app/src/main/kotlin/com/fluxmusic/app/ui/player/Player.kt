/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.ui.player
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.fluxmusic.app.db.entities.ArtistEntity
import com.fluxmusic.app.db.entities.LyricsEntity
import com.fluxmusic.app.innertube.YouTube
import com.fluxmusic.app.lyrics.LyricsEntry
import com.fluxmusic.app.lyrics.LyricsUtils
import dagger.hilt.android.EntryPointAccessors
import java.time.LocalDateTime
import kotlin.math.abs
import androidx.compose.material3.IconButton

import android.content.ClipboardManager
import android.content.Context
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import com.fluxmusic.app.utils.AudioOutputHelper
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.fluxmusic.app.utils.makeTimeString
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.media3.common.C
import androidx.media3.common.Player.STATE_BUFFERING
import androidx.media3.common.Player.STATE_READY
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.fluxmusic.app.LocalDownloadUtil
import com.fluxmusic.app.LocalPlayerConnection
import com.fluxmusic.app.R
import com.fluxmusic.app.constants.DarkModeKey
import com.fluxmusic.app.constants.DisableBlurKey
import com.fluxmusic.app.constants.PlayerBackgroundStyle
import com.fluxmusic.app.constants.PlayerBackgroundStyleKey
import com.fluxmusic.app.constants.PlayerButtonsStyle
import com.fluxmusic.app.constants.PlayerButtonsStyleKey
import com.fluxmusic.app.constants.PlayerCustomBlurKey
import com.fluxmusic.app.constants.PlayerCustomBrightnessKey
import com.fluxmusic.app.constants.PlayerCustomContrastKey
import com.fluxmusic.app.constants.PlayerCustomImageUriKey
import com.fluxmusic.app.constants.PlayerDesignStyle
import com.fluxmusic.app.constants.PlayerDesignStyleKey
import com.fluxmusic.app.constants.QueuePeekHeight
import com.fluxmusic.app.constants.SliderStyle
import com.fluxmusic.app.constants.SliderStyleKey
import com.fluxmusic.app.constants.UseNewMiniPlayerDesignKey
import com.fluxmusic.app.extensions.metadata
import com.fluxmusic.app.extensions.togglePlayPause
import com.fluxmusic.app.innertube.toHighResThumbnail
import com.fluxmusic.app.models.MediaMetadata
import com.fluxmusic.app.ui.component.BottomSheet
import com.fluxmusic.app.ui.component.BottomSheetState
import com.fluxmusic.app.ui.component.LocalBottomSheetPageState
import com.fluxmusic.app.ui.component.LocalMenuState
import com.fluxmusic.app.ui.component.rememberBottomSheetState
import com.fluxmusic.app.ui.menu.PlayerMenu
import com.fluxmusic.app.ui.screens.settings.DarkMode
import com.fluxmusic.app.ui.theme.PlayerColorExtractor
import com.fluxmusic.app.ui.utils.ShowMediaInfo
import com.fluxmusic.app.utils.rememberEnumPreference
import com.fluxmusic.app.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
) {
    val context = LocalContext.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val menuState = LocalMenuState.current

    val bottomSheetPageState = LocalBottomSheetPageState.current

    val playerConnection = LocalPlayerConnection.current ?: return

    val playerDesignStyle by rememberEnumPreference(
        key = PlayerDesignStyleKey,
        defaultValue = PlayerDesignStyle.V3
    )

    val (useNewMiniPlayerDesign) = rememberPreference(
        UseNewMiniPlayerDesignKey,
        defaultValue = true
    )

    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.COLORING
    )

    val (playerCustomImageUri) = rememberPreference(PlayerCustomImageUriKey, "")
    val (playerCustomBlur) = rememberPreference(PlayerCustomBlurKey, 0f)
    val (playerCustomContrast) = rememberPreference(PlayerCustomContrastKey, 1f)
    val (playerCustomBrightness) = rememberPreference(PlayerCustomBrightnessKey, 1f)

    val (disableBlur) = rememberPreference(DisableBlurKey, true)
    val (showCodecOnPlayer) = rememberPreference(
        booleanPreferencesKey("show_codec_on_player"),
        false
    )

    val playerButtonsStyle by rememberEnumPreference(
        key = PlayerButtonsStyleKey,
        defaultValue = PlayerButtonsStyle.SECONDARY
    )

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }
    when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.secondary
        else ->
            if (useDarkTheme)
                MaterialTheme.colorScheme.onSurface
            else
                MaterialTheme.colorScheme.onPrimary
    }
    val useBlackBackground =
        remember(isSystemInDarkTheme, darkTheme, pureBlack) {
            val useDarkTheme =
                if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
            useDarkTheme && pureBlack
        }
    if (useNewMiniPlayerDesign) {
        if (useBlackBackground && state.value > state.collapsedBound) {
            val progress =
                ((state.value - state.collapsedBound) / (state.expandedBound - state.collapsedBound))
                    .coerceIn(0f, 1f)
            Color.Black.copy(alpha = progress)
        } else {
            val progress =
                ((state.value - state.collapsedBound) / (state.expandedBound - state.collapsedBound))
                    .coerceIn(0f, 1f)
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = progress)
        }
    } else {
        if (useBlackBackground) {
            lerp(MaterialTheme.colorScheme.surfaceContainer, Color.Black, state.progress)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    }

    val playbackState by playerConnection.playbackState.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val currentSongLiked = currentSong?.song?.liked == true
    val queueWindows by playerConnection.queueWindows.collectAsState()
    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsState()
    playerConnection.service.playerVolume.collectAsState()

    val automix by playerConnection.service.automixItems.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()

    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.Circular)

    var position by rememberSaveable(playbackState) {
        mutableLongStateOf(playerConnection.player.currentPosition)
    }
    var duration by rememberSaveable(playbackState) {
        mutableLongStateOf(playerConnection.player.duration)
    }
    var sliderPosition by remember {
        mutableStateOf<Long?>(null)
    }

    val isLoading = playbackState == STATE_BUFFERING || sliderPosition != null

    var gradientColors by remember {
        mutableStateOf<List<Color>>(emptyList())
    }

    var previousThumbnailUrl by remember { mutableStateOf<String?>(null) }
    var previousGradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }

    val gradientColorsCache = remember { mutableMapOf<String, List<Color>>() }

    if (!canSkipNext && automix.isNotEmpty()) {
        playerConnection.service.addToQueueAutomix(automix[0], 0)
    }

    val defaultGradientColors =
        listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant)
    val fallbackColor = MaterialTheme.colorScheme.surface.toArgb()

    LaunchedEffect(mediaMetadata?.id) {
        val currentThumbnail = mediaMetadata?.thumbnailUrl
        if (currentThumbnail != previousThumbnailUrl) {
            previousThumbnailUrl = currentThumbnail
            previousGradientColors = gradientColors
        }
    }

    LaunchedEffect(mediaMetadata?.id, playerBackground) {
        if (playerBackground == PlayerBackgroundStyle.GRADIENT || playerBackground == PlayerBackgroundStyle.COLORING || playerBackground == PlayerBackgroundStyle.BLUR_GRADIENT || playerBackground == PlayerBackgroundStyle.GLOW || playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
            val currentMetadata = mediaMetadata
            if (currentMetadata != null && currentMetadata.thumbnailUrl != null) {
                val cachedColors = gradientColorsCache[currentMetadata.id]
                if (cachedColors != null) {
                    gradientColors = cachedColors
                } else {
                    val request = ImageRequest.Builder(context)
                        .data(currentMetadata.thumbnailUrl)
                        .size(
                            PlayerColorExtractor.Config.IMAGE_SIZE,
                            PlayerColorExtractor.Config.IMAGE_SIZE
                        )
                        .allowHardware(false)
                        .build()

                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            context.imageLoader.execute(request)
                        }
                    }.getOrNull()

                    if (result != null) {
                        val bitmap = result.image?.toBitmap()
                        if (bitmap != null) {
                            val palette = withContext(Dispatchers.Default) {
                                Palette.from(bitmap)
                                    .maximumColorCount(PlayerColorExtractor.Config.MAX_COLOR_COUNT)
                                    .resizeBitmapArea(PlayerColorExtractor.Config.BITMAP_AREA)
                                    .generate()
                            }

                            val extractedColors = PlayerColorExtractor.extractGradientColors(
                                palette = palette,
                                fallbackColor = fallbackColor
                            )

                            gradientColorsCache[currentMetadata.id] = extractedColors
                            gradientColors = extractedColors
                        } else {
                            gradientColors = defaultGradientColors
                        }
                    } else {
                        gradientColors = defaultGradientColors
                    }
                }
            } else {
                gradientColors = emptyList()
            }
        } else {
            gradientColors = emptyList()
        }
    }

    state.expandedBound / 3

    val TextBackgroundColor =
        when (playerBackground) {
            PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
            PlayerBackgroundStyle.BLUR -> Color.White
            PlayerBackgroundStyle.GRADIENT -> Color.White
            PlayerBackgroundStyle.COLORING -> Color.White
            PlayerBackgroundStyle.BLUR_GRADIENT -> Color.White
            PlayerBackgroundStyle.GLOW -> Color.White
            PlayerBackgroundStyle.GLOW_ANIMATED -> Color.White
            PlayerBackgroundStyle.CUSTOM -> Color.White
        }

    val icBackgroundColor =
        when (playerBackground) {
            PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.surface
            PlayerBackgroundStyle.BLUR -> Color.Black
            PlayerBackgroundStyle.GRADIENT -> Color.Black
            PlayerBackgroundStyle.COLORING -> Color.Black
            PlayerBackgroundStyle.BLUR_GRADIENT -> Color.Black
            PlayerBackgroundStyle.GLOW -> Color.Black
            PlayerBackgroundStyle.GLOW_ANIMATED -> Color.Black
            PlayerBackgroundStyle.CUSTOM -> Color.Black
        }

    val (textButtonColor, iconButtonColor) = when (playerButtonsStyle) {
        PlayerButtonsStyle.DEFAULT -> Pair(TextBackgroundColor, icBackgroundColor)
        PlayerButtonsStyle.SECONDARY -> Pair(
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.onSecondary
        )
    }

    val sleepTimerEnabled =
        remember(
            playerConnection.service.sleepTimer.triggerTime,
            playerConnection.service.sleepTimer.pauseWhenSongEnd
        ) {
            playerConnection.service.sleepTimer.isActive
        }

    var sleepTimerTimeLeft by remember {
        mutableLongStateOf(0L)
    }

    LaunchedEffect(sleepTimerEnabled) {
        if (sleepTimerEnabled) {
            while (isActive) {
                sleepTimerTimeLeft =
                    if (playerConnection.service.sleepTimer.pauseWhenSongEnd) {
                        playerConnection.player.duration - playerConnection.player.currentPosition
                    } else {
                        playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis()
                    }
                delay(1000L)
            }
        }
    }

    var showSleepTimerDialog by remember {
        mutableStateOf(false)
    }

    var sleepHours by remember { mutableIntStateOf(0) }
    var sleepMinutes by remember { mutableIntStateOf(30) }
    var sleepSeconds by remember { mutableIntStateOf(0) }

    // Live countdown sync into the HH:MM:SS wheel while Sleep Timer is active
    var isWheelBeingDragged by remember { mutableStateOf(false) }
    LaunchedEffect(showSleepTimerDialog, sleepTimerEnabled) {
        if (showSleepTimerDialog && sleepTimerEnabled) {
            while (isActive && playerConnection.service.sleepTimer.isActive) {
                if (!isWheelBeingDragged) {
                    val remMs = (playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis())
                        .coerceAtLeast(0L)
                    val remSec = (remMs / 1000L).coerceAtLeast(0L)
                    sleepHours = ((remSec / 3600L) % 24L).toInt()
                    sleepMinutes = ((remSec % 3600L) / 60L).toInt()
                    sleepSeconds = (remSec % 60L).toInt()
                    if (remMs <= 0L) break
                }
                delay(250L)
            }
            if (!playerConnection.service.sleepTimer.isActive) {
                sleepHours = 0
                sleepMinutes = 0
                sleepSeconds = 0
            }
        }
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { showSleepTimerDialog = false },
            containerColor = Color(0xFF141416),
            titleContentColor = Color.White,
            icon = {
                Icon(
                    painter = painterResource(R.drawable.bedtime),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = if (sleepTimerEnabled) "Sleep timer active" else stringResource(R.string.sleep_timer),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSleepTimerDialog = false
                        val totalMs = ((sleepHours * 3600L) + (sleepMinutes * 60L) + sleepSeconds) * 1000L
                        if (totalMs > 0L) {
                            playerConnection.service.sleepTimer.startDuration(totalMs)
                        } else {
                            playerConnection.service.sleepTimer.clear()
                        }
                    },
                ) {
                    Text(if (sleepTimerEnabled) "Update" else stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSleepTimerDialog = false },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SleepTimerWheelPicker(
                        hours = sleepHours,
                        minutes = sleepMinutes,
                        seconds = sleepSeconds,
                        onUserDraggingChange = { isWheelBeingDragged = it },
                        onHoursChange = { h ->
                            sleepHours = h
                            if (sleepTimerEnabled) {
                                val ms = ((h * 3600L) + (sleepMinutes * 60L) + sleepSeconds) * 1000L
                                if (ms > 0L) playerConnection.service.sleepTimer.startDuration(ms)
                            }
                        },
                        onMinutesChange = { m ->
                            sleepMinutes = m
                            if (sleepTimerEnabled) {
                                val ms = ((sleepHours * 3600L) + (m * 60L) + sleepSeconds) * 1000L
                                if (ms > 0L) playerConnection.service.sleepTimer.startDuration(ms)
                            }
                        },
                        onSecondsChange = { s ->
                            sleepSeconds = s
                            if (sleepTimerEnabled) {
                                val ms = ((sleepHours * 3600L) + (sleepMinutes * 60L) + s) * 1000L
                                if (ms > 0L) playerConnection.service.sleepTimer.startDuration(ms)
                            }
                        },
                    )

                    if (sleepTimerEnabled) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    playerConnection.service.sleepTimer.addDuration(5 * 60 * 1000L)
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "+5 min",
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    playerConnection.service.sleepTimer.clear()
                                    showSleepTimerDialog = false
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Stop timer",
                                    color = Color(0xFFFF5E57),
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            },
        )
    }

    LaunchedEffect(playbackState) {
        if (playbackState == STATE_READY) {
            while (isActive) {
                delay(100)
                position = playerConnection.player.currentPosition
                duration = playerConnection.player.duration
            }
        }
    }

    val dynamicQueuePeekHeight =
        if (showCodecOnPlayer) {
            88.dp
        } else {
            QueuePeekHeight
        }

    val isLandscapePlayer = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val dismissedBound =
        if (isLandscapePlayer) {
            dynamicQueuePeekHeight + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
        } else {
            0.dp
        }

    val queueSheetState = rememberBottomSheetState(
        dismissedBound = dismissedBound,
        expandedBound = state.expandedBound,
        collapsedBound = if (isLandscapePlayer) dismissedBound + 1.dp else 0.dp,
        initialAnchor = 1
    )

    val lyricsSheetState = rememberBottomSheetState(
        dismissedBound = 0.dp,
        expandedBound = state.expandedBound,
        collapsedBound = 0.dp,
        initialAnchor = 1
    )

    BackHandler(
        enabled =
            (!lyricsSheetState.isCollapsed && !lyricsSheetState.isDismissed) ||
                    (!queueSheetState.isCollapsed && !queueSheetState.isDismissed) ||
                    (!state.isCollapsed && !state.isDismissed)
    ) {
        when {
            !lyricsSheetState.isCollapsed && !lyricsSheetState.isDismissed -> lyricsSheetState.collapseSoft()
            !queueSheetState.isCollapsed && !queueSheetState.isDismissed -> queueSheetState.collapseSoft()
            !state.isCollapsed && !state.isDismissed -> state.collapseSoft()
        }
    }

    BottomSheet(
        state = state,
        modifier = modifier,
        backgroundColor = when (playerBackground) {
            PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT -> {
                val progress =
                    ((state.value - state.collapsedBound) / (state.expandedBound - state.collapsedBound))
                        .coerceIn(0f, 1f)

                val fadeProgress = if (progress < 0.2f) {
                    ((0.2f - progress) / 0.2f).coerceIn(0f, 1f)
                } else {
                    0f
                }

                MaterialTheme.colorScheme.surface.copy(alpha = 1f - fadeProgress)
            }

            else -> {
                val progress =
                    ((state.value - state.collapsedBound) / (state.expandedBound - state.collapsedBound))
                        .coerceIn(0f, 1f)

                val fadeProgress = if (progress < 0.2f) {
                    ((0.2f - progress) / 0.2f).coerceIn(0f, 1f)
                } else {
                    0f
                }

                if (useBlackBackground) {
                    Color.Black.copy(alpha = 1f - fadeProgress)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 1f - fadeProgress)
                }
            }
        },
        onDismiss = {
            playerConnection.service.stopAndClearPlayback()
        },
        collapsedContent = {
            MiniPlayer(
                position = position,
                duration = duration,
                pureBlack = pureBlack,
            )
        },
    ) {
        val onSliderValueChange: (Long) -> Unit = { sliderPosition = it }
        val onSliderValueChangeFinished: () -> Unit = {
            sliderPosition?.let {
                playerConnection.player.seekTo(it)
                position = it
            }
            sliderPosition = null
        }
        duration > 0L && duration != C.TIME_UNSET

        remember(queueWindows, currentWindowIndex) {
            queueWindows.getOrNull(currentWindowIndex + 1)?.mediaItem?.metadata
        }

        val enrichedMetadata = remember(mediaMetadata, currentSong) {
            val meta = mediaMetadata ?: return@remember null
            if (meta.album != null) return@remember meta
            val dbAlbum = currentSong?.album
            val dbAlbumId = currentSong?.song?.albumId
            when {
                dbAlbum != null -> meta.copy(
                    album = MediaMetadata.Album(id = dbAlbum.id, title = dbAlbum.title)
                )

                dbAlbumId != null -> meta.copy(
                    album = MediaMetadata.Album(
                        id = dbAlbumId,
                        title = currentSong?.song?.albumName.orEmpty()
                    )
                )

                else -> meta
            }
        }

        val controlsContent: @Composable ColumnScope.(MediaMetadata) -> Unit = { mediaMetadata ->
            PlayerControlsContent(
                mediaMetadata = mediaMetadata,
                playerDesignStyle = playerDesignStyle,
                sliderStyle = sliderStyle,
                playbackState = playbackState,
                isPlaying = isPlaying,
                isLoading = isLoading,
                repeatMode = repeatMode,
                canSkipPrevious = canSkipPrevious,
                canSkipNext = canSkipNext,
                textButtonColor = textButtonColor,
                iconButtonColor = iconButtonColor,
                textBackgroundColor = TextBackgroundColor,
                icBackgroundColor = icBackgroundColor,
                sliderPosition = sliderPosition,
                position = position,
                duration = duration,
                playerConnection = playerConnection,
                navController = navController,
                state = state,
                menuState = menuState,
                bottomSheetPageState = bottomSheetPageState,
                clipboardManager = clipboardManager,
                context = context,
                onSliderValueChange = onSliderValueChange,
                onSliderValueChangeFinished = onSliderValueChangeFinished,
            )
        }

        if (!state.isCollapsed) {
            PlayerBackground(
                playerBackground = playerBackground,
                mediaMetadata = mediaMetadata,
                gradientColors = gradientColors,
                disableBlur = disableBlur,
                playerCustomImageUri = playerCustomImageUri,
                playerCustomBlur = playerCustomBlur,
                playerCustomContrast = playerCustomContrast,
                playerCustomBrightness = playerCustomBrightness
            )
        }

// distance

        when (LocalConfiguration.current.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {
                if (playerDesignStyle == PlayerDesignStyle.V5) {
                    enrichedMetadata?.let { metadata ->
                        MetroPlayerContent(
                            mediaMetadata = metadata,
                            sliderPosition = sliderPosition,
                            positionMs = position,
                            durationMs = duration,
                            textColor = TextBackgroundColor,
                            liked = currentSongLiked,
                            playerConnection = playerConnection,
                            onToggleLike = playerConnection::toggleLike,
                            onExpandQueue = queueSheetState::expandSoft,
                            onMenuClick = {
                                menuState.show {
                                    PlayerMenu(
                                        mediaMetadata = metadata,
                                        navController = navController,
                                        playerBottomSheetState = state,
                                        onShowDetailsDialog = {
                                            bottomSheetPageState.show { ShowMediaInfo(metadata.id) }
                                        },
                                        onDismiss = menuState::dismiss,
                                        onShowLyrics = { lyricsSheetState.expandSoft() },
                                        onShowQueue = { queueSheetState.expandSoft() },
                                        onSleepTimer = { showSleepTimerDialog = true },
                                    )
                                }
                            },
                            context = context,
                            bottomPadding = dynamicQueuePeekHeight

                        )
                    }

                } else {
                    Row(
                        modifier =
                            Modifier
                                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                                .padding(bottom = queueSheetState.collapsedBound + 48.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.weight(1f),
                        ) {
                            val screenWidth = LocalConfiguration.current.screenWidthDp
                            val thumbnailSize = (screenWidth * 0.4).dp
                            Thumbnail(
                                sliderPositionProvider = { sliderPosition },
                                modifier = Modifier.size(thumbnailSize),
                                isPlayerExpanded = state.isExpanded
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .windowInsetsPadding(
                                        WindowInsets.systemBars.only(
                                            WindowInsetsSides.Top
                                        )
                                    ),
                        ) {
                            Spacer(Modifier.weight(1f))

                            enrichedMetadata?.let {
                                controlsContent(it)
                            }

                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            else -> {
                enrichedMetadata?.let { metadata ->
                    SpotifyPlayerContent(
                        mediaMetadata = metadata,
                        sliderPosition = sliderPosition,
                        onSliderPositionChange = { sliderPosition = it },
                        onSliderPositionChangeFinished = {
                            sliderPosition?.let { pos ->
                                playerConnection.player.seekTo(pos)
                                position = pos
                            }
                            sliderPosition = null
                        },
                        positionMs = position,
                        durationMs = duration,
                        textColor = TextBackgroundColor,
                        accentColor = MaterialTheme.colorScheme.primary,
                        cardTintColor = gradientColors.firstOrNull()?.copy(alpha = 0.45f)
                            ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                        liked = currentSongLiked,
                        repeatMode = repeatMode,
                        sleepTimerActive = sleepTimerEnabled,
                        playerConnection = playerConnection,
                        navController = navController,
                        onCollapse = state::collapseSoft,
                        onToggleLike = playerConnection::toggleLike,
                        onOpenSleepTimer = { showSleepTimerDialog = true },
                        onOpenLyrics = { lyricsSheetState.expandSoft() },
                        onExpandQueue = queueSheetState::expandSoft,
                        onMenuClick = {
                            menuState.show {
                                PlayerMenu(
                                    mediaMetadata = metadata,
                                    navController = navController,
                                    playerBottomSheetState = state,
                                    onShowDetailsDialog = {
                                        bottomSheetPageState.show { ShowMediaInfo(metadata.id) }
                                    },
                                    onDismiss = menuState::dismiss,
                                    onShowLyrics = { lyricsSheetState.expandSoft() },
                                    onShowQueue = { queueSheetState.expandSoft() },
                                    onSleepTimer = { showSleepTimerDialog = true },
                                )
                            }
                        },
                        context = context,
                    )
                }
            }
        }

        val queueOnBackgroundColor =
            if (useBlackBackground) Color.White else MaterialTheme.colorScheme.onSurface
        val queueSurfaceColor =
            if (useBlackBackground) Color.Black else MaterialTheme.colorScheme.surface

        val (_, _) = when (playerButtonsStyle) {
            PlayerButtonsStyle.DEFAULT -> Pair(queueOnBackgroundColor, queueSurfaceColor)
            PlayerButtonsStyle.SECONDARY -> Pair(
                MaterialTheme.colorScheme.secondary,
                MaterialTheme.colorScheme.onSecondary
            )
        }

        Queue(
            state = queueSheetState,
            playerBottomSheetState = state,
            navController = navController,
            backgroundColor =
                if (useBlackBackground) {
                    Color.Black
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
            onBackgroundColor = queueOnBackgroundColor,
            TextBackgroundColor = TextBackgroundColor,
            textButtonColor = textButtonColor,
            iconButtonColor = iconButtonColor,
            onShowLyrics = { lyricsSheetState.expandSoft() },
            pureBlack = pureBlack,
            showCollapsedBar = isLandscapePlayer,
        )

        mediaMetadata?.let { metadata ->
            BottomSheet(
                state = lyricsSheetState,
                backgroundColor = Color.Unspecified,
                onDismiss = { /* Optional dismiss action */ },
                collapsedContent = {
                }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            MaterialTheme.colorScheme.surface.copy(
                                alpha = lyricsSheetState.progress.coerceIn(0f, 1f)
                            )
                        )
                ) {
                    LyricsScreen(
                        mediaMetadata = metadata,
                        onBackClick = { lyricsSheetState.collapseSoft() },
                        navController = navController
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetroPlayerContent(
    mediaMetadata: MediaMetadata,
    sliderPosition: Long?,
    positionMs: Long,
    durationMs: Long,
    textColor: Color,
    liked: Boolean,
    playerConnection: com.fluxmusic.app.playback.PlayerConnection,
    onToggleLike: () -> Unit,
    onExpandQueue: () -> Unit,
    onMenuClick: () -> Unit,
    context: Context,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val playbackState by playerConnection.playbackState.collectAsState()
    val isLoading = playbackState == STATE_BUFFERING
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(
                WindowInsets.systemBars.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                )
            )
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 24.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Now Playing",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                color = textColor.copy(alpha = 0.7f)
            )
            Text(
                text = mediaMetadata.album?.title ?: "Playing from Library",
                style = MaterialTheme.typography.bodyMedium,
                color = textColor.copy(alpha = 0.5f),
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            coil3.compose.AsyncImage(
                model = mediaMetadata.thumbnailUrl?.toHighResThumbnail(),
                contentDescription = "Album Art",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = com.fluxmusic.app.constants.PlayerHorizontalPadding)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mediaMetadata.title ?: "Unknown",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = textColor,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = mediaMetadata.artists.joinToString { it.name },
                        style = MaterialTheme.typography.bodyMedium,
                        color = textColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    onClick = {
                        val intent = android.content.Intent().apply {
                            action = android.content.Intent.ACTION_SEND; type =
                            "text/plain"; putExtra(
                            android.content.Intent.EXTRA_TEXT,
                            "https://music.youtube.com/watch?v=${mediaMetadata.id}"
                        )
                        }; context.startActivity(android.content.Intent.createChooser(intent, null))
                    },
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color.White,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(R.drawable.share),
                            contentDescription = "Share",
                            tint = Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    onClick = onToggleLike,
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color.White,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(if (liked) R.drawable.favorite else R.drawable.favorite_border),
                            contentDescription = "Like",
                            tint = if (liked) MaterialTheme.colorScheme.error else Color.Black,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            val displayPositionMs = sliderPosition ?: positionMs
            StyledPlaybackSlider(
                sliderStyle = SliderStyle.Wavy,
                value = (displayPositionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(
                    0f,
                    1f
                ),
                valueRange = 0f..1f,
                onValueChange = { fraction -> playerConnection.player.seekTo((durationMs * fraction).toLong()) },
                onValueChangeFinished = {},
                activeColor = textColor,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .offset(y = (-8).dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = com.fluxmusic.app.utils.makeTimeString(displayPositionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.7f)
                )
                Text(
                    text = if (durationMs != C.TIME_UNSET) com.fluxmusic.app.utils.makeTimeString(
                        durationMs
                    ) else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = textColor.copy(alpha = 0.7f)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            val playInteractionSource =
                androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val isPlayPressed by playInteractionSource.collectIsPressedAsState()
            val sideButtonWidth by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (isPlayPressed) 48.dp else 64.dp,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.6f,
                    stiffness = 400f
                ),
                label = "SideWidth"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = playerConnection::seekToPrevious,
                    shape = RoundedCornerShape(50),
                    color = textColor.copy(alpha = 0.08f),
                    modifier = Modifier
                        .width(sideButtonWidth)
                        .height(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.skip_previous),
                            contentDescription = "Previous",
                            tint = textColor.copy(alpha = if (canSkipPrevious) 1f else 0.4f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
                Surface(
                    onClick = {
                        if (playbackState == androidx.media3.common.Player.STATE_ENDED) {
                            playerConnection.player.seekTo(
                                0,
                                0
                            ); playerConnection.player.playWhenReady = true
                        } else playerConnection.player.togglePlayPause()
                    },
                    shape = RoundedCornerShape(50),
                    color = Color.Transparent,
                    interactionSource = playInteractionSource,
                    modifier = Modifier
                        .weight(1f)
                        .height(72.dp)
                ) {
                    val isPlayPressed by playInteractionSource.collectIsPressedAsState()
                    val playScale by androidx.compose.animation.core.animateFloatAsState(
                        targetValue = if (isPlayPressed) 0.93f else 1f,
                        animationSpec = androidx.compose.animation.core.spring(
                            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                        ),
                        label = "playPillScale"
                    )
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(
                                        androidx.compose.ui.graphics.Color(0xFF3B82F6),
                                        androidx.compose.ui.graphics.Color(0xFF1D4ED8)
                                    )
                                )
                            )
                    ) {
                        if (isLoading) com.fluxmusic.app.ui.component.FluxMusixLoader(size = 24.dp)
                        else {
                            Icon(
                                painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                contentDescription = "Play",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPlaying) "Pause" else "Play",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White
                            )
                        }
                    }
                }
                Surface(
                    onClick = playerConnection::seekToNext,
                    shape = RoundedCornerShape(50),
                    color = textColor.copy(alpha = 0.08f),
                    modifier = Modifier
                        .width(sideButtonWidth)
                        .height(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.skip_next),
                            contentDescription = "Next",
                            tint = textColor.copy(alpha = if (canSkipNext) 1f else 0.4f),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(72.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpotifyPlayerContent(
    mediaMetadata: MediaMetadata,
    sliderPosition: Long?,
    onSliderPositionChange: (Long) -> Unit,
    onSliderPositionChangeFinished: () -> Unit,
    positionMs: Long,
    durationMs: Long,
    textColor: Color,
    accentColor: Color,
    cardTintColor: Color,
    liked: Boolean,
    repeatMode: Int,
    sleepTimerActive: Boolean,
    playerConnection: com.fluxmusic.app.playback.PlayerConnection,
    navController: NavController,
    onCollapse: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenLyrics: () -> Unit,
    onExpandQueue: () -> Unit,
    onMenuClick: () -> Unit,
    context: Context,
) {
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val playbackState by playerConnection.playbackState.collectAsState()
    val isLoading = playbackState == STATE_BUFFERING
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()

    var statusBannerText by remember { mutableStateOf<String?>(null) }
    var statusBannerSeq by remember { mutableIntStateOf(0) }
    var showConnectSheet by remember { mutableStateOf(false) }
    var isBluetoothOutputActive by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // Live lyrics state & auto-fetch without tapping
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    LaunchedEffect(mediaMetadata.id, currentLyrics) {
        if (currentLyrics == null) {
            delay(350)
            withContext(Dispatchers.IO) {
                try {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        com.fluxmusic.app.di.LyricsHelperEntryPoint::class.java
                    )
                    val fetched = entryPoint.lyricsHelper().getLyrics(mediaMetadata)
                    playerConnection.database.query {
                        upsert(LyricsEntity(mediaMetadata.id, fetched))
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    val parsedLyricsEntries = remember(currentLyrics?.lyrics) {
        val raw = currentLyrics?.lyrics
        if (raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            emptyList()
        } else if (LyricsUtils.isTtml(raw)) {
            LyricsUtils.parseTtml(raw, (durationMs / 1000L).toInt().takeIf { it > 0 })
                .filter { it.text.isNotBlank() }
        } else if (raw.contains("[")) {
            LyricsUtils.parseLyrics(raw).filter { it.text.isNotBlank() }
        } else {
            emptyList()
        }
    }

    val plainLyricsLines = remember(currentLyrics?.lyrics, parsedLyricsEntries) {
        val raw = currentLyrics?.lyrics
        if (parsedLyricsEntries.isNotEmpty() || raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            emptyList()
        } else {
            raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        }
    }

    val activeLyricIndex = remember(parsedLyricsEntries, positionMs) {
        if (parsedLyricsEntries.isEmpty()) -1
        else LyricsUtils.findCurrentLineIndex(parsedLyricsEntries, positionMs)
    }

    // Resolve artist profile photos & follow state for About the Artist + Credits
    var artistThumbnails by remember(mediaMetadata.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var artistFollowed by remember(mediaMetadata.id) { mutableStateOf<Map<String, Boolean>>(emptyMap()) }

    LaunchedEffect(mediaMetadata.id) {
        withContext(Dispatchers.IO) {
            val thumbs = mutableMapOf<String, String>()
            val followed = mutableMapOf<String, Boolean>()
            mediaMetadata.artists.forEach { artist ->
                val key = artist.id ?: artist.name
                val dbArtist = artist.id?.let { playerConnection.database.getArtistById(it) }
                    ?: playerConnection.database.artistByName(artist.name)
                if (dbArtist?.bookmarkedAt != null) {
                    followed[key] = true
                }
                val knownThumb = artist.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: dbArtist?.thumbnailUrl?.takeIf { it.isNotBlank() }
                if (knownThumb != null) {
                    thumbs[key] = knownThumb
                } else if (!artist.id.isNullOrBlank()) {
                    val fetchedThumb = runCatching {
                        YouTube.artist(artist.id).getOrNull()?.artist?.thumbnail
                    }.getOrNull()
                    if (!fetchedThumb.isNullOrBlank()) {
                        thumbs[key] = fetchedThumb
                        if (dbArtist != null) {
                            playerConnection.database.query {
                                update(dbArtist.copy(thumbnailUrl = fetchedThumb))
                            }
                        }
                    }
                }
            }
            artistThumbnails = thumbs
            artistFollowed = followed
        }
    }

    LaunchedEffect(statusBannerSeq) {
        if (statusBannerSeq > 0) {
            kotlinx.coroutines.delay(1800)
            statusBannerText = null
        }
    }

    fun showStatus(msg: String) {
        statusBannerText = msg
        statusBannerSeq += 1
    }

    val scrollState = rememberScrollState()
    val artScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.94f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessLow
        ),
        label = "spotifyArtScale"
    )
    val likeScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (liked) 1.15f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "spotifyLikeScale"
    )
    val playInteractionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val isPlayPressed by playInteractionSource.collectIsPressedAsState()
    val playScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isPlayPressed) 0.90f else 1f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "spotifyPlayScale"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            // Sticky Spotify-style Top Bar: [Chevron Down] [Playing from ...] [3-dots]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(
                        painter = painterResource(R.drawable.expand_more),
                        contentDescription = "Collapse player",
                        tint = textColor,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "PLAYING FROM",
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.65f),
                        maxLines = 1
                    )
                    Text(
                        text = queueTitle?.takeIf { it.isNotBlank() }
                            ?: mediaMetadata.album?.title?.takeIf { it.isNotBlank() }
                            ?: "FluxMusix",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = textColor,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onMenuClick) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = "More options",
                        tint = textColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Scrollable Player Body + Lyrics Preview & Artist Cards
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 24.dp)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(4.dp))

                // Album Artwork with swipe left/right to skip
                var dragAccum by remember { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .graphicsLayer {
                            scaleX = artScale
                            scaleY = artScale
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .pointerInput(mediaMetadata.id) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragAccum < -120f && canSkipNext) {
                                        playerConnection.seekToNext()
                                        showStatus("Skipped to next")
                                    } else if (dragAccum > 120f && canSkipPrevious) {
                                        playerConnection.seekToPrevious()
                                        showStatus("Previous track")
                                    }
                                    dragAccum = 0f
                                },
                                onDragCancel = { dragAccum = 0f },
                                onHorizontalDrag = { _, dragAmount -> dragAccum += dragAmount }
                            )
                        }
                ) {
                    coil3.compose.AsyncImage(
                        model = mediaMetadata.thumbnailUrl?.toHighResThumbnail(),
                        contentDescription = "Album Art",
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Live current synced lyric line with smooth vertical slide-up transition
                val liveLineText = parsedLyricsEntries.getOrNull(activeLyricIndex)?.text.orEmpty()
                if (liveLineText.isNotBlank()) {
                    AnimatedContent(
                        targetState = liveLineText,
                        transitionSpec = {
                            (slideInVertically(animationSpec = tween(280)) { it / 2 } + fadeIn(tween(260))) togetherWith
                                (slideOutVertically(animationSpec = tween(220)) { -it / 2 } + fadeOut(tween(200)))
                        },
                        label = "liveLyricSlideUp",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenLyrics() }
                            .padding(bottom = 14.dp)
                    ) { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = textColor.copy(alpha = 0.94f),
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Track Title, Artist & Spotify-style (+) / (✓) Like Circle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaMetadata.title ?: "Unknown",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = textColor,
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val artistText = mediaMetadata.artists.joinToString { it.name }.ifBlank { "Unknown Artist" }
                        Text(
                            text = artistText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor.copy(alpha = 0.72f),
                            maxLines = 1,
                            modifier = Modifier
                                .basicMarquee()
                                .clickable {
                                    mediaMetadata.artists.firstOrNull()?.id?.let { artistId ->
                                        onCollapse()
                                        navController.navigate("artist/$artistId")
                                    }
                                }
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .graphicsLayer {
                                scaleX = likeScale
                                scaleY = likeScale
                            }
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(if (liked) accentColor else Color.Transparent)
                            .clickable {
                                onToggleLike()
                                showStatus(if (liked) "Removed from Liked Songs" else "Added to Liked Songs")
                            }
                    ) {
                        Icon(
                            painter = painterResource(if (liked) R.drawable.check else R.drawable.add_circle),
                            contentDescription = if (liked) "Liked" else "Like",
                            tint = if (liked) Color.White else textColor,
                            modifier = Modifier.size(if (liked) 22.dp else 32.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Minimal Thumb-Free Pill Seekbar
                val displayPos = (sliderPosition ?: positionMs).coerceAtLeast(0L)
                val safeDuration = durationMs.coerceAtLeast(1L)
                MinimalPillSeekBar(
                    progress = (displayPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                    onScrub = { frac -> onSliderPositionChange((frac * safeDuration).toLong()) },
                    onScrubFinished = onSliderPositionChangeFinished,
                    activeColor = textColor.copy(alpha = 0.90f),
                    inactiveColor = textColor.copy(alpha = 0.22f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = makeTimeString(displayPos),
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor.copy(alpha = 0.72f)
                    )
                    Text(
                        text = makeTimeString(durationMs.coerceAtLeast(0L)),
                        style = MaterialTheme.typography.labelMedium,
                        color = textColor.copy(alpha = 0.72f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Primary Spotify Transport Row: Shuffle | Prev | White Circle Play/Pause | Next | Sleep Timer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Shuffle with active dot
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                val nextState = !shuffleModeEnabled
                                playerConnection.player.shuffleModeEnabled = nextState
                                showStatus(if (nextState) "Shuffle On" else "Shuffle Off")
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.shuffle),
                                contentDescription = "Shuffle",
                                tint = if (shuffleModeEnabled) accentColor else textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(if (shuffleModeEnabled) accentColor else Color.Transparent)
                        )
                    }

                    // Previous
                    IconButton(
                        onClick = { playerConnection.seekToPrevious() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_previous),
                            contentDescription = "Previous",
                            tint = textColor.copy(alpha = if (canSkipPrevious) 1f else 0.45f),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    // Large White Circular Spotify Play / Pause
                    Surface(
                        onClick = {
                            if (playbackState == androidx.media3.common.Player.STATE_ENDED) {
                                playerConnection.player.seekTo(0, 0)
                                playerConnection.player.playWhenReady = true
                            } else {
                                playerConnection.player.togglePlayPause()
                            }
                        },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = Color.White,
                        interactionSource = playInteractionSource,
                        modifier = Modifier
                            .size(68.dp)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            if (isLoading) {
                                com.fluxmusic.app.ui.component.FluxMusixLoader(size = 26.dp)
                            } else {
                                Icon(
                                    painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    }

                    // Next
                    IconButton(
                        onClick = { playerConnection.seekToNext() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_next),
                            contentDescription = "Next",
                            tint = textColor.copy(alpha = if (canSkipNext) 1f else 0.45f),
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    // Sleep Timer
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(onClick = onOpenSleepTimer) {
                            Icon(
                                painter = painterResource(R.drawable.timer),
                                contentDescription = "Sleep timer",
                                tint = if (sleepTimerActive) accentColor else textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(if (sleepTimerActive) accentColor else Color.Transparent)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Bottom Utility Row: [Connect / Volume]  ...  [Repeat] [Share] [Queue]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showConnectSheet = true }) {
                        Icon(
                            painter = painterResource(
                                if (isBluetoothOutputActive) R.drawable.bluetooth else R.drawable.connect_devices
                            ),
                            contentDescription = if (isBluetoothOutputActive) "Bluetooth audio connected" else "Connect to a device",
                            tint = if (isBluetoothOutputActive) MaterialTheme.colorScheme.primary else textColor.copy(alpha = 0.88f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = {
                            val nextMode = when (repeatMode) {
                                REPEAT_MODE_OFF -> REPEAT_MODE_ALL
                                REPEAT_MODE_ALL -> REPEAT_MODE_ONE
                                else -> REPEAT_MODE_OFF
                            }
                            playerConnection.player.repeatMode = nextMode
                            showStatus(
                                when (nextMode) {
                                    REPEAT_MODE_ALL -> "Repeat All"
                                    REPEAT_MODE_ONE -> "Repeat One"
                                    else -> "Repeat Off"
                                }
                            )
                        }
                    ) {
                        Icon(
                            painter = painterResource(
                                when (repeatMode) {
                                    REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                                    REPEAT_MODE_ALL -> R.drawable.repeat_on
                                    else -> R.drawable.repeat
                                }
                            ),
                            contentDescription = "Repeat",
                            tint = if (repeatMode != REPEAT_MODE_OFF) accentColor else textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, null))
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.share),
                            contentDescription = "Share",
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(onClick = onExpandQueue) {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = "Queue",
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Scrollable Lyrics Preview Card (Spotify-style, live without tapping)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardTintColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenLyrics() }
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text(
                            text = "Lyrics preview",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        when {
                            parsedLyricsEntries.isNotEmpty() -> {
                                val startIdx = (activeLyricIndex - 1).coerceAtLeast(0)
                                val previewSlice = parsedLyricsEntries.drop(startIdx).take(5)
                                AnimatedContent(
                                    targetState = startIdx,
                                    transitionSpec = {
                                        (slideInVertically(animationSpec = tween(320)) { it / 4 } + fadeIn(tween(280))) togetherWith
                                            (slideOutVertically(animationSpec = tween(240)) { -it / 4 } + fadeOut(tween(200)))
                                    },
                                    label = "lyricsPreviewSlide"
                                ) { sliceStart ->
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        parsedLyricsEntries.drop(sliceStart).take(5).forEachIndexed { offset, entry ->
                                            val absoluteIdx = sliceStart + offset
                                            val isCurrent = absoluteIdx == activeLyricIndex
                                            val lineColor by androidx.compose.animation.animateColorAsState(
                                                targetValue = if (isCurrent) Color.White else Color.White.copy(alpha = 0.56f),
                                                animationSpec = tween(260),
                                                label = "previewLineColor"
                                            )
                                            val lineScale by androidx.compose.animation.core.animateFloatAsState(
                                                targetValue = if (isCurrent) 1.06f else 0.98f,
                                                animationSpec = tween(280),
                                                label = "previewLineScale"
                                            )
                                            Text(
                                                text = entry.text.ifBlank { "♪" },
                                                fontSize = if (isCurrent) 21.sp else 16.sp,
                                                lineHeight = if (isCurrent) 27.sp else 22.sp,
                                                fontWeight = if (isCurrent) androidx.compose.ui.text.font.FontWeight.ExtraBold else androidx.compose.ui.text.font.FontWeight.SemiBold,
                                                color = lineColor,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = if (isCurrent) 6.dp else 3.dp)
                                                    .graphicsLayer {
                                                        scaleX = lineScale
                                                        scaleY = lineScale
                                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                                    }
                                            )
                                        }
                                    }
                                }
                            }
                            plainLyricsLines.isNotEmpty() -> {
                                plainLyricsLines.take(5).forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                        color = Color.White.copy(alpha = 0.90f),
                                        modifier = Modifier.padding(vertical = 4.dp)
                                    )
                                }
                            }
                            currentLyrics?.lyrics == LyricsEntity.LYRICS_NOT_FOUND -> {
                                Text(
                                    text = "Lyrics aren't available for this track yet.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                            else -> {
                                Text(
                                    text = "Loading lyrics...",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            onClick = onOpenLyrics,
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White
                        ) {
                            Text(
                                text = "Show lyrics",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                color = Color.Black,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                // Scrollable About the Artist Card (Spotify-style with Artist Image)
                mediaMetadata.artists.firstOrNull()?.let { primaryArtist ->
                    val primaryKey = primaryArtist.id ?: primaryArtist.name
                    val primaryImageUrl = artistThumbnails[primaryKey] ?: mediaMetadata.thumbnailUrl
                    val isFollowingPrimary = artistFollowed[primaryKey] == true

                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1A1B20),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                primaryArtist.id?.let { artistId ->
                                    onCollapse()
                                    navController.navigate("artist/$artistId")
                                }
                            }
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .background(Color(0xFF23252C))
                            ) {
                                AsyncImage(
                                    model = primaryImageUrl,
                                    contentDescription = primaryArtist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Black.copy(alpha = 0.55f),
                                                    Color.Transparent,
                                                    Color.Black.copy(alpha = 0.65f)
                                                )
                                            )
                                        )
                                )
                                Text(
                                    text = "About the artist",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(16.dp)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = primaryArtist.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Artist",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White.copy(alpha = 0.68f)
                                    )
                                }
                                if (primaryArtist.id != null) {
                                    OutlinedButton(
                                        onClick = {
                                            onCollapse()
                                            navController.navigate("artist/${primaryArtist.id}")
                                        },
                                        shape = RoundedCornerShape(20.dp)
                                    ) {
                                        Text(
                                            text = if (isFollowingPrimary) "Following" else "View Artist",
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Scrollable Credits Card (Spotify-style with Profile Images & Follow button)
                if (mediaMetadata.artists.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF1A1B20),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Credits",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "${mediaMetadata.artists.size} ${if (mediaMetadata.artists.size == 1) "Artist" else "Artists"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = accentColor
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            mediaMetadata.artists.forEachIndexed { idx, artist ->
                                val key = artist.id ?: artist.name
                                val photoUrl = artistThumbnails[key]
                                val isFollowing = artistFollowed[key] == true

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = artist.id != null) {
                                            artist.id?.let { artistId ->
                                                onCollapse()
                                                navController.navigate("artist/$artistId")
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF2B2D36))
                                    ) {
                                        if (!photoUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = photoUrl,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(
                                                text = artist.name.take(1).uppercase(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                                color = Color.White.copy(alpha = 0.85f)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (idx == 0) "Main Artist" else "Main Artist",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    OutlinedButton(
                                        onClick = {
                                            val nextState = !isFollowing
                                            artistFollowed = artistFollowed.toMutableMap().apply {
                                                put(key, nextState)
                                            }
                                            showStatus(if (nextState) "Following ${artist.name}" else "Unfollowed ${artist.name}")
                                            coroutineScope.launch(Dispatchers.IO) {
                                                val artistId = artist.id ?: return@launch
                                                val existing = playerConnection.database.getArtistById(artistId)
                                                playerConnection.database.query {
                                                    if (existing != null) {
                                                        update(
                                                            existing.copy(
                                                                thumbnailUrl = photoUrl ?: existing.thumbnailUrl,
                                                                bookmarkedAt = if (nextState) LocalDateTime.now() else null
                                                            )
                                                        )
                                                    } else {
                                                        insert(
                                                            ArtistEntity(
                                                                id = artistId,
                                                                name = artist.name,
                                                                thumbnailUrl = photoUrl,
                                                                bookmarkedAt = if (nextState) LocalDateTime.now() else null
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (isFollowing) "Following" else "Follow",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                            color = if (isFollowing) accentColor else Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(36.dp))
            }
        }

        // Animated Feedback Toast Pill ("Shuffle On", "Shuffle Off", "Repeat One", etc.)
        androidx.compose.animation.AnimatedVisibility(
            visible = statusBannerText != null,
            enter = fadeIn() + androidx.compose.animation.slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + androidx.compose.animation.slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
                .padding(bottom = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                shadowElevation = 6.dp
            ) {
                Text(
                    text = statusBannerText.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

    // Animated 8D Spatial Audio earphones recommendation overlay (triggered on OFF -> ON)
    val isEightDEnabled by playerConnection.isEightDEnabled.collectAsState()
    var prevEightDState by remember { mutableStateOf(isEightDEnabled) }
    var showEightDOverlay by remember { mutableStateOf(false) }

    LaunchedEffect(isEightDEnabled) {
        if (isEightDEnabled && !prevEightDState) {
            showEightDOverlay = true
        }
        prevEightDState = isEightDEnabled
    }

    LaunchedEffect(showEightDOverlay) {
        if (showEightDOverlay) {
            delay(3200L)
            showEightDOverlay = false
        }
    }

    // Keep 8D spatial cues automatically tuned to current audio output (headphones vs speaker)
    val playerAudioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }
    DisposableEffect(playerAudioManager) {
        val syncCues = {
            val devices = AudioOutputHelper.listOutputDevices(context, playerAudioManager)
            val active = devices.firstOrNull { it.isActive }
            isBluetoothOutputActive = active?.kind == AudioOutputHelper.OutputKind.BLUETOOTH
            playerConnection.setEightDSpatialCues(active?.kind != AudioOutputHelper.OutputKind.SPEAKER)
        }
        syncCues()
        val cb = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) { syncCues() }
            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) { syncCues() }
        }
        playerAudioManager.registerAudioDeviceCallback(cb, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose {
            runCatching { playerAudioManager.unregisterAudioDeviceCallback(cb) }
        }
    }

    AnimatedVisibility(
        visible = showEightDOverlay,
        enter = fadeIn(tween(260)) + scaleIn(
            initialScale = 0.86f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        ),
        exit = fadeOut(tween(300)) + scaleOut(targetScale = 0.94f, animationSpec = tween(260)),
        modifier = Modifier.fillMaxSize()
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "eightD_overlay")
        val glowAlpha by infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.75f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "eightD_glow"
        )
        val tiltAngle by animateFloatAsState(
            targetValue = if (showEightDOverlay) -1.8f else -6f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            ),
            label = "eightD_tilt"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                    onClick = { showEightDOverlay = false }
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                border = BorderStroke(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = glowAlpha),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = glowAlpha * 0.8f),
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        )
                    )
                ),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .padding(horizontal = 28.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        rotationZ = tiltAngle
                    }
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(horizontal = 26.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.waves),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "8D SPATIAL AUDIO",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "BETA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Text(
                        text = "We recommend using earphones while using this feature",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        lineHeight = 30.sp
                    )

                    Text(
                        text = "Dynamic spatial orbit adapts live to every beat and drop",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    }

    // Connect / Audio Output Bottom Sheet with dynamic AudioManager output detection & in-app switching
    if (showConnectSheet) {
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }
        val maxVol = remember { audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        var currentVol by remember {
            mutableFloatStateOf(audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat())
        }
        var selectedDeviceId by remember { mutableStateOf<Int?>(null) }
        var btPermVersion by remember { mutableIntStateOf(0) }
        var outputDevices by remember {
            mutableStateOf(AudioOutputHelper.listOutputDevices(context, audioManager, selectedDeviceId))
        }

        val btPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) {
            btPermVersion++
        }

        LaunchedEffect(showConnectSheet, btPermVersion) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                !AudioOutputHelper.hasBluetoothConnectPermission(context)
            ) {
                runCatching { btPermissionLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT) }
            }
            outputDevices = AudioOutputHelper.listOutputDevices(context, audioManager, selectedDeviceId)
            currentVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
        }

        DisposableEffect(audioManager, selectedDeviceId, btPermVersion) {
            val refresh = {
                outputDevices = AudioOutputHelper.listOutputDevices(context, audioManager, selectedDeviceId)
                currentVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
            }
            refresh()
            val callback = object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) { refresh() }
                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) { refresh() }
            }
            audioManager.registerAudioDeviceCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
            onDispose {
                runCatching { audioManager.unregisterAudioDeviceCallback(callback) }
            }
        }

        val activeDevice = outputDevices.firstOrNull { it.isActive } ?: outputDevices.firstOrNull()

        ModalBottomSheet(
            onDismissRequest = { showConnectSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom))
            ) {
                Text(
                    text = "Connect & Audio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Current active output highlight card
                if (activeDevice != null) {
                    val activeIcon = when (activeDevice.kind) {
                        AudioOutputHelper.OutputKind.BLUETOOTH -> R.drawable.bluetooth
                        AudioOutputHelper.OutputKind.WIRED,
                        AudioOutputHelper.OutputKind.USB -> R.drawable.connect_devices
                        AudioOutputHelper.OutputKind.SPEAKER -> R.drawable.volume_up
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeDevice.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${activeDevice.category} • ${mediaMetadata.title ?: "Playing"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                painter = painterResource(activeIcon),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Selectable connected output devices list (switchable inside app)
                if (outputDevices.size > 1) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Select Output Device",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        outputDevices.forEach { device ->
                            val devIcon = when (device.kind) {
                                AudioOutputHelper.OutputKind.BLUETOOTH -> R.drawable.bluetooth
                                AudioOutputHelper.OutputKind.WIRED,
                                AudioOutputHelper.OutputKind.USB -> R.drawable.connect_devices
                                AudioOutputHelper.OutputKind.SPEAKER -> R.drawable.volume_up
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (device.isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedDeviceId = device.id
                                        playerConnection.setPreferredAudioOutput(device.deviceInfo)
                                        AudioOutputHelper.selectOutputDevice(audioManager, device)
                                        playerConnection.setEightDSpatialCues(device.kind != AudioOutputHelper.OutputKind.SPEAKER)
                                        outputDevices = AudioOutputHelper.listOutputDevices(context, audioManager, device.id)
                                        currentVol = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(devIcon),
                                        contentDescription = null,
                                        tint = if (device.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = device.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (device.isActive) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                                            color = if (device.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = device.category,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (device.isActive) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Media Volume",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${((currentVol / maxVol) * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = currentVol,
                    valueRange = 0f..maxVol.toFloat(),
                    onValueChange = { v ->
                        currentVol = v
                        audioManager.setStreamVolume(
                            android.media.AudioManager.STREAM_MUSIC,
                            v.toInt().coerceIn(0, maxVol),
                            0
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                val isBoostEnabled by playerConnection.isSoundBoostEnabled.collectAsState()
                val boostPercent by playerConnection.soundBoostPercent.collectAsState()
                val boostDb = if (isBoostEnabled) (boostPercent / 100f) * 10f else 0f

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sound Booster",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isBoostEnabled) {
                                        String.format(java.util.Locale.US, "+%.1f dB (limiter protected)", boostDb)
                                    } else {
                                        "Soft-limited loudness boost"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isBoostEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isBoostEnabled,
                                onCheckedChange = { playerConnection.setSoundBoostEnabled(it) }
                            )
                        }

                        if (isBoostEnabled) {
                            Slider(
                                value = boostPercent,
                                valueRange = 0f..100f,
                                onValueChange = { playerConnection.setSoundBoostPercent(it) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                FilledTonalButton(
                    onClick = {
                        showConnectSheet = false
                        try {
                            context.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        } catch (_: Exception) {}
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.bluetooth),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Find Bluetooth devices")
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}



@Composable
private fun SleepTimerWheelPicker(
    hours: Int,
    minutes: Int,
    seconds: Int,
    onHoursChange: (Int) -> Unit,
    onMinutesChange: (Int) -> Unit,
    onSecondsChange: (Int) -> Unit,
    onUserDraggingChange: (Boolean) -> Unit = {},
) {
    val hourValues = remember { (0..23).toList() }
    val minSecValues = remember { (0..59).toList() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Text("HH", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
            Text("MM", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
            Text("SS", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1C1E))
                .padding(horizontal = 8.dp)
        ) {
            // Center selection highlight bar (matching wheel picker reference)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF2C2C2E))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                SleepTimerWheelColumn(
                    values = hourValues,
                    selectedValue = hours,
                    onValueSelected = onHoursChange,
                    onDraggingChange = onUserDraggingChange,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = ":",
                    fontSize = 22.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                SleepTimerWheelColumn(
                    values = minSecValues,
                    selectedValue = minutes,
                    onValueSelected = onMinutesChange,
                    onDraggingChange = onUserDraggingChange,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = ":",
                    fontSize = 22.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                SleepTimerWheelColumn(
                    values = minSecValues,
                    selectedValue = seconds,
                    onValueSelected = onSecondsChange,
                    onDraggingChange = onUserDraggingChange,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SleepTimerWheelColumn(
    values: List<Int>,
    selectedValue: Int,
    onValueSelected: (Int) -> Unit,
    onDraggingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val itemHeight = 40.dp
    val initialIndex = values.indexOf(selectedValue).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val isUserDragging by listState.interactionSource.collectIsDraggedAsState()
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var hasPendingUserScroll by remember { mutableStateOf(false) }

    val centeredIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: listState.firstVisibleItemIndex
        }
    }

    LaunchedEffect(isUserDragging) {
        onDraggingChange(isUserDragging)
        if (isUserDragging) {
            hasPendingUserScroll = true
        }
    }

    // Smoothly auto-rotate backwards towards 00:00:00 (or forward on +5 min) without cancelling mid-scroll
    LaunchedEffect(selectedValue) {
        if (!isUserDragging && !hasPendingUserScroll) {
            val targetIdx = values.indexOf(selectedValue).coerceAtLeast(0)
            if (targetIdx != centeredIndex) {
                isProgrammaticScroll = true
                try {
                    listState.animateScrollToItem(targetIdx)
                } finally {
                    isProgrammaticScroll = false
                }
            }
        }
    }

    // Only notify parent when the user dragged or tapped the wheel — never during countdown ticks
    LaunchedEffect(centeredIndex, listState.isScrollInProgress, isUserDragging) {
        if (hasPendingUserScroll && !isProgrammaticScroll) {
            values.getOrNull(centeredIndex)?.let { v ->
                if (v != selectedValue) onValueSelected(v)
            }
            if (!isUserDragging && !listState.isScrollInProgress) {
                hasPendingUserScroll = false
            }
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.height(200.dp)
    ) {
        items(values.size) { index ->
            val distance = abs(index - centeredIndex)
            val isSelected = distance == 0
            val alpha = when (distance) {
                0 -> 1f
                1 -> 0.55f
                else -> 0.25f
            }
            val fontSize = if (isSelected) 24.sp else 18.sp

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clickable {
                        hasPendingUserScroll = true
                        scope.launch {
                            listState.animateScrollToItem(index)
                        }
                    }
            ) {
                Text(
                    text = String.format("%02d", values[index]),
                    fontSize = fontSize,
                    fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                    color = Color.White.copy(alpha = alpha)
                )
            }
        }
    }
}


@Composable
internal fun MinimalPillSeekBar(
    progress: Float,
    onScrub: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    activeColor: Color = Color.White.copy(alpha = 0.88f),
    inactiveColor: Color = Color.White.copy(alpha = 0.22f),
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val clamped = progress.coerceIn(0f, 1f)

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .height(24.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                    onScrub(frac)
                    onScrubFinished()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { onScrubFinished() },
                    onDragCancel = { onScrubFinished() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        onScrub(frac)
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(inactiveColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(3.dp))
                    .background(activeColor)
            )
        }
    }
}
