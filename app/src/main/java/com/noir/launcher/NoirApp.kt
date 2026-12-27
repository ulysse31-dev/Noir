package com.noir.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pages, de gauche à droite : Notes, Accueil, Agenda (widget). */
private const val NOTES_PAGE = 0
private const val HOME_PAGE = 1

@Composable
fun NoirApp(
    resetTick: Int,
    resumeTick: Int,
    widgets: WidgetController,
    configureWidget: (Int, (Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = HOME_PAGE, pageCount = { 3 })
    val scope = rememberCoroutineScope()

    var query by rememberSaveable { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var notesEditing by remember { mutableStateOf(false) }

    // Retour à l'accueil (touche Accueil) : recherche vidée, page d'accueil.
    LaunchedEffect(resetTick) {
        query = ""
        searchOpen = false
        if (pagerState.currentPage != HOME_PAGE) pagerState.scrollToPage(HOME_PAGE)
    }

    // Liste des applis rechargée à chaque retour au premier plan (installations/désinstallations).
    LaunchedEffect(resumeTick) {
        apps = withContext(Dispatchers.Default) { loadApps(context) }
    }

    // Actif seulement si utile, pour ne pas gêner la fermeture du clavier par « retour ».
    BackHandler(enabled = !notesEditing && (pagerState.currentPage != HOME_PAGE || query.isNotEmpty() || searchOpen)) {
        if (pagerState.currentPage != HOME_PAGE) {
            scope.launch { pagerState.animateScrollToPage(HOME_PAGE) }
        } else {
            query = ""
            searchOpen = false
        }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        userScrollEnabled = !notesEditing && !searchOpen,
        modifier = Modifier
            .fillMaxSize()
            .background(NoirColors.Black),
    ) { page ->
        // Changement de page : rotation 3D façon cube, charnière sur le bord voisin.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val v = (page - pagerState.currentPage - pagerState.currentPageOffsetFraction)
                        .coerceIn(-1f, 1f)
                    cameraDistance = 16f * density
                    transformOrigin = TransformOrigin(if (v < 0f) 1f else 0f, 0.5f)
                    rotationY = 40f * v
                    alpha = 1f - 0.5f * kotlin.math.abs(v)
                },
        ) {
            when (page) {
                HOME_PAGE -> HomePage(
                    query = query,
                    onQueryChange = { query = it },
                    searchOpen = searchOpen,
                    onSearchOpenChange = { searchOpen = it },
                    apps = apps,
                    active = pagerState.currentPage == HOME_PAGE,
                    resetTick = resetTick,
                    resumeTick = resumeTick,
                    pageOffset = { pagerState.currentPage - HOME_PAGE + pagerState.currentPageOffsetFraction },
                )
                NOTES_PAGE -> NotesPage(
                    active = pagerState.currentPage == NOTES_PAGE,
                    onEditingChange = { notesEditing = it },
                )
                else -> WidgetPage(controller = widgets, configure = configureWidget)
            }
        }
    }
}
