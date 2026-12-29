package com.waktu.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.waktu.app.R
import com.waktu.app.data.knowledge.KnowledgeCollection
import com.waktu.app.data.knowledge.KnowledgeDocument
import com.waktu.app.data.knowledge.KnowledgeHitKind
import com.waktu.app.data.knowledge.GlobalKnowledgeHit
import com.waktu.app.data.knowledge.KnowledgeLearning
import com.waktu.app.data.knowledge.KnowledgeNote
import com.waktu.app.data.knowledge.KnowledgeNoteFilter
import com.waktu.app.data.knowledge.KnowledgeNoteFilters
import com.waktu.app.data.knowledge.KnowledgeText
import com.waktu.app.data.knowledge.KnowledgeDestinationTarget
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val UNFILED_FILTER = ""

private data class PaneSpec(
    val pane: KnowledgePane,
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
    val iconRes: Int,
)

private val PANES = listOf(
    PaneSpec(KnowledgePane.RECENTS, R.string.knowledge_pane_recents, R.string.knowledge_pane_recents_desc, R.drawable.ic_recents),
    PaneSpec(KnowledgePane.BROWSE, R.string.knowledge_pane_browse, R.string.knowledge_pane_browse_desc, R.drawable.ic_browse),
    PaneSpec(KnowledgePane.LEARNINGS, R.string.knowledge_pane_learnings, R.string.knowledge_pane_learnings_desc, R.drawable.ic_learnings),
    PaneSpec(KnowledgePane.BAITULHIKMAH, R.string.knowledge_pane_baitulhikmah, R.string.knowledge_pane_baitulhikmah_desc, R.drawable.ic_baitulhikmah),
    PaneSpec(KnowledgePane.MUKTAYAT, R.string.knowledge_pane_muktayat, R.string.knowledge_pane_muktayat_desc, R.drawable.ic_muktayat),
    PaneSpec(KnowledgePane.NOTES, R.string.knowledge_pane_notes, R.string.knowledge_pane_notes_desc, R.drawable.ic_notes),
)

/**
 * Local-only Knowledge surface. Imported plain text, collections, notes and saved passages are
 * stored in app-private storage; search is a plain case-insensitive scan. No AI, network or
 * generated content is used in this release.
 */
