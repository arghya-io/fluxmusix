/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.ui.player

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player.STATE_READY
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.fluxmusic.app.LocalDatabase
import com.fluxmusic.app.LocalPlayerConnection
import com.fluxmusic.app.R
import com.fluxmusic.app.db.entities.LyricsEntity
import com.fluxmusic.app.lyrics.LyricsEntry
import com.fluxmusic.app.lyrics.LyricsUtils
import com.fluxmusic.app.models.MediaMetadata
import com.fluxmusic.app.ui.component.LocalMenuState
import com.fluxmusic.app.ui.menu.LyricsMenu
import com.fluxmusic.app.utils.makeTimeString
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import com.fluxmusic.app.ui.component.LyricsGlassStyle
import com.fluxmusic.app.ui.component.LyricsImageCard
import com.fluxmusic.app.utils.ComposeToImage
import com.fluxmusic.app.utils.NetworkConnectivityObserver
import me.bush.translator.Language
import me.bush.translator.Translator
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(
    mediaMetadata: MediaMetadata,
    onBackClick: () -> Unit,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val player = playerConnection.player
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()

    val playbackState by playerConnection.playbackState.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)

    // Auto-fetch lyrics when not cached in DB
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
                    database.query {
                        upsert(LyricsEntity(mediaMetadata.id, fetched))
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(C.TIME_UNSET) }
    var sliderPosition by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(playbackState) {
        if (playbackState == STATE_READY) {
            while (isActive) {
                delay(150)
                position = player.currentPosition
                duration = player.duration
            }
        }
    }

    // Extract artwork tint color (dark rich Spotify-style maroon/color tint)
    var bgTintColor by remember(mediaMetadata.id) { mutableStateOf(Color(0xFF4A0A0E)) }
    LaunchedEffect(mediaMetadata.thumbnailUrl) {
        val url = mediaMetadata.thumbnailUrl ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .build()
                val bitmap = context.imageLoader.execute(request).image?.toBitmap()
                if (bitmap != null) {
                    val palette = Palette.from(bitmap).generate()
                    val picked = palette.getDarkVibrantColor(
                        palette.getVibrantColor(
                            palette.getDarkMutedColor(Color(0xFF4A0A0E).toArgb())
                        )
                    )
                    val raw = Color(picked)
                    bgTintColor = lerp(raw, Color(0xFF140608), 0.38f)
                }
            }
        }
    }

    // Parse synced or plain lyrics
    val parsedLines: List<LyricsEntry> = remember(currentLyrics?.lyrics, duration) {
        val raw = currentLyrics?.lyrics
        when {
            raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND -> emptyList()
            LyricsUtils.isTtml(raw) -> LyricsUtils.parseTtml(
                raw,
                (duration / 1000L).toInt().takeIf { it > 0 }
            )
            raw.contains("[") -> LyricsUtils.parseLyrics(raw)
            else -> raw.lines().mapIndexed { idx, line ->
                LyricsEntry(time = idx * 4000L, text = line.trim())
            }
        }
    }

    val isSynced = remember(currentLyrics?.lyrics) {
        val raw = currentLyrics?.lyrics.orEmpty()
        raw.contains("[") || LyricsUtils.isTtml(raw)
    }

    val activeLineIndex = remember(parsedLines, position, isSynced) {
        if (!isSynced || parsedLines.isEmpty()) -1
        else LyricsUtils.findCurrentLineIndex(parsedLines, position)
    }

    // Translate toggle state (uses bundled therealbush/translator: Language.AUTO -> Language.ENGLISH)
    var translateEnabled by remember(mediaMetadata.id) { mutableStateOf(false) }
    var isTranslating by remember(mediaMetadata.id) { mutableStateOf(false) }
    var translatedMap by remember(mediaMetadata.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }

    LaunchedEffect(translateEnabled, parsedLines) {
        if (translateEnabled && translatedMap.isEmpty() && parsedLines.isNotEmpty()) {
            if (NetworkConnectivityObserver.isOfflineMode) {
                Toast.makeText(context, "Disable Offline Mode to translate lyrics", Toast.LENGTH_SHORT).show()
                translateEnabled = false
                return@LaunchedEffect
            }
            isTranslating = true
            withContext(Dispatchers.IO) {
                val out = mutableMapOf<Int, String>()
                runCatching {
                    val translator = Translator()
                    val translatableIndices = parsedLines.mapIndexedNotNull { idx, e ->
                        if (e.text.isNotBlank() && e.text.trim() != "♪") idx else null
                    }
                    if (translatableIndices.isNotEmpty()) {
                        val sep = " <<<SEP>>> "
                        val maxChars = 3500
                        var cursor = 0
                        while (cursor < translatableIndices.size) {
                            val batch = mutableListOf<Int>()
                            var chars = 0
                            while (cursor < translatableIndices.size && batch.size < 40) {
                                val idx = translatableIndices[cursor]
                                val len = parsedLines[idx].text.length + sep.length
                                if (batch.isEmpty() || chars + len <= maxChars) {
                                    batch.add(idx)
                                    chars += len
                                    cursor++
                                } else break
                            }
                            val joined = batch.joinToString(sep) { parsedLines[it].text }
                            val result = translator.translateBlocking(joined, Language.ENGLISH, Language.AUTO).translatedText
                            val parts = result.split(Regex("\\s*<<<SEP>>>\\s*"))
                            if (parts.size == batch.size) {
                                batch.indices.forEach { i ->
                                    val tr = parts[i].trim()
                                    if (tr.isNotBlank() && !tr.equals(parsedLines[batch[i]].text.trim(), ignoreCase = true)) {
                                        out[batch[i]] = tr
                                    }
                                }
                            } else {
                                batch.forEach { idx ->
                                    runCatching {
                                        val tr = translator.translateBlocking(parsedLines[idx].text, Language.ENGLISH, Language.AUTO).translatedText.trim()
                                        if (tr.isNotBlank() && !tr.equals(parsedLines[idx].text.trim(), ignoreCase = true)) {
                                            out[idx] = tr
                                        }
                                    }
                                }
                            }
                        }
                    }
                }.onFailure {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Translation failed: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
                translatedMap = out
            }
            isTranslating = false
        }
    }

    // 2-Step Share -> Select Lyrics -> Image Card Export state
    var isSelectingLyrics by remember(mediaMetadata.id) { mutableStateOf(false) }
    var selectedIndices by remember(mediaMetadata.id) { mutableStateOf<Set<Int>>(emptySet()) }
    var showImageShareDialog by remember(mediaMetadata.id) { mutableStateOf(false) }
    var shareLyricsText by remember(mediaMetadata.id) { mutableStateOf("") }
    var isExportingImage by remember { mutableStateOf(false) }

    BackHandler(enabled = isSelectingLyrics) {
        isSelectingLyrics = false
        selectedIndices = emptySet()
    }

    val listState = rememberLazyListState()

    // Smoothly auto-scroll to active lyric line when not in selection mode
    LaunchedEffect(activeLineIndex, isSelectingLyrics) {
        if (!isSelectingLyrics && activeLineIndex >= 0 && activeLineIndex < parsedLines.size) {
            val targetScroll = (activeLineIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(targetScroll)
        }
    }

    val topBg = bgTintColor
    val bottomBg = lerp(bgTintColor, Color.Black, 0.35f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(topBg, bottomBg)))
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar: changes smoothly between Lyrics mode and Select Lyrics mode
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                IconButton(
                    onClick = {
                        if (isSelectingLyrics) {
                            isSelectingLyrics = false
                            selectedIndices = emptySet()
                        } else {
                            onBackClick()
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.expand_more),
                        contentDescription = "Close",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSelectingLyrics) {
                        Text(
                            text = "Select Lyrics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                        val count = selectedIndices.size
                        Text(
                            text = "$count ${if (count == 1) "line" else "lines"} selected",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = mediaMetadata.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mediaMetadata.artists.joinToString { it.name }.ifBlank { "Unknown Artist" },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isSelectingLyrics) {
                    Spacer(modifier = Modifier.size(48.dp))
                } else {
                    IconButton(
                        onClick = {
                            menuState.show {
                                LyricsMenu(
                                    lyricsProvider = { currentLyrics },
                                    mediaMetadataProvider = { mediaMetadata },
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = "Lyrics menu",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Main Lyrics List
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (parsedLines.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp)
                    ) {
                        Text(
                            text = if (currentLyrics?.lyrics == LyricsEntity.LYRICS_NOT_FOUND) {
                                "No lyrics found for this track."
                            } else {
                                "Loading lyrics..."
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(parsedLines) { index, entry ->
                            val displayLine = entry.text.ifBlank { "♪" }
                            val translatedLine = if (translateEnabled) translatedMap[index] else null
                            val isActiveLine = !isSelectingLyrics && index == activeLineIndex
                            val isSelected = isSelectingLyrics && (index in selectedIndices)
                            val isAdjacentToSelected = isSelectingLyrics && !isSelected &&
                                selectedIndices.any { sel -> kotlin.math.abs(sel - index) == 1 }

                            // Smooth animated transitions for line highlight & slide-up lift
                            val textColor by animateColorAsState(
                                targetValue = when {
                                    isSelected -> lerp(bgTintColor, Color.Black, 0.45f)
                                    isSelectingLyrics -> Color.White.copy(alpha = 0.94f)
                                    isActiveLine -> Color.White
                                    isSynced && activeLineIndex >= 0 && index < activeLineIndex -> Color.White.copy(alpha = 0.62f)
                                    else -> Color.White.copy(alpha = 0.72f)
                                },
                                animationSpec = tween(260),
                                label = "lyricColor"
                            )
                            val pillBg by animateColorAsState(
                                targetValue = when {
                                    isSelected -> Color.White
                                    isAdjacentToSelected -> Color.White.copy(alpha = 0.16f)
                                    else -> Color.Transparent
                                },
                                animationSpec = tween(200),
                                label = "lyricPillBg"
                            )
                            val lineScale by animateFloatAsState(
                                targetValue = if (isActiveLine) 1.04f else 1.0f,
                                animationSpec = tween(280),
                                label = "lyricScale"
                            )
                            val verticalShift by animateDpAsState(
                                targetValue = if (isActiveLine) (-2).dp else 0.dp,
                                animationSpec = tween(280),
                                label = "lyricShift"
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(pillBg)
                                    .clickable {
                                        if (isSelectingLyrics) {
                                            selectedIndices = if (index in selectedIndices) {
                                                selectedIndices - index
                                            } else {
                                                selectedIndices + index
                                            }
                                        } else if (isSynced && entry.time >= 0L) {
                                            player.seekTo(entry.time)
                                            position = entry.time
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = lineScale
                                        scaleY = lineScale
                                        translationY = verticalShift.toPx()
                                    }
                                ) {
                                    Text(
                                        text = displayLine,
                                        fontSize = if (isActiveLine) 25.sp else 22.sp,
                                        lineHeight = if (isActiveLine) 32.sp else 29.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = textColor
                                    )
                                    if (!translatedLine.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = translatedLine,
                                            fontSize = 15.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = textColor.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Footer: Select Lyrics "Continue" Pill OR Spotify-style Translate + Seekbar + Play/Share
            if (isSelectingLyrics) {
                val hasSelection = selectedIndices.isNotEmpty()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp)
                ) {
                    Surface(
                        onClick = {
                            if (hasSelection) {
                                val chosenText = selectedIndices
                                    .sorted()
                                    .mapNotNull { idx -> parsedLines.getOrNull(idx)?.text?.takeIf { it.isNotBlank() } }
                                    .joinToString("\n")
                                if (chosenText.isNotBlank()) {
                                    shareLyricsText = chosenText
                                    showImageShareDialog = true
                                    isSelectingLyrics = false
                                    selectedIndices = emptySet()
                                }
                            }
                        },
                        enabled = hasSelection,
                        shape = RoundedCornerShape(28.dp),
                        color = if (hasSelection) Color.White else Color.White.copy(alpha = 0.25f)
                    ) {
                        Text(
                            text = "Continue",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (hasSelection) Color.Black else Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 13.dp)
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 6.dp, bottom = 14.dp)
                ) {
                    // Pill-shaped Translate toggle above playback bar
                    Surface(
                        onClick = { translateEnabled = !translateEnabled },
                        shape = RoundedCornerShape(20.dp),
                        color = if (translateEnabled) Color.White else Color.Black.copy(alpha = 0.28f),
                        modifier = Modifier.padding(bottom = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.translate),
                                contentDescription = "Translate",
                                tint = if (translateEnabled) Color.Black else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isTranslating) "Translating..." else "Translate",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (translateEnabled) Color.Black else Color.White
                            )
                        }
                    }

                    // Compact Seekbar with elapsed left & total right
                    val displayPos = (sliderPosition ?: position).coerceAtLeast(0L)
                    val safeDuration = duration.coerceAtLeast(1L)
                    MinimalPillSeekBar(
                        progress = (displayPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                        onScrub = { frac -> sliderPosition = (frac * safeDuration).toLong() },
                        onScrubFinished = {
                            sliderPosition?.let { pos ->
                                player.seekTo(pos)
                                position = pos
                            }
                            sliderPosition = null
                        },
                        activeColor = Color.White.copy(alpha = 0.92f),
                        inactiveColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = makeTimeString(displayPos),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = makeTimeString(duration.coerceAtLeast(0L)),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Bottom Transport: Centered White Circle Play/Pause + Share Icon on Right
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            onClick = {
                                if (isPlaying) player.pause() else player.play()
                            },
                            shape = CircleShape,
                            color = Color.White,
                            modifier = Modifier.size(58.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (parsedLines.isNotEmpty()) {
                                    isSelectingLyrics = true
                                    selectedIndices = emptySet()
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterEnd)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.share),
                                contentDescription = "Share lyrics",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showImageShareDialog && shareLyricsText.isNotBlank()) {
        var selectedGlassStyle by remember(mediaMetadata.id) { mutableStateOf(LyricsGlassStyle.FrostedDark) }
        var paletteGlassStyle by remember(mediaMetadata.id) { mutableStateOf<LyricsGlassStyle?>(null) }

        LaunchedEffect(mediaMetadata.thumbnailUrl) {
            val coverUrl = mediaMetadata.thumbnailUrl ?: return@LaunchedEffect
            withContext(Dispatchers.IO) {
                runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(coverUrl)
                        .allowHardware(false)
                        .build()
                    val bmp = context.imageLoader.execute(req).image?.toBitmap()
                    if (bmp != null) {
                        val palette = Palette.from(bmp).generate()
                        paletteGlassStyle = LyricsGlassStyle.fromPalette(palette)
                    }
                }
            }
        }

        val availableStyles = remember(paletteGlassStyle) {
            val base = LyricsGlassStyle.allPresets.toMutableList()
            paletteGlassStyle?.let { base.add(0, it) }
            base
        }

        BasicAlertDialog(
            onDismissRequest = { if (!isExportingImage) showImageShareDialog = false }
        ) {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                ) {
                    Text(
                        text = stringResource(id = R.string.customize_colors),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.02).em
                        ),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        LyricsImageCard(
                            lyricText = shareLyricsText,
                            mediaMetadata = mediaMetadata,
                            glassStyle = selectedGlassStyle,
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = selectedGlassStyle.name,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        availableStyles.forEach { style ->
                            val isSelected = selectedGlassStyle == style
                            Box(
                                modifier = Modifier
                                    .size(width = 72.dp, height = 72.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                2.5.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(16.dp)
                                            )
                                        } else {
                                            Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                RoundedCornerShape(16.dp)
                                            )
                                        }
                                    )
                                    .clickable { selectedGlassStyle = style },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    style.surfaceTint.copy(alpha = 0.6f),
                                                    style.overlayColor.copy(alpha = 0.4f),
                                                )
                                            ),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                )

                                Box(
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .fillMaxSize()
                                        .background(
                                            style.surfaceTint.copy(alpha = style.surfaceAlpha),
                                            RoundedCornerShape(10.dp)
                                        )
                                        .border(
                                            0.5.dp,
                                            Color.White.copy(alpha = 0.15f),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Aa",
                                        color = style.textColor,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    if (isExportingImage) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(32.dp)
                                .padding(bottom = 12.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            enabled = !isExportingImage,
                            onClick = { showImageShareDialog = false },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                        ) {
                            Text(
                                text = stringResource(android.R.string.cancel),
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            enabled = !isExportingImage,
                            onClick = {
                                isExportingImage = true
                                coroutineScope.launch {
                                    try {
                                        val image = ComposeToImage.createLyricsImage(
                                            context = context,
                                            coverArtUrl = mediaMetadata.thumbnailUrl,
                                            songTitle = mediaMetadata.title,
                                            artistName = mediaMetadata.artists.joinToString { it.name },
                                            lyrics = shareLyricsText,
                                            width = 1080,
                                            height = 1080,
                                            glassStyle = selectedGlassStyle,
                                        )
                                        val uri = ComposeToImage.saveBitmapAsFile(
                                            context,
                                            image,
                                            "lyrics_${System.currentTimeMillis()}"
                                        )
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Lyrics"))
                                        showImageShareDialog = false
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Failed to create image: ${e.message}", Toast.LENGTH_SHORT).show()
                                    } finally {
                                        isExportingImage = false
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(50.dp)
                        ) {
                            Text(
                                text = if (isExportingImage) "Creating..." else stringResource(id = R.string.share),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
