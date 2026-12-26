package com.noir.launcher

import android.Manifest
import android.content.Context
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Accueil : fond noir pur, clavier fermé (il s'ouvre en touchant la barre de recherche).
 * Recherche vide : date et température, heure, prochain rendez-vous, météo 24 h,
 * raccourcis et appareil photo dans le coin.
 * Dès qu'on tape : résultats (texte seul).
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class, ExperimentalLayoutApi::class)
@Composable
fun HomePage(
    query: String,
    onQueryChange: (String) -> Unit,
    apps: List<AppEntry>,
    active: Boolean,
    resetTick: Int,
    resumeTick: Int,
    pageOffset: () -> Float = { 0f },
) {
    val context = LocalContext.current
    val results = remember(apps, query) { searchApps(apps, query) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.isImeVisible

    var forecast by remember { mutableStateOf(cachedWeather(context)) }
    LaunchedEffect(resumeTick) { loadWeather(context)?.let { forecast = it } }
    val next24 = remember(forecast, resumeTick) { forecast?.let { next24Hours(it) }.orEmpty() }

    // Prochain rendez-vous : demande l'accès au calendrier une seule fois, puis relit à chaque retour.
    var nextEvent by remember { mutableStateOf<NextEvent?>(null) }
    val askCalendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) nextEvent = loadNextEvent(context)
    }
    LaunchedEffect(resumeTick) {
        if (!hasCalendarPermission(context)) {
            val prefs = context.getSharedPreferences("noir", Context.MODE_PRIVATE)
            if (!prefs.getBoolean("asked_calendar", false)) {
                prefs.edit().putBoolean("asked_calendar", true).apply()
                askCalendar.launch(Manifest.permission.READ_CALENDAR)
            }
        }
        nextEvent = withContext(Dispatchers.IO) { loadNextEvent(context) }
    }

    // Animations d'entrée jouées une seule fois (au lancement), pas à chaque changement de page.
    val plays = 0
    LaunchedEffect(active, resetTick) {
        // Clavier fermé par défaut : rangé à chaque retour à l'accueil et en changeant de page.
        keyboard?.hide()
        focusManager.clearFocus()
    }

    LaunchedEffect(results) {
        if (AUTO_LAUNCH_SINGLE_RESULT && query.length >= 2 && results.size == 1) {
            launchApp(context, results[0])
        }
    }

    Box(Modifier.fillMaxSize().background(NoirColors.Black)) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                query.isNotBlank() -> {
                    // reverseLayout : l'index 0 (meilleur résultat) est en bas, près du champ.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        reverseLayout = true,
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp),
                    ) {
                        itemsIndexed(
                            results,
                            key = { _, app -> app.packageName + "/" + app.activityName },
                        ) { index, app ->
                            BasicText(
                                text = app.label,
                                style = NoirType.Result.copy(
                                    color = if (index == 0) NoirColors.White else NoirColors.Muted,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .riseIn(delayMillis = index * 45)
                                    .tappable(onLongClick = { openAppInfo(context, app) }) {
                                        launchApp(context, app)
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
                // Clavier ouvert, rien de tapé : seulement l'heure, pour laisser la place.
                imeVisible -> ClockBlock(
                    resumeTick = resumeTick,
                    playKey = plays,
                    temp = null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 28.dp, end = 28.dp, top = 36.dp),
                )
                else -> HomeContent(
                    next24 = next24,
                    nextEvent = nextEvent,
                    resumeTick = resumeTick,
                    playKey = plays,
                    pageOffset = pageOffset,
                )
            }
        }

        SearchField(
            query = query,
            onQueryChange = onQueryChange,
            onGo = {
                val q = query.trim()
                val ask = q.startsWith("?") || q.endsWith("?")
                when {
                    ask -> askClaude(context, query)
                    results.isEmpty() -> searchGoogle(context, query)
                    else -> launchApp(context, results[0])
                }
            },
            focusRequester = focusRequester,
        )
    }
    }
}