@Composable
fun KnowledgeScreen(
    bottomPadding: Dp = 0.dp,
    viewModel: KnowledgeViewModel = viewModel(factory = KnowledgeViewModel.Factory),
    initialQuery: String? = null,
    onInitialQueryConsumed: () -> Unit = {},
    onOpenDestination: (KnowledgeDestinationTarget, String?, String) -> Unit = { _, _, _ -> },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingShelf by remember { mutableStateOf<String?>(null) }
    var drawerOpen by rememberSaveable { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.import(uris, shelfName = pendingShelf)
        pendingShelf = null
    }
    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) {
            viewModel.setQuery(initialQuery)
            onInitialQueryConsumed()
        }
    }

    fun launchImport(shelfName: String? = null) {
        pendingShelf = shelfName
        importLauncher.launch(arrayOf("text/plain", "text/markdown", "text/*"))
    }

    val message = state.messageRes?.let { res ->
        state.messageArg?.let { arg -> stringResource(res, arg) } ?: stringResource(res)
    }
    LaunchedEffect(message) {
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }

    BackHandler(
        enabled = drawerOpen || state.pane != KnowledgePane.LANDING || state.readerDocumentId != null,
    ) {
        if (drawerOpen) drawerOpen = false else viewModel.back()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        KnowledgeHeader(
            state = state,
            query = state.query,
            onQueryChange = { query ->
                if (state.pane != KnowledgePane.SEARCH) {
                    viewModel.openPane(KnowledgePane.SEARCH)
                }
                viewModel.setQuery(query)
            },
            onClearQuery = viewModel::clearSearch,
            onBack = viewModel::back,
            onToggleSearch = {
                if (state.pane == KnowledgePane.SEARCH) {
                    viewModel.openPane(KnowledgePane.LANDING)
                } else {
                    viewModel.openPane(KnowledgePane.SEARCH)
                }
            },
            onToggleLayout = viewModel::toggleLayout,
            onOpenDrawer = { drawerOpen = true },
        )
        if (state.pane != KnowledgePane.LANDING) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }

        when {
            !state.loaded -> LoadingNotice(Modifier.weight(1f))
            state.loadFailed -> StorageErrorPane(
                modifier = Modifier.weight(1f),
                onRetry = viewModel::reload,
            )
            state.readerDocumentId != null -> ReaderPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                onDelete = viewModel::deleteDocument,
            )
            state.pane == KnowledgePane.LANDING -> LandingContent(
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                listLayout = state.listLayout,
                paneOrder = state.paneOrder,
                onOpenPane = viewModel::openPane,
                onMovePane = viewModel::movePane,
                notesState = state,
                onSaveNote = viewModel::saveNote,
                onDeleteNote = viewModel::deleteNote,
                onSetNoteFilter = viewModel::setNoteFilter,
                onSetNoteCompleted = viewModel::setNoteCompleted,
            )
            state.pane == KnowledgePane.RECENTS -> RecentsPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                onOpen = viewModel::openDocument,
                onDelete = viewModel::deleteDocument,
            )
            state.pane == KnowledgePane.BROWSE -> BrowsePane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                onImport = { launchImport() },
                onSelectFilter = viewModel::selectCollection,
                onCreateCollection = viewModel::createCollection,
                onDeleteCollection = viewModel::deleteCollection,
                onAssign = viewModel::assignCollection,
                onOpen = viewModel::openDocument,
                onDelete = viewModel::deleteDocument,
            )
            state.pane == KnowledgePane.LEARNINGS -> LearningsPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                onAdd = viewModel::addLearning,
                onDelete = viewModel::deleteLearning,
            )
            state.pane == KnowledgePane.NOTES -> NotesPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                onSave = viewModel::saveNote,
                onDelete = viewModel::deleteNote,
                onSetFilter = viewModel::setNoteFilter,
                onSetCompleted = viewModel::setNoteCompleted,
            )
            state.pane == KnowledgePane.BAITULHIKMAH -> ShelfPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                titleRes = R.string.knowledge_pane_baitulhikmah,
                descRes = R.string.knowledge_pane_baitulhikmah_desc,
                shelfName = stringResource(R.string.knowledge_pane_baitulhikmah),
                onImportHere = { name -> launchImport(name) },
                onOpen = viewModel::openDocument,
                onDelete = viewModel::deleteDocument,
            )
            state.pane == KnowledgePane.MUKTAYAT -> ShelfPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                titleRes = R.string.knowledge_pane_muktayat,
                descRes = R.string.knowledge_pane_muktayat_desc,
                shelfName = stringResource(R.string.knowledge_pane_muktayat),
                onImportHere = { name -> launchImport(name) },
                onOpen = viewModel::openDocument,
                onDelete = viewModel::deleteDocument,
            )
            else -> SearchPane(
                state = state,
                modifier = Modifier.weight(1f),
                bottomPadding = bottomPadding,
                onOpenDocument = viewModel::openDocument,
                onOpenDestination = { target, targetId, query ->
                    when (target) {
                        com.waktu.app.data.knowledge.KnowledgeDestinationTarget.MUKTAYAT ->
                            viewModel.openPane(KnowledgePane.MUKTAYAT)
                        com.waktu.app.data.knowledge.KnowledgeDestinationTarget.NOTES ->
                            viewModel.openPane(KnowledgePane.NOTES)
                        else -> onOpenDestination(target, targetId, query)
                    }
                },
            )
        }
    }
    if (drawerOpen) {
        KnowledgeDrawer(
            state = state,
            onDismiss = { drawerOpen = false },
            onOpenPane = {
                drawerOpen = false
                viewModel.openPane(it)
            },
            onToggleLayout = {
                drawerOpen = false
                viewModel.toggleLayout()
            },
        )
    }
}

@Composable
private fun KnowledgeHeader(
    state: KnowledgeUiState,
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onBack: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleLayout: () -> Unit,
    onOpenDrawer: () -> Unit,
) {
    val landing = state.pane == KnowledgePane.LANDING && state.readerDocumentId == null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!landing) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = stringResource(R.string.knowledge_back),
                )
            }
            Text(
                text = stringResource(R.string.knowledge_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (landing || state.pane == KnowledgePane.SEARCH) {
            SearchField(
                query = query,
                onQueryChange = onQueryChange,
                onClear = onClearQuery,
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onToggleSearch) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = stringResource(R.string.knowledge_search),
                )
            }
        }
        IconButton(onClick = onOpenDrawer) {
            Icon(
                painter = painterResource(R.drawable.ic_menu),
                contentDescription = stringResource(R.string.knowledge_open_menu),
            )
        }
    }
}

@Composable
private fun KnowledgeDrawer(
    state: KnowledgeUiState,
    onDismiss: () -> Unit,
    onOpenPane: (KnowledgePane) -> Unit,
    onToggleLayout: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
            .clickable(onClick = onDismiss),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.82f)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .clickable(enabled = false, onClick = {})
                .padding(horizontal = 20.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.knowledge_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            PANES.forEach { spec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenPane(spec.pane) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(spec.iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(spec.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleLayout)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (state.listLayout) R.string.knowledge_layout_grid else R.string.knowledge_layout_list,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.knowledge_search_hint)) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                TextButton(onClick = onClear) {
                    Text(stringResource(R.string.knowledge_search_clear))
                }
            }
        },
    )
}

