package com.noir.launcher

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Note(val id: Long, val text: String, val updated: Long)

/** Notes enregistrées sur le téléphone (SharedPreferences « noir », clé notes_json). */
object NoteStore {
    private const val KEY = "notes_json"

    fun load(context: Context): List<Note> {
        val raw = context.getSharedPreferences("noir", Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Note(o.getLong("id"), o.getString("text"), o.getLong("updated"))
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(JSONObject().put("id", n.id).put("text", n.text).put("updated", n.updated))
        }
        context.getSharedPreferences("noir", Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}

/**
 * Page de notes, à gauche de l'accueil : liste (titre, aperçu, date), recherche et « + » en bas ;
 * toucher une note l'ouvre en plein écran, l'enregistrement est automatique.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun NotesPage(active: Boolean, onEditingChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var notes by remember { mutableStateOf(NoteStore.load(context)) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var search by remember { mutableStateOf("") }
    var plays by remember { mutableIntStateOf(0) }

    fun persist(list: List<Note>) {
        notes = list
        NoteStore.save(context, list)
    }

    fun closeEditor() {
        val id = editingId ?: return
        val current = notes.firstOrNull { it.id == id }
        if (current != null && current.text.isBlank()) persist(notes.filter { it.id != id })
        editingId = null
        onEditingChange(false)
        keyboard?.hide()
        focusManager.clearFocus()
    }

    // Quitter la page ferme la note ouverte et vide la recherche (pas d'animation au retour).
    LaunchedEffect(active) {
        if (!active) {
            closeEditor()
            search = ""
        }
    }

    BackHandler(enabled = editingId != null) { closeEditor() }

    val openId = editingId
    val editing = if (openId == null) null else notes.firstOrNull { it.id == openId }

    Box(Modifier.fillMaxSize().background(NoirColors.Black)) {
        if (editing != null) {
            NoteEditor(
                note = editing,
                onTextChange = { t ->
                    persist(
                        notes.map {
                            if (it.id == editing.id) it.copy(text = t, updated = System.currentTimeMillis()) else it
                        },
                    )
                },
                onDelete = {
                    persist(notes.filter { it.id != editing.id })
                    editingId = null
                    onEditingChange(false)
                    keyboard?.hide()
                    focusManager.clearFocus()
                },
                onBack = { closeEditor() },
            )
        } else {
            val query = search.trim()
            val shown = notes
                .sortedByDescending { it.updated }
                .filter { query.isEmpty() || it.text.contains(query, ignoreCase = true) }
            NotesList(
                shown = shown,
                total = notes.size,
                search = search,
                onSearch = { search = it },
                playKey = plays,
                onOpen = { n ->
                    editingId = n.id
                    onEditingChange(true)
                },
                onNew = {
                    val n = Note(System.currentTimeMillis(), "", System.currentTimeMillis())
                    persist(listOf(n) + notes)
                    search = ""
                    editingId = n.id
                    onEditingChange(true)
                },
            )
        }
    }
}

@Composable
private fun NotesList(
    shown: List<Note>,
    total: Int,
    search: String,
    onSearch: (String) -> Unit,
    playKey: Int,
    onOpen: (Note) -> Unit,
    onNew: () -> Unit,
) {
    val untitled = stringResource(R.string.notes_untitled)
    val countText = when (total) {
        0 -> ""
        1 -> stringResource(R.string.notes_one)
        else -> stringResource(R.string.notes_many, total)
    }
    val newLabel = stringResource(R.string.notes_new)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, top = 40.dp, bottom = 18.dp)
                .riseIn(key = playKey),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            BasicText(text = stringResource(R.string.notes_title), style = NoirType.Title)
            BasicText(text = countText, style = NoirType.Chip)
        }

        if (shown.isEmpty()) {
            BasicText(
                text = stringResource(R.string.notes_empty),
                style = NoirType.Body,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 28.dp, vertical = 24.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 28.dp),
            ) {
                itemsIndexed(shown, key = { _, n -> n.id }) { index, n ->
                    val lines = n.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    val title = lines.firstOrNull() ?: untitled
                    val preview = lines.drop(1).joinToString(" ")
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .riseIn(delayMillis = index * 40, key = playKey)
                            .tappable { onOpen(n) },
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(NoirColors.Hairline),
                        )
                        Row(Modifier.padding(vertical = 16.dp)) {
                            BasicText(
                                text = (index + 1).toString().padStart(2, '0'),
                                style = NoirType.Number,
                                modifier = Modifier
                                    .width(30.dp)
                                    .padding(top = 6.dp),
                            )
                            Column(Modifier.weight(1f)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(
                                    text = title,
                                    style = NoirType.ArticleTitle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.size(12.dp))
                                BasicText(text = noteDate(n.updated), style = NoirType.WeatherLegend)
                            }
                            if (preview.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                BasicText(
                                    text = preview,
                                    style = NoirType.WeatherDetail,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            }
                        }
                    }
                }
            }
        }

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
                    value = search,
                    onValueChange = onSearch,
                    singleLine = true,
                    textStyle = NoirType.Search,
                    cursorBrush = SolidColor(NoirColors.White),
                    modifier = Modifier.weight(1f),
                    decorationBox = { innerTextField ->
                        Box(Modifier.padding(start = 28.dp, end = 8.dp, top = 16.dp, bottom = 16.dp)) {
                            if (search.isEmpty()) {
                                BasicText(text = stringResource(R.string.notes_hint), style = NoirType.Hint)
                            }
                            innerTextField()
                        }
                    },
                )
                Box(
                    Modifier
                        .size(48.dp)
                        .semantics { contentDescription = newLabel }
                        .springTappable(onNew),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(30.dp)
                            .border(1.dp, Color(0x99FFFFFF), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(12.dp)) {
                            val w = 1.3.dp.toPx()
                            drawLine(
                                Color.White,
                                Offset(size.width / 2f, 0f),
                                Offset(size.width / 2f, size.height),
                                strokeWidth = w,
                                cap = StrokeCap.Round,
                            )
                            drawLine(
                                Color.White,
                                Offset(0f, size.height / 2f),
                                Offset(size.width, size.height / 2f),
                                strokeWidth = w,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
                Spacer(Modifier.size(12.dp))
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NoteEditor(
    note: Note,
    onTextChange: (String) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var text by remember(note.id) { mutableStateOf(note.text) }

    LaunchedEffect(note.id) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, top = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = stringResource(R.string.notes_title),
                style = NoirType.Chip,
                modifier = Modifier
                    .tappable(onClick = onBack)
                    .padding(vertical = 12.dp),
            )
            BasicText(
                text = stringResource(R.string.notes_delete),
                style = NoirType.Chip,
                modifier = Modifier
                    .tappable(onClick = onDelete)
                    .padding(vertical = 12.dp),
            )
        }
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                onTextChange(it)
            },
            textStyle = NoirType.NoteBody,
            cursorBrush = SolidColor(NoirColors.White),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .focusRequester(focus)
                .padding(horizontal = 28.dp, vertical = 16.dp),
        )
    }
}

/** Heure si c'est aujourd'hui, « hier », jour de la semaine, sinon « 18 déc. ». */
private fun noteDate(ms: Long): String {
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val days = ChronoUnit.DAYS.between(d.toLocalDate(), LocalDate.now())
    return when {
        days <= 0L -> d.format(DateTimeFormatter.ofPattern("HH:mm"))
        days == 1L -> "hier"
        days < 7L -> d.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault()))
        else -> d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    }
}
