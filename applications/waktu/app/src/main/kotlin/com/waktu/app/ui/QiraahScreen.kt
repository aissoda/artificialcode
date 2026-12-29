package com.waktu.app.ui

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.waktu.app.R
import com.waktu.app.data.preferences.AppTheme
import com.waktu.app.data.knowledge.KnowledgeDestinationTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal enum class QuranLaunchAction {
    OPEN_CHAPTER,
    RESET_READER,
}

internal enum class QuranCloseAction {
    RETURN_TO_SEARCH,
    CLOSE_READER,
}

internal fun quranLaunchAction(initialChapter: Int?, chapterCount: Int): QuranLaunchAction =
    if (initialChapter != null && initialChapter in 1..chapterCount) {
        QuranLaunchAction.OPEN_CHAPTER
    } else {
        QuranLaunchAction.RESET_READER
    }

internal fun quranCloseAction(hasSearchOrigin: Boolean): QuranCloseAction =
    if (hasSearchOrigin) QuranCloseAction.RETURN_TO_SEARCH else QuranCloseAction.CLOSE_READER

@Composable
fun QiraahScreen(
    onFocusChange: (Boolean) -> Unit,
    onOpenDestination: (KnowledgeDestinationTarget, String?, String) -> Unit = { _, _, _ -> },
    openQuran: Boolean = false,
    openQuranChapter: Int? = null,
    onQuranLaunchConsumed: () -> Unit = {},
    searchReturnQuery: String? = null,
    onSearchReturnConsumed: () -> Unit = {},
    onReaderSearchBack: (() -> Unit)? = null,
    theme: AppTheme,
    darkTheme: Boolean,
    bottomPadding: Dp = 0.dp,
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("quran_tanzil_uthmani_1_1", Context.MODE_PRIVATE) }
    var quran by rememberSaveable { mutableStateOf(openQuran || prefs.getBoolean("tabQuran", false)) }
    LaunchedEffect(openQuran, openQuranChapter) {
        if (openQuran) quran = true
    }
    LaunchedEffect(searchReturnQuery) {
        if (!searchReturnQuery.isNullOrBlank()) quran = false
    }
    LaunchedEffect(quran) { prefs.edit().putBoolean("tabQuran", quran).apply() }
    var start by rememberSaveable { mutableIntStateOf(-1) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var focus by rememberSaveable { mutableStateOf(false) }
    val reportFocus by rememberUpdatedState(onFocusChange)
    val view = LocalView.current
    DisposableEffect(focus) {
        reportFocus(focus)
        val bars = WindowInsetsCompat.Type.systemBars()
        val controller = ViewCompat.getWindowInsetsController(view)
        if (focus) controller?.hide(bars)
        onDispose {
            if (focus) controller?.show(bars)
            reportFocus(false)
        }
    }
    val reading = quran && start >= 0
    WaktuTheme(theme, darkTheme = QiraahReaderLogic.quranSurfaceDark(reading, darkTheme)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = if (reading) Color.White else Color.Transparent,
        ) {
            val sides = WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        if (focus) WindowInsets.safeDrawing else WindowInsets.safeDrawing.only(sides),
                    )
            ) {
                if (!focus) {
                    WaktuTabSelector(
                        labels = listOf(
                            stringResource(R.string.knowledge_title),
                            "Quran",
                        ),
                        selectedIndex = if (quran) 1 else 0,
                        onSelect = { quran = it == 1 },
                        modifier = Modifier.padding(horizontal = 8.dp),
                        showIndicator = true,
                    )
                }
                if (!quran) {
                    KnowledgeScreen(
                        bottomPadding = if (focus) 0.dp else bottomPadding,
                        onOpenDestination = onOpenDestination,
                        initialQuery = searchReturnQuery,
                        onInitialQueryConsumed = onSearchReturnConsumed,
                    )
                } else {
                    QuranLibrary(
                        prefs = prefs,
                        initialChapter = openQuranChapter,
                        start = start,
                        offset = offset,
                        focus = focus,
                        bottomPadding = if (focus) 0.dp else bottomPadding,
                        onStart = { verse, scrollOffset ->
                            start = verse
                            offset = scrollOffset
                        },
                         onFocusChange = { focus = it },
                         onClose = {
                             start = -1
                             when (
                                 quranCloseAction(
                                     hasSearchOrigin =
                                         onReaderSearchBack != null || !searchReturnQuery.isNullOrBlank(),
                                 )
                             ) {
                                 QuranCloseAction.RETURN_TO_SEARCH ->
                                     onReaderSearchBack?.invoke() ?: run { quran = false }
                                 QuranCloseAction.CLOSE_READER -> Unit
                             }
                         },
                         onResetReader = { start = -1 },
                         onLaunchConsumed = onQuranLaunchConsumed,
                         launchRequested = openQuran,
                     )
                }
            }
        }
    }
}