@Composable
private fun LandingContent(
    modifier: Modifier,
    bottomPadding: Dp,
    listLayout: Boolean,
    paneOrder: List<KnowledgePane>,
    onOpenPane: (KnowledgePane) -> Unit,
    onMovePane: (Int, Int) -> Unit,
    notesState: KnowledgeUiState,
    onSaveNote: (String?, String, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onSetNoteFilter: (KnowledgeNoteFilter) -> Unit,
    onSetNoteCompleted: (String, Boolean) -> Unit,
) {
    val order = paneOrder.mapNotNull { pane -> PANES.firstOrNull { it.pane == pane } }
    val pages = order.chunked(4)
    val pagerState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = pagerState)
    val gridStates = pages.map { rememberLazyGridState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragTarget by remember { mutableStateOf<Int?>(null) }
    var dragPage by remember { mutableStateOf(0) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding + 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "knowledge-pages") {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        RoundedCornerShape(20.dp),
                    )
                    .padding(vertical = 12.dp),
            ) {
                val pageWidth = (maxWidth - 24.dp).coerceAtLeast(1.dp)
                val pageWidthPx = with(LocalDensity.current) { pageWidth.toPx() }
                val cardHeight = if (listLayout) {
                    88.dp
                } else {
                    ((pageWidth - 10.dp) / 2f).coerceAtLeast(1.dp) / 1.55f
                }
                val rowCount = if (listLayout) 4 else 2
                val gapCount = (rowCount - 1).coerceAtLeast(0)
                val panelHeight = 24.dp + (cardHeight * rowCount) + (10.dp * gapCount) + 34.dp
                val currentPage = (pagerState.firstVisibleItemIndex + 1).coerceIn(1, pages.size.coerceAtLeast(1))
                val pageDescription = stringResource(
                    R.string.knowledge_page_position,
                    currentPage,
                    pages.size.coerceAtLeast(1),
                )
                LazyRow(
                    state = pagerState,
                    flingBehavior = flingBehavior,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(panelHeight)
                        .semantics { contentDescription = pageDescription }
                        .pointerInput(pages.size, pageWidthPx) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { position ->
                                    val pageIndex = pagerState.firstVisibleItemIndex
                                        .coerceIn(0, pages.lastIndex.coerceAtLeast(0))
                                    val cells = if (listLayout) {
                                        pages[pageIndex].indices.map { index ->
                                            DragCell(
                                                index,
                                                0,
                                                (index * (88.dp.toPx() + 10.dp.toPx())).toInt(),
                                                pageWidthPx.toInt(),
                                                88.dp.toPx().toInt(),
                                            )
                                        }
                                    } else {
                                        gridStates[pageIndex].layoutInfo.visibleItemsInfo.map {
                                            DragCell(it.index, it.offset.x, it.offset.y, it.size.width, it.size.height)
                                        }
                                    }
                                    val pageOffset = pagerState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == pageIndex }?.offset ?: 0
                                    val source = dragCellAt(
                                        cells,
                                        Offset(position.x - pageOffset, position.y),
                                    )
                                    if (source != null && source < pages[pageIndex].size) {
                                        dragPage = pageIndex
                                        draggedIndex = pageIndex * 4 + source
                                        dragTarget = draggedIndex
                                        dragOffset = Offset.Zero
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                },
                                onDrag = { change, amount ->
                                    if (draggedIndex == null) return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    dragOffset += amount
                                    val nextPage = dragEdgePage(
                                        x = change.position.x,
                                        width = pageWidthPx,
                                        page = pagerState.firstVisibleItemIndex,
                                        pageCount = pages.size,
                                    )
                                    if (nextPage != null && nextPage != dragPage) {
                                        dragPage = nextPage
                                        dragOffset = Offset.Zero
                                        scope.launch { pagerState.animateScrollToItem(nextPage) }
                                    }
                                    val activePage = dragPage.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
                                    val cells = if (listLayout) {
                                        pages[activePage].indices.map { index ->
                                            DragCell(
                                                index,
                                                0,
                                                (index * (88.dp.toPx() + 10.dp.toPx())).toInt(),
                                                pageWidthPx.toInt(),
                                                88.dp.toPx().toInt(),
                                            )
                                        }
                                    } else {
                                        gridStates[activePage].layoutInfo.visibleItemsInfo.map {
                                            DragCell(it.index, it.offset.x, it.offset.y, it.size.width, it.size.height)
                                        }
                                    }
                                    val pageOffset = pagerState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == activePage }?.offset ?: 0
                                    dragCellAt(
                                        cells,
                                        Offset(
                                             (change.position.x - pageOffset).coerceIn(0f, pageWidthPx),
                                             change.position.y,
                                         ),
                                    )?.let { localTarget ->
                                        if (localTarget < pages[activePage].size) {
                                            dragTarget = activePage * 4 + localTarget
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val source = draggedIndex
                                    val target = dragTarget
                                    if (source != null && target != null && source != target) {
                                        onMovePane(source, target)
                                    }
                                    draggedIndex = null
                                    dragTarget = null
                                    dragOffset = Offset.Zero
                                },
                                onDragCancel = {
                                    draggedIndex = null
                                    dragTarget = null
                                    dragOffset = Offset.Zero
                                },
                            )
                        },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    pages.forEachIndexed { pageIndex, page ->
                        item(key = "knowledge-page-$pageIndex") {
                            if (listLayout) {
                                Column(
                                    modifier = Modifier
                                        .width(pageWidth)
                                        .height(panelHeight - 34.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    page.forEachIndexed { localIndex, spec ->
                                        val globalIndex = pageIndex * 4 + localIndex
                                        PaneCard(
                                            spec = spec,
                                            listLayout = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(88.dp)
                                                .offset {
                                                    if (draggedIndex == globalIndex) {
                                                        IntOffset(dragOffset.x.toInt(), dragOffset.y.toInt())
                                                    } else IntOffset.Zero
                                                },
                                            onMoveEarlier = if (globalIndex > 0) {
                                                { onMovePane(globalIndex, globalIndex - 1) }
                                            } else null,
                                            onMoveLater = if (globalIndex < order.lastIndex) {
                                                { onMovePane(globalIndex, globalIndex + 1) }
                                            } else null,
                                            onClick = { onOpenPane(spec.pane) },
                                        )
                                    }
                                }
                            } else LazyVerticalGrid(
                                state = gridStates[pageIndex],
                                columns = GridCells.Fixed(2),
                                modifier = Modifier
                                    .width(pageWidth)
                                    .height(panelHeight - 34.dp),
                                contentPadding = PaddingValues(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                itemsIndexed(page, key = { _, spec -> spec.pane.name }) { localIndex, spec ->
                                    val globalIndex = pageIndex * 4 + localIndex
                                    PaneCard(
                                        spec = spec,
                                        listLayout = listLayout,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (listLayout) Modifier.height(88.dp)
                                                else Modifier.aspectRatio(1.55f),
                                            )
                                            .offset {
                                                if (draggedIndex == globalIndex) {
                                                    IntOffset(dragOffset.x.toInt(), dragOffset.y.toInt())
                                                } else {
                                                    IntOffset.Zero
                                                }
                                            },
                                        onMoveEarlier = if (globalIndex > 0) {
                                            { onMovePane(globalIndex, globalIndex - 1) }
                                        } else null,
                                        onMoveLater = if (globalIndex < order.lastIndex) {
                                            { onMovePane(globalIndex, globalIndex + 1) }
                                        } else null,
                                        onClick = { onOpenPane(spec.pane) },
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(34.dp)
                        .semantics { contentDescription = pageDescription },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.rectangle_ellipsis),
                        contentDescription = pageDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
        item(key = "knowledge-inline-notes") {
            NotesPane(
                state = notesState,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                    )
                    .padding(top = 8.dp),
                bottomPadding = 0.dp,
                onSave = onSaveNote,
                onDelete = onDeleteNote,
                onSetFilter = onSetNoteFilter,
                onSetCompleted = onSetNoteCompleted,
                inline = true,
            )
        }
    }
}

internal data class DragCell(
    val index: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

internal fun dragCellAt(cells: List<DragCell>, point: Offset): Int? =
    cells.firstOrNull { cell ->
        point.x >= cell.left &&
            point.x < cell.left + cell.width &&
            point.y >= cell.top &&
            point.y < cell.top + cell.height
    }?.index

internal fun dragEdgePage(
    x: Float,
    width: Float,
    page: Int,
    pageCount: Int,
): Int? = when {
    x < width * 0.12f && page > 0 -> page - 1
    x > width * 0.88f && page < pageCount - 1 -> page + 1
    else -> null
}

@Composable
private fun PaneCard(
    spec: PaneSpec,
    listLayout: Boolean,
    modifier: Modifier,
    onMoveEarlier: (() -> Unit)?,
    onMoveLater: (() -> Unit)?,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp, topStart = 14.dp, topEnd = 14.dp)
    val brush = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    )
    val moveEarlierLabel = stringResource(R.string.knowledge_move_earlier)
    val moveLaterLabel = stringResource(R.string.knowledge_move_later)
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(brush)
                .clickable(onClick = onClick)
                .semantics {
                    customActions = buildList {
                        onMoveEarlier?.let { action ->
                            add(CustomAccessibilityAction(moveEarlierLabel) { action(); true })
                        }
                        onMoveLater?.let { action ->
                            add(CustomAccessibilityAction(moveLaterLabel) { action(); true })
                        }
                    }
                }
                .padding(12.dp),
        ) {
            if (listLayout) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PaneMonogram(spec.iconRes)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(spec.labelRes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(spec.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    Icon(
                        painter = painterResource(spec.iconRes),
                        contentDescription = stringResource(spec.descRes),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(30.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(spec.labelRes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(spec.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                /* The list layout remains available from the overflow menu. */
                /*
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    PaneMonogram(spec.iconRes)
                    Column {
                        Text(
                            text = stringResource(spec.labelRes),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(spec.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                */
            }
        }
    }
}

@Composable
private fun PaneMonogram(@androidx.annotation.DrawableRes iconRes: Int) {
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        modifier = Modifier.size(28.dp),
        tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
    )
}

@Composable
private fun RecentsPane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<KnowledgeDocument?>(null) }
    val documents = remember(state.store.documents) {
        state.store.documents.sortedWith(
            compareByDescending<KnowledgeDocument> { it.lastOpenedAt ?: Long.MIN_VALUE }
                .thenByDescending { it.importedAt },
        )
    }
    Column(modifier = modifier.fillMaxWidth()) {
        PaneHeading(R.string.knowledge_pane_recents, R.string.knowledge_pane_recents_desc)
        if (documents.isEmpty()) {
            EmptyNotice(R.string.knowledge_empty_recents)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(documents, key = { it.id }) { document ->
                    DocumentRow(
                        document = document,
                        subtitle = documentMeta(document),
                        onOpen = { onOpen(document.id) },
                        onDelete = { pendingDelete = document },
                    )
                }
            }
        }
    }
    pendingDelete?.let { document ->
        ConfirmDialog(
            titleRes = R.string.knowledge_document_delete_title,
            text = stringResource(R.string.knowledge_document_delete_text, document.title),
            onConfirm = { onDelete(document.id); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun BrowsePane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    onImport: () -> Unit,
    onSelectFilter: (String?) -> Unit,
    onCreateCollection: (String) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onAssign: (String, String?) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showCollectionDialog by rememberSaveable { mutableStateOf(false) }
    var pendingCollectionDelete by remember { mutableStateOf<KnowledgeCollection?>(null) }
    var pendingDocumentDelete by remember { mutableStateOf<KnowledgeDocument?>(null) }
    var assignDocument by remember { mutableStateOf<KnowledgeDocument?>(null) }

    val filter = state.collectionFilter
    val documents = remember(state.store.documents, filter) {
        when {
            filter == null -> state.store.documents
            filter == UNFILED_FILTER -> state.store.documents.filter { it.collectionId == null }
            else -> state.store.documents.filter { it.collectionId == filter }
        }.sortedBy { it.title.lowercase() }
    }
    val selectedCollection = filter
        ?.takeIf { it.isNotEmpty() }
        ?.let { id -> state.store.collections.firstOrNull { it.id == id } }

    Column(modifier = modifier.fillMaxWidth()) {
        PaneHeading(R.string.knowledge_pane_browse, R.string.knowledge_pane_browse_desc)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = onImport) {
                Text(stringResource(R.string.knowledge_import))
            }
            OutlinedButton(onClick = { showCollectionDialog = true }) {
                Text(stringResource(R.string.knowledge_collection_new))
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = filter == null,
                    onClick = { onSelectFilter(null) },
                    label = { Text(stringResource(R.string.knowledge_collection_all)) },
                )
            }
            item {
                FilterChip(
                    selected = filter == UNFILED_FILTER,
                    onClick = { onSelectFilter(UNFILED_FILTER) },
                    label = { Text(stringResource(R.string.knowledge_collection_unfiled)) },
                )
            }
            items(state.store.collections, key = { it.id }) { collection ->
                FilterChip(
                    selected = filter == collection.id,
                    onClick = { onSelectFilter(collection.id) },
                    label = { Text(collection.name) },
                )
            }
        }
        selectedCollection?.let { collection ->
            TextButton(
                onClick = { pendingCollectionDelete = collection },
                modifier = Modifier.padding(horizontal = 20.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.knowledge_collection_delete_action,
                        collection.name,
                    ),
                )
            }
        }
        if (documents.isEmpty()) {
            EmptyNotice(R.string.knowledge_empty_documents)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(documents, key = { it.id }) { document ->
                    val collectionName = state.store.collections
                        .firstOrNull { it.id == document.collectionId }
                        ?.name
                        ?: stringResource(R.string.knowledge_collection_unfiled)
                    DocumentRow(
                        document = document,
                        subtitle = collectionName + " • " + documentMeta(document),
                        onOpen = { onOpen(document.id) },
                        onDelete = { pendingDocumentDelete = document },
                        onAssign = { assignDocument = document },
                    )
                }
            }
        }
    }

    if (showCollectionDialog) {
        CollectionDialog(
            onCreate = { name -> onCreateCollection(name); showCollectionDialog = false },
            onDismiss = { showCollectionDialog = false },
        )
    }
    pendingCollectionDelete?.let { collection ->
        ConfirmDialog(
            titleRes = R.string.knowledge_collection_delete_title,
            text = stringResource(R.string.knowledge_collection_delete_text, collection.name),
            onConfirm = { onDeleteCollection(collection.id); pendingCollectionDelete = null },
            onDismiss = { pendingCollectionDelete = null },
        )
    }
    pendingDocumentDelete?.let { document ->
        ConfirmDialog(
            titleRes = R.string.knowledge_document_delete_title,
            text = stringResource(R.string.knowledge_document_delete_text, document.title),
            onConfirm = { onDelete(document.id); pendingDocumentDelete = null },
            onDismiss = { pendingDocumentDelete = null },
        )
    }
    assignDocument?.let { document ->
        AssignDialog(
            document = document,
            collections = state.store.collections,
            onPick = { collectionId -> onAssign(document.id, collectionId); assignDocument = null },
            onDismiss = { assignDocument = null },
        )
    }
}