@Composable
private fun HomeContent(
    next24: List<HourPoint>,
    nextEvent: NextEvent?,
    resumeTick: Int,
    playKey: Int,
    pageOffset: () -> Float,
) {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize()) {
        // Date + température, heure, prochain rendez-vous, puis la météo sous un filet.
        Column(Modifier.fillMaxSize()) {
            PosterClock(
                resumeTick = resumeTick,
                playKey = playKey,
                temp = next24.firstOrNull()?.temp?.roundToInt(),
                pageOffset = pageOffset,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 28.dp, end = 28.dp, top = 32.dp),
            )
            if (nextEvent != null) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .padding(horizontal = 28.dp)
                        .riseIn(delayMillis = 160, key = playKey),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = stringResource(if (nextEvent.ongoing) R.string.ev_now else R.string.ev_next),
                        style = NoirType.Date,
                    )
                    Spacer(Modifier.size(12.dp))
                    BasicText(
                        text = if (nextEvent.ongoing) nextEvent.title else nextEvent.timeText + " · " + nextEvent.title,
                        style = NoirType.NextEvent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
            if (next24.isNotEmpty()) {
                WeatherBlock(next24, playKey)
                Spacer(Modifier.height(34.dp))
            }
            ShortcutGrid(playKey)
            Spacer(Modifier.height(14.dp))
        }
    }
}

/**
 * Raccourcis : deux lignes de quatre grandes cases séparées par des filets fins, avec un petit
 * numéro dans chaque coin. Toute la case est la zone tactile.
 */
@Composable
private fun ShortcutGrid(playKey: Int) {
    val context = LocalContext.current
    val items = remember { shortcuts + cameraShortcut }
    val rows = items.chunked(4)
    Column(
        Modifier
            .padding(horizontal = 28.dp)
            .fillMaxWidth()
            .drawBehind {
                val sw = 1.dp.toPx()
                val c = NoirColors.Hairline
                val rowH = size.height / rows.size
                for (r in 0..rows.size) {
                    val y = (r * rowH).coerceIn(sw / 2f, size.height - sw / 2f)
                    drawLine(c, Offset(0f, y), Offset(size.width, y), sw)
                }
                for (k in 1..3) {
                    val x = size.width * k / 4f
                    drawLine(c, Offset(x, 0f), Offset(x, size.height), sw)
                }
            },
    ) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEachIndexed { c, s ->
                    val index = r * 4 + c
                    Box(
                        Modifier
                            .weight(1f)
                            .height(76.dp)
                            .popIn(delayMillis = 400 + index * 50, key = playKey)
                            .springTappable { s.launch(context) },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "0${index + 1}",
                            style = NoirType.Number,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 8.dp, top = 8.dp),
                        )
                        Image(
                            painter = painterResource(s.icon),
                            contentDescription = stringResource(s.label),
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockBlock(resumeTick: Int, playKey: Int, temp: Int?, modifier: Modifier) {
    val context = LocalContext.current
    val is24 = remember(resumeTick) { DateFormat.is24HourFormat(context) }
    var now by remember { mutableStateOf(ZonedDateTime.now()) }

    LaunchedEffect(resumeTick) {
        while (true) {
            now = ZonedDateTime.now()
            delay(60_000L - (System.currentTimeMillis() % 60_000L) + 20L)
        }
    }

    // Les deux-points « respirent » quelques fois à chaque arrivée, puis restent fixes (économie d'énergie).
    val colon = remember(playKey) { Animatable(1f) }
    LaunchedEffect(playKey) {
        repeat(4) {
            colon.animateTo(0.22f, tween(1000))
            colon.animateTo(1f, tween(1000))
        }
    }

    val hourFormat = remember(is24) { DateTimeFormatter.ofPattern(if (is24) "HH" else "h") }
    val minuteFormat = remember { DateTimeFormatter.ofPattern("mm") }
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault()) }
    val dateText = remember(now) {
        now.format(dateFormat).replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }

    // Toucher l'heure ouvre l'appli Horloge.
    Column(modifier.tappable { openClock(context) }) {
        Row(
            Modifier
                .fillMaxWidth()
                .riseIn(key = playKey),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(text = dateText, style = NoirType.Date)
            if (temp != null) BasicText(text = "$temp°", style = NoirType.Temp)
        }
        BasicText(
            text = buildAnnotatedString {
                append(now.format(hourFormat))
                withStyle(SpanStyle(color = NoirColors.White.copy(alpha = colon.value))) { append(":") }
                append(now.format(minuteFormat))
            },
            style = NoirType.Clock,
            modifier = Modifier.riseIn(delayMillis = 80, key = playKey),
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onGo: () -> Unit,
    focusRequester: FocusRequester,
) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(NoirColors.Hairline),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = NoirType.Search,
                cursorBrush = SolidColor(NoirColors.White),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { innerTextField ->
                    Box(Modifier.padding(start = 28.dp, end = 8.dp, top = 20.dp, bottom = 20.dp)) {
                        if (query.isEmpty()) {
                            BasicText(text = stringResource(R.string.search_hint), style = NoirType.Hint)
                        }
                        innerTextField()
                    }
                },
            )
        }
    }
}