@Composable
private fun QuranLibrary(
    prefs: SharedPreferences,
    initialChapter: Int?,
    start: Int,
    offset: Int,
    focus: Boolean,
    onStart: (Int, Int) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    onResetReader: () -> Unit,
    onLaunchConsumed: () -> Unit,
    launchRequested: Boolean,
    bottomPadding: Dp,
) {
    val context = LocalContext.current
    val edition by produceState<QuranEdition?>(null, context.applicationContext) {
        value = withContext(Dispatchers.IO) {
            context.assets.open("quran/quran-data.xml").use { metadata ->
                context.assets.open("quran/uthmani.txt").bufferedReader().use { text ->
                    QuranEdition.load(metadata, text)
                }
            }
        }
    }
    val book = edition
    LaunchedEffect(book, initialChapter, launchRequested) {
        if (book != null && launchRequested) {
            when (quranLaunchAction(initialChapter, book.chapters.size)) {
                QuranLaunchAction.OPEN_CHAPTER -> {
                    onStart(book.chapters[initialChapter!! - 1].start, 0)
                }
                QuranLaunchAction.RESET_READER -> {
                    onResetReader()
                }
            }
            onLaunchConsumed()
        }
    }
    when {
        book == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        start == -1 -> QuranIndex(
            book = book,
            prefs = prefs,
            bottomPadding = bottomPadding,
            onOpen = { index -> onStart(index, 0) },
        )

        else -> QuranReader(
            book = book,
            start = start,
            offset = offset,
            focus = focus,
            bottomPadding = bottomPadding,
            changeFocus = onFocusChange,
            close = onClose,
            prefs = prefs,
        )
    }
}