@Composable
private fun ShelfPane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    @StringRes titleRes: Int,
    @StringRes descRes: Int,
    shelfName: String,
    onImportHere: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<KnowledgeDocument?>(null) }
    val collection = state.store.collections.firstOrNull {
        it.name.equals(shelfName, ignoreCase = true)
    }
    val documents = remember(state.store.documents, collection?.id) {
        collection?.let { c -> state.store.documents.filter { it.collectionId == c.id } }
            ?: emptyList()
    }
    Column(modifier = modifier.fillMaxWidth()) {
        PaneHeading(titleRes, descRes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Button(onClick = { onImportHere(shelfName) }) {
                Text(stringResource(R.string.knowledge_shelf_import))
            }
        }
        if (documents.isEmpty()) {
            EmptyNotice(R.string.knowledge_empty_shelf)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(documents, key = { it.id }) { document ->
                    DocumentRow(
                        document = document,
                        subtitle = documentMeta(document),
                        onOpen = { onOpen(document.id) },
                        onDelete = { pendingDelete = document },
                    )
                }
            }
        }
    }
    pendingDelete?.let { document ->
        ConfirmDialog(
            titleRes = R.string.knowledge_document_delete_title,
            text = stringResource(R.string.knowledge_document_delete_text, document.title),
            onConfirm = { onDelete(document.id); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun LearningsPane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    onAdd: (String, String, String?) -> Unit,
    onDelete: (String) -> Unit,
) {
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<KnowledgeLearning?>(null) }
    var opened by remember { mutableStateOf<KnowledgeLearning?>(null) }
    val learnings = remember(state.store.learnings) {
        state.store.learnings.sortedByDescending { it.createdAt }
    }
    Column(modifier = modifier.fillMaxWidth()) {
        PaneHeading(R.string.knowledge_pane_learnings, R.string.knowledge_pane_learnings_desc)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Button(onClick = { showAdd = true }) {
                Text(stringResource(R.string.knowledge_learning_add))
            }
        }
        if (learnings.isEmpty()) {
            EmptyNotice(R.string.knowledge_empty_learnings)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(learnings, key = { it.id }) { learning ->
                    LearningRow(
                        learning = learning,
                        onOpen = { opened = learning },
                        onDelete = { pendingDelete = learning },
                    )
                }
            }
        }
    }
    if (showAdd) {
        LearningDialog(
            onSave = { title, body, source ->
                onAdd(title, body, source)
                showAdd = false
            },
            onDismiss = { showAdd = false },
        )
    }
    opened?.let { learning ->
        AlertDialog(
            onDismissRequest = { opened = null },
            title = { Text(learning.title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    learning.sourceTitle?.let {
                        Text(
                            text = stringResource(R.string.knowledge_source, it),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(learning.body, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { opened = null }) {
                    Text(stringResource(R.string.knowledge_close))
                }
            },
        )
    }
    pendingDelete?.let { learning ->
        ConfirmDialog(
            titleRes = R.string.knowledge_learning_delete_title,
            text = stringResource(R.string.knowledge_learning_delete_text, learning.title),
            onConfirm = { onDelete(learning.id); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun NotesPane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    onSave: (String?, String, String) -> Unit,
    onDelete: (String) -> Unit,
    onSetFilter: (KnowledgeNoteFilter) -> Unit,
    onSetCompleted: (String, Boolean) -> Unit,
    inline: Boolean = false,
) {
    var editing by remember { mutableStateOf<KnowledgeNote?>(null) }
    var showNew by rememberSaveable { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<KnowledgeNote?>(null) }
    val notes = remember(state.store.notes) {
        state.store.notes.sortedByDescending { it.updatedAt }
    }
    val filteredNotes = remember(notes, state.noteFilter) {
        KnowledgeNoteFilters.apply(notes, state.noteFilter)
    }
    Column(modifier = modifier.fillMaxWidth()) {
        PaneHeading(R.string.knowledge_pane_notes, R.string.knowledge_pane_notes_desc)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
        ) {
            Button(onClick = { showNew = true }) {
                Text(stringResource(R.string.knowledge_note_add))
            }
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = state.noteFilter == KnowledgeNoteFilter.ALL,
                    onClick = { onSetFilter(KnowledgeNoteFilter.ALL) },
                    label = { Text(stringResource(R.string.knowledge_note_filter_all)) },
                )
            }
            item {
                FilterChip(
                    selected = state.noteFilter == KnowledgeNoteFilter.OPEN,
                    onClick = { onSetFilter(KnowledgeNoteFilter.OPEN) },
                    label = { Text(stringResource(R.string.knowledge_note_filter_open)) },
                )
            }
        }
        if (filteredNotes.isEmpty()) {
            EmptyNotice(R.string.knowledge_empty_notes)
        } else if (inline) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                filteredNotes.forEach { note ->
                    NoteRow(
                        note = note,
                        onOpen = { editing = note },
                        onDelete = { pendingDelete = note },
                        onSetCompleted = { onSetCompleted(note.id, it) },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filteredNotes, key = { it.id }) { note ->
                    NoteRow(
                        note = note,
                        onOpen = { editing = note },
                        onDelete = { pendingDelete = note },
                        onSetCompleted = { onSetCompleted(note.id, it) },
                    )
                }
            }
        }
    }
    if (showNew || editing != null) {
        NoteEditorDialog(
            note = editing,
            onSave = { title, body ->
                onSave(editing?.id, title, body)
                showNew = false
                editing = null
            },
            onDismiss = {
                showNew = false
                editing = null
            },
        )
    }
    pendingDelete?.let { note ->
        ConfirmDialog(
            titleRes = R.string.knowledge_note_delete_title,
            text = stringResource(R.string.knowledge_note_delete_text, note.title),
            onConfirm = { onDelete(note.id); pendingDelete = null },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun SearchPane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    onOpenDocument: (String) -> Unit,
    onOpenDestination: (com.waktu.app.data.knowledge.KnowledgeDestinationTarget, String?, String) -> Unit,
) {
    var openedNote by remember { mutableStateOf<KnowledgeNote?>(null) }
    var openedLearning by remember { mutableStateOf<KnowledgeLearning?>(null) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (state.searching) {
            Text(
                text = stringResource(R.string.knowledge_searching),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
        } else if (state.query.isBlank() || state.results.isEmpty()) {
            EmptyNotice(
                if (state.query.isBlank()) R.string.knowledge_search_hint else R.string.knowledge_empty_search,
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = bottomPadding + 8.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(state.results, key = { it.kind.name + it.id }) { hit ->
                    SearchRow(
                        hit = hit,
                        onClick = {
                            when (hit.kind) {
                                KnowledgeHitKind.DOCUMENT -> onOpenDocument(hit.id)
                                KnowledgeHitKind.NOTE -> openedNote =
                                    state.store.notes.firstOrNull { it.id == hit.id }
                        KnowledgeHitKind.LEARNING -> openedLearning =
                                    state.store.learnings.firstOrNull { it.id == hit.id }
                                KnowledgeHitKind.DESTINATION ->
                                    hit.target?.let { onOpenDestination(it, hit.targetId, state.query) }
                            }
                        },
                    )
                }
            }
        }
    }

    openedNote?.let { note ->
        AlertDialog(
            onDismissRequest = { openedNote = null },
            title = { Text(note.title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(note.body, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { openedNote = null }) {
                    Text(stringResource(R.string.knowledge_close))
                }
            },
        )
    }
    openedLearning?.let { learning ->
        AlertDialog(
            onDismissRequest = { openedLearning = null },
            title = { Text(learning.title) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    learning.sourceTitle?.let {
                        Text(
                            text = stringResource(R.string.knowledge_source, it),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(learning.body, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { openedLearning = null }) {
                    Text(stringResource(R.string.knowledge_close))
                }
            },
        )
    }
}

@Composable
private fun ReaderPane(
    state: KnowledgeUiState,
    modifier: Modifier,
    bottomPadding: Dp,
    onDelete: (String) -> Unit,
) {
    val documentId = state.readerDocumentId ?: return
    val document = state.store.documents.firstOrNull { it.id == documentId }
    var pendingDelete by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(
            text = document?.title ?: state.readerTitle ?: stringResource(R.string.knowledge_untitled),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp),
        )
        document?.let {
            Text(
                text = documentMeta(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        when {
            state.readerLoading -> Text(
                text = stringResource(R.string.knowledge_busy),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            state.readerText.isNullOrEmpty() -> Text(
                text = stringResource(R.string.knowledge_reader_missing),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            else -> Box(modifier = Modifier.weight(1f)) {
                SelectionContainer {
                    Text(
                        text = state.readerText.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(top = 12.dp, bottom = bottomPadding + 12.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { pendingDelete = true }) {
                Text(stringResource(R.string.knowledge_delete))
            }
        }
    }
    if (pendingDelete) {
        ConfirmDialog(
            titleRes = R.string.knowledge_document_delete_title,
            text = stringResource(
                R.string.knowledge_document_delete_text,
                document?.title ?: stringResource(R.string.knowledge_untitled),
            ),
            onConfirm = { onDelete(documentId); pendingDelete = false },
            onDismiss = { pendingDelete = false },
        )
    }
}

@Composable
private fun DocumentRow(
    document: KnowledgeDocument,
    subtitle: String,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onAssign: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = document.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpen) {
                    Text(stringResource(R.string.knowledge_open))
                }
                onAssign?.let { assign ->
                    TextButton(onClick = assign) {
                        Text(stringResource(R.string.knowledge_collection_assign))
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.knowledge_delete))
                }
            }
        }
    }
}

@Composable
private fun LearningRow(
    learning: KnowledgeLearning,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = learning.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = KnowledgeText.preview(learning.body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            learning.sourceTitle?.let {
                Text(
                    text = stringResource(R.string.knowledge_source, it),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.knowledge_delete))
            }
        }
    }
}

@Composable
private fun NoteRow(
    note: KnowledgeNote,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onSetCompleted: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = note.completed,
                    onCheckedChange = onSetCompleted,
                )
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (note.completed) FontWeight.Normal else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = KnowledgeText.preview(note.body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.knowledge_updated_on,
                    formatDate(note.updatedAt),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpen) {
                    Text(stringResource(R.string.knowledge_edit))
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.knowledge_delete))
                }
            }
        }
    }
}

@Composable
private fun SearchRow(hit: GlobalKnowledgeHit, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(
                    when (hit.kind) {
                        KnowledgeHitKind.DOCUMENT -> R.string.knowledge_kind_document
                        KnowledgeHitKind.NOTE -> R.string.knowledge_kind_note
                        KnowledgeHitKind.LEARNING -> R.string.knowledge_kind_learning
                        KnowledgeHitKind.DESTINATION -> R.string.knowledge_title
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = hit.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = hit.snippet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            hit.sourceTitle?.let {
                Text(
                    text = stringResource(R.string.knowledge_source, it),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NoteEditorDialog(
    note: KnowledgeNote?,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable(note?.id) { mutableStateOf(note?.title.orEmpty()) }
    var body by rememberSaveable(note?.id) { mutableStateOf(note?.body.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (note == null) R.string.knowledge_note_add else R.string.knowledge_note_edit,
                ),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.knowledge_title_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(stringResource(R.string.knowledge_note_body)) },
                    minLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(title, body)
                },
                enabled = body.isNotBlank(),
            ) {
                Text(stringResource(R.string.knowledge_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.knowledge_cancel))
            }
        },
    )
}

@Composable
private fun LearningDialog(
    onSave: (String, String, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.knowledge_learning_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.knowledge_title_field)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text(stringResource(R.string.knowledge_learning_body)) },
                    minLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp),
                )
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text(stringResource(R.string.knowledge_learning_source)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title, body, source.ifBlank { null }) },
                enabled = body.isNotBlank(),
            ) {
                Text(stringResource(R.string.knowledge_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.knowledge_cancel))
            }
        },
    )
}