@Composable
private fun QuranIndex(
    book: QuranEdition,
    prefs: SharedPreferences,
    bottomPadding: Dp,
    onOpen: (Int) -> Unit,
) {
    val lastKey = prefs.getString("anchor", null)
    val last = remember(lastKey, book) { book.verses.indexOfFirst { it.key == lastKey } }
    var saved by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = saved) { saved = false }
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding + 8.dp,
        ),
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.quran_search)) },
            )
            TextButton(enabled = last >= 0, onClick = { onOpen(last) }) {
                Text(
                    stringResource(R.string.read_resume) +
                        if (last >= 0) " · ${book.verses[last].key}" else "",
                    fontSize = WaktuType.button,
                )
            }
            Row {
                TextButton(onClick = { saved = !saved }) {
                    Text(
                        stringResource(if (saved) R.string.read_chapters else R.string.read_saved),
                        fontSize = WaktuType.button,
                    )
                }
            }
        }
        if (saved) {
            val pages = prefs.getStringSet("pages", emptySet()).orEmpty()
            val verses = prefs.getStringSet("verses", emptySet()).orEmpty()
            if (pages.isEmpty() && verses.isEmpty()) item { Text(stringResource(R.string.read_empty)) }
            for (page in pages.mapNotNull(String::toIntOrNull).sorted()) {
                val index = book.verses.indexOfFirst { it.page == page }
                if (index >= 0) {
                    item {
                        TextButton(onClick = { onOpen(index) }) {
                            Text(stringResource(R.string.read_page, page), fontSize = WaktuType.button)
                        }
                    }
                }
            }
            // Canonical order, not lexicographic: 1:2 must precede 1:10.
            for (verse in book.verses.filter { it.key in verses }) {
                item {
                    TextButton(onClick = { onOpen(book.verses.indexOf(verse)) }) {
                        Text("Ayat ${verse.key}", fontSize = WaktuType.button)
                    }
                }
            }
        } else {
            val visibleChapters = book.chapters.filter {
                query.isBlank() ||
                    it.name.contains(query, ignoreCase = true) ||
                    it.arabic.contains(query, ignoreCase = true)
            }
            itemsIndexed(visibleChapters, key = { _, chapter -> chapter.start }) { index, chapter ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(chapter.start) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${index + 1}. ${chapter.name}",
                        modifier = Modifier.weight(1f),
                        fontSize = WaktuType.section,
                        fontWeight = FontWeight.Medium,
                    )
                    SurahCalligraphy(
                        surah = index + 1,
                        arabicFallback = chapter.arabic,
                        chapterName = chapter.name,
                        modifier = Modifier
                            .width(156.dp)
                            .aspectRatio(QiraahReaderLogic.SURAH_IMAGE_ASPECT),
                        fallbackSize = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuranReader(
    book: QuranEdition,
    start: Int,
    offset: Int,
    focus: Boolean,
    bottomPadding: Dp,
    changeFocus: (Boolean) -> Unit,
    close: () -> Unit,
    prefs: SharedPreferences,
) {
    val list = rememberLazyListState(start, offset)
    val current = book.verses[list.firstVisibleItemIndex]
    var tools by rememberSaveable { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf("") }
    // Entering focus always starts on the quiet surface; the draggable exit control is the only chrome.
    LaunchedEffect(focus) { if (focus) tools = false }
    val showTools = stringResource(R.string.read_tools)
    var font by remember { mutableIntStateOf(prefs.getInt("font", 28)) }
    var highContrast by remember { mutableStateOf(prefs.getBoolean("highContrast", false)) }
    var brightness by remember { mutableFloatStateOf(1f) }
    var markedPages by remember {
        mutableStateOf(prefs.getStringSet("pages", emptySet()).orEmpty().toSet())
    }
    var savedVerses by remember {
        mutableStateOf(prefs.getStringSet("verses", emptySet()).orEmpty().toSet())
    }

    fun savePosition() {
        prefs.edit()
            .putString("anchor", book.verses[list.firstVisibleItemIndex].key)
            .putInt("offset", list.firstVisibleItemScrollOffset)
            .apply()
    }

    DisposableEffect(list) { onDispose { savePosition() } }
    LaunchedEffect(list) {
        snapshotFlow {
            Triple(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, list.isScrollInProgress)
        }.collect { (_, _, scrolling) -> if (scrolling) tools = false else savePosition() }
    }
    BackHandler {
        when {
            tools && focus -> tools = false
            focus -> changeFocus(false)
            else -> close()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val boundsWidth = constraints.maxWidth.toFloat()
        val boundsHeight = constraints.maxHeight.toFloat()
        val margin = 8.dp
        val density = androidx.compose.ui.platform.LocalDensity.current
        val marginPx = with(density) { margin.toPx() }
        val toolBoundsHeight = if (focus) {
            boundsHeight
        } else {
            (boundsHeight - with(density) { bottomPadding.toPx() }).coerceAtLeast(0f)
        }

        var dockX by rememberSaveable { mutableFloatStateOf(Float.NaN) }
        var dockY by rememberSaveable { mutableFloatStateOf(Float.NaN) }
        var dockPlaced by rememberSaveable { mutableStateOf(false) }
        var dockSize by remember { mutableStateOf(IntSize.Zero) }
        var exitX by rememberSaveable { mutableFloatStateOf(Float.NaN) }
        var exitY by rememberSaveable { mutableFloatStateOf(Float.NaN) }
        var exitPlaced by rememberSaveable { mutableStateOf(false) }
        var exitSize by remember { mutableStateOf(IntSize.Zero) }

        val dockMaxX = (boundsWidth - dockSize.width).coerceAtLeast(0f)
        val dockMaxY = (toolBoundsHeight - dockSize.height).coerceAtLeast(0f)
        LaunchedEffect(boundsWidth, boundsHeight, toolBoundsHeight, dockMaxY, dockSize, dockPlaced) {
            if (dockSize.width == 0 || dockSize.height == 0) return@LaunchedEffect
            if (!dockPlaced) {
                dockX = dockMaxX / 2f
                dockY = (dockMaxY - marginPx).coerceAtLeast(0f)
                dockPlaced = true
            } else {
                dockX = QiraahReaderLogic.clampOffset(dockX, dockMaxX)
                dockY = QiraahReaderLogic.clampOffset(dockY, dockMaxY)
            }
        }
        val exitMaxX = (boundsWidth - exitSize.width).coerceAtLeast(0f)
        val exitMaxY = (boundsHeight - exitSize.height).coerceAtLeast(0f)
        LaunchedEffect(boundsWidth, boundsHeight, exitSize, exitPlaced, focus) {
            if (!focus || exitSize.width == 0 || exitSize.height == 0) return@LaunchedEffect
            if (!exitPlaced) {
                exitX = (exitMaxX - marginPx).coerceAtLeast(0f)
                exitY = marginPx
                exitPlaced = true
            } else {
                exitX = QiraahReaderLogic.clampOffset(exitX, exitMaxX)
                exitY = QiraahReaderLogic.clampOffset(exitY, exitMaxY)
            }
        }

        fun dragDock(delta: Offset) {
            dockX = QiraahReaderLogic.clampOffset(dockX + delta.x, dockMaxX)
            dockY = QiraahReaderLogic.clampOffset(dockY + delta.y, dockMaxY)
        }

        fun dragExit(delta: Offset) {
            exitX = QiraahReaderLogic.clampOffset(exitX + delta.x, exitMaxX)
            exitY = QiraahReaderLogic.clampOffset(exitY + delta.y, exitMaxY)
        }

        val onlyExit = focus && !tools
        LazyColumn(
            state = list,
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(showTools) {
                            tools = true
                            true
                        },
                    )
                }
                .pointerInput(focus) {
                    if (focus) {
                        detectTapGestures { point ->
                            if (point.x in size.width * .25f..size.width * .75f) tools = !tools
                        }
                    }
                },
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = if (focus) 96.dp else bottomPadding + 96.dp,
            ),
        ) {
            itemsIndexed(book.verses, key = { _, verse -> verse.key }) { _, verse ->
                if (verse.ayat == 1) {
                    val chapter = book.chapters[verse.surah - 1]
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        SurahCalligraphy(
                            surah = verse.surah,
                            arabicFallback = chapter.arabic,
                            chapterName = chapter.name,
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .aspectRatio(QiraahReaderLogic.SURAH_IMAGE_ASPECT)
                                .padding(top = 26.dp, bottom = 10.dp),
                            fallbackSize = 26.sp,
                        )
                    }
                }
                val marker = QiraahReaderLogic.verseEndMarker(verse.ayat)
                val opening = QiraahReaderLogic.opening(verse.surah, verse.ayat, verse.text)
                val lineHeight = (font * 1.85).sp
                if (opening != null) {
                    Text(
                        text = opening.first,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        textAlign = TextAlign.Center,
                        fontSize = font.sp,
                        lineHeight = lineHeight,
                    )
                    Spacer(Modifier.height(with(LocalDensity.current) { lineHeight.toDp() }))
                    Text(
                        text = opening.second + " " + marker,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        textAlign = TextAlign.Right,
                        fontSize = font.sp,
                        lineHeight = lineHeight,
                    )
                } else {
                    Text(
                        text = verse.text + " " + marker,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        textAlign = TextAlign.Right,
                        fontSize = font.sp,
                        lineHeight = lineHeight,
                    )
                }
            }
        }

        if (brightness < 1f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (1f - brightness).coerceIn(0f, 1f))),
            )
        }

        if (focus) {
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val hovered by interaction.collectIsHoveredAsState()
            val keyboard by interaction.collectIsFocusedAsState()
            val exitLabel = stringResource(R.string.read_exit)
            val dragExitLabel = stringResource(R.string.read_drag_exit)
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (if (exitX.isFinite()) exitX else 0f).roundToInt(),
                            (if (exitY.isFinite()) exitY else 0f).roundToInt(),
                        )
                    }
                    .onSizeChanged { exitSize = it }
                    .alpha(
                        QiraahReaderLogic.exitOpacity(
                            pressed || hovered || keyboard || highContrast,
                        ),
                    ),
                shape = RoundedCornerShape(percent = 50),
                tonalElevation = 4.dp,
                shadowElevation = 2.dp,
            ) {
                Row {
                    DragHandle(dragExitLabel, ::dragExit)
                    IconButton(
                        onClick = {
                            tools = false
                            changeFocus(false)
                        },
                        interactionSource = interaction,
                        modifier = Modifier.semantics { contentDescription = exitLabel },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_focus_exit),
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }

        if (!onlyExit) {
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val hovered by interaction.collectIsHoveredAsState()
            val keyboard by interaction.collectIsFocusedAsState()
            val dragDockLabel = stringResource(R.string.read_drag_dock)
            Surface(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (if (dockX.isFinite()) dockX else 0f).roundToInt(),
                            (if (dockY.isFinite()) dockY else 0f).roundToInt(),
                        )
                    }
                    .onSizeChanged { dockSize = it }
                    .alpha(
                        QiraahReaderLogic.dockOpacity(
                            focus,
                            pressed || hovered || keyboard || highContrast,
                        ),
                    ),
                shape = RoundedCornerShape(percent = 50),
                tonalElevation = 4.dp,
                shadowElevation = 2.dp,
            ) {
                Row {
                    DragHandle(dragDockLabel, ::dragDock)
                    if (!focus) {
                        val focusLabel = stringResource(R.string.read_focus)
                        IconButton(
                            onClick = {
                                tools = false
                                changeFocus(true)
                            },
                            interactionSource = interaction,
                            modifier = Modifier.semantics { contentDescription = focusLabel },
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_focus_enter),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    val page = current.page.toString()
                    val marked = page in markedPages
                    ReaderButton(
                        icon = if (marked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark,
                        label = stringResource(R.string.read_bookmark),
                        tint = if (marked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                    ) {
                        markedPages = if (marked) markedPages - page else markedPages + page
                        prefs.edit().putStringSet("pages", markedPages).apply()
                    }
                    ReaderButton(R.drawable.ic_bookmark_plus, stringResource(R.string.read_save)) {
                        dialog = "verse"
                    }
                    ReaderButton(R.drawable.ic_settings, stringResource(R.string.read_settings)) {
                        dialog = "settings"
                    }
                }
            }
        }
    }

    if (dialog.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { dialog = "" },
            title = {
                Text(
                    stringResource(
                        if (dialog == "verse") R.string.read_save else R.string.read_settings,
                    ),
                )
            },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (dialog == "verse") {
                        list.layoutInfo.visibleItemsInfo.forEach { item ->
                            val verse = book.verses[item.index]
                            TextButton(
                                onClick = {
                                    savedVerses = if (verse.key in savedVerses) {
                                        savedVerses - verse.key
                                    } else {
                                        savedVerses + verse.key
                                    }
                                    prefs.edit().putStringSet("verses", savedVerses).apply()
                                    dialog = ""
                                },
                            ) {
                                Column {
                                    Text(
                                        (if (verse.key in savedVerses) "✓ " else "") +
                                            stringResource(
                                                R.string.read_verse_reference,
                                                verse.key,
                                                verse.page,
                                            ),
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        verse.text.take(36) + "…",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    } else {
                        Text(stringResource(R.string.read_size, font))
                        Slider(
                            value = font.toFloat(),
                            onValueChange = { font = it.toInt() },
                            onValueChangeFinished = { prefs.edit().putInt("font", font).apply() },
                            valueRange = 20f..48f,
                        )
                        Text(
                            stringResource(
                                R.string.read_brightness,
                                (brightness * 100).roundToInt(),
                            ),
                        )
                        Slider(
                            value = brightness,
                            onValueChange = { brightness = QiraahReaderLogic.clampBrightness(it) },
                            valueRange = QiraahReaderLogic.MIN_BRIGHTNESS..1f,
                        )
                        Text(stringResource(R.string.read_contrast))
                        Switch(
                            checked = highContrast,
                            onCheckedChange = {
                                highContrast = it
                                prefs.edit().putBoolean("highContrast", it).apply()
                            },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { dialog = "" }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}

@Composable
private fun SurahCalligraphy(
    surah: Int,
    arabicFallback: String,
    chapterName: String,
    modifier: Modifier = Modifier,
    fallbackSize: TextUnit,
) {
    val context = LocalContext.current
    val artwork by produceState<ImageBitmap?>(null, surah) {
        value = withContext(Dispatchers.IO) { loadSurahArtwork(context, surah) }
    }
    val label = stringResource(R.string.read_surah_heading, surah, chapterName)
    val image = artwork
    if (image == null) {
        Text(
            text = arabicFallback,
            modifier = modifier.semantics { contentDescription = label },
            textAlign = TextAlign.Center,
            fontSize = fallbackSize,
            color = MaterialTheme.colorScheme.onSurface,
        )
    } else {
        Image(
            bitmap = image,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(MaterialTheme.colorScheme.onSurface),
            contentDescription = label,
            modifier = modifier,
            contentScale = ContentScale.Fit,
        )
    }
}

@Composable
private fun DragHandle(label: String, onDrag: (Offset) -> Unit) {
    val currentOnDrag by rememberUpdatedState(onDrag)
    Box(
        modifier = Modifier
            .size(48.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    currentOnDrag(dragAmount)
                }
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_drag),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = LocalContentColor.current,
        )
    }
}

private fun loadSurahArtwork(context: Context, surah: Int): ImageBitmap? = runCatching {
    context.assets.open(QiraahReaderLogic.assetName(surah)).use { stream ->
        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
        BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
    }
}.getOrNull()

@Composable
private fun ReaderButton(
    icon: Int,
    label: String,
    tint: Color = LocalContentColor.current,
    action: () -> Unit,
) {
    IconButton(
        onClick = action,
        modifier = Modifier.semantics { contentDescription = label },
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = tint,
        )
    }
}