@Composable
private fun CollectionDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.knowledge_collection_new)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.knowledge_collection_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.knowledge_collection_create))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.knowledge_cancel))
            }
        },
    )
}

@Composable
private fun AssignDialog(
    document: KnowledgeDocument,
    collections: List<KnowledgeCollection>,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.knowledge_collection_assign)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = document.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(null) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = document.collectionId == null, onClick = null)
                    Text(
                        text = stringResource(R.string.knowledge_collection_unfiled),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                collections.forEach { collection ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(collection.id) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = document.collectionId == collection.id,
                            onClick = null,
                        )
                        Text(
                            text = collection.name,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.knowledge_cancel))
            }
        },
    )
}

@Composable
private fun ConfirmDialog(
    @StringRes titleRes: Int,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.knowledge_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.knowledge_cancel))
            }
        },
    )
}

@Composable
private fun PaneHeading(@StringRes titleRes: Int, @StringRes descRes: Int) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(descRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyNotice(@StringRes textRes: Int) {
    Text(
        text = stringResource(textRes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
    )
}

@Composable
private fun StorageErrorPane(modifier: Modifier, onRetry: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.knowledge_store_unreadable),
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = onRetry) {
            Text(stringResource(R.string.knowledge_retry))
        }
    }
}

@Composable
private fun LoadingNotice(modifier: Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.knowledge_busy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun documentMeta(document: KnowledgeDocument): String {
    val imported = stringResource(
        R.string.knowledge_imported_on,
        formatDate(document.importedAt),
    )
    val chars = stringResource(R.string.knowledge_chars, document.charCount)
    return "$imported • $chars"
}

@Composable
private fun formatDate(epochMillis: Long): String {
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) {
        DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    }
    return Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(formatter)
}
