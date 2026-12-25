package com.waktu.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.waktu.app.data.preferences.AppTheme
import com.waktu.app.data.preferences.DisplayMode
import com.waktu.app.data.knowledge.KnowledgeDestinationTarget
import com.waktu.app.ui.SalahScreen
import com.waktu.app.ui.HomeTabScreen
import com.waktu.app.ui.QiraahScreen
import com.waktu.app.ui.SettingsScreen
import com.waktu.app.ui.WaktuTheme
import com.waktu.app.ui.WaktuType
import kotlinx.coroutines.flow.flowOf
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

sealed interface WaktuRoute

private fun encodeNavigationValue(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.toString())

private fun decodeNavigationValue(value: String): String =
    URLDecoder.decode(value, StandardCharsets.UTF_8.toString())

data object HomeRoute : WaktuRoute

data object QiraahRoute : WaktuRoute

data object SalahRoute : WaktuRoute

data object SettingsRoute : WaktuRoute

private fun routeKey(route: WaktuRoute): String = when (route) {
    HomeRoute -> "home"
    QiraahRoute -> "qiraah"
    SalahRoute -> "salah"
    SettingsRoute -> "settings"
}

private fun routeFromKey(key: String): WaktuRoute? = when (key) {
    "home" -> HomeRoute
    "qiraah" -> QiraahRoute
    "adzan", "qibla", "salah" -> SalahRoute
    "settings" -> SettingsRoute
    else -> null
}

internal data class Navigation(
    val route: WaktuRoute = SalahRoute,
    val qibla: Boolean = false,
    val quranIndex: Boolean = false,
    val quranChapter: Int? = null,
    val plannerDate: String? = null,
    val plannerEntryId: String? = null,
    val searchReturnQuery: String? = null,
    val searchReturnRoute: WaktuRoute? = null,
) {
    fun back() = when {
        searchReturnQuery != null -> consumeSearchReturn()
        route == SalahRoute -> null
        else -> copy(route = SalahRoute)
    }
    fun keys(): List<String> = buildList {
        add(if (qibla) "qibla" else "adzan")
        add(routeKey(route))
        plannerDate?.let { add("plannerDate=${encodeNavigationValue(it)}") }
        plannerEntryId?.let { add("plannerEntry=${encodeNavigationValue(it)}") }
        if (quranIndex) add("quranIndex=${quranChapter ?: ""}")
        searchReturnQuery?.let { add("searchQuery=${encodeNavigationValue(it)}") }
        searchReturnRoute?.let { add("searchOrigin=${routeKey(it)}") }
    }

    fun launchPlanner(date: String, entryId: String?) =
        copy(
            route = HomeRoute,
            plannerDate = date,
            plannerEntryId = entryId,
            quranIndex = false,
            quranChapter = null,
        )

    fun consumePlannerLaunch() = copy(plannerDate = null, plannerEntryId = null)

    fun launchQuran(chapter: Int?) =
        copy(
            route = QiraahRoute,
            quranIndex = true,
            quranChapter = chapter,
            plannerDate = null,
            plannerEntryId = null,
        )

    fun consumeQuranLaunch() = copy(quranIndex = false, quranChapter = null)

    fun rememberSearchReturn(query: String, origin: WaktuRoute) =
        copy(searchReturnQuery = query, searchReturnRoute = origin)

    fun consumeSearchReturn() =
        copy(
            route = searchReturnRoute ?: route,
            quranIndex = false,
            quranChapter = null,
            plannerDate = null,
            plannerEntryId = null,
            searchReturnQuery = null,
            searchReturnRoute = null,
        )

    fun clearTransientContext() =
        copy(
            quranIndex = false,
            quranChapter = null,
            plannerDate = null,
            plannerEntryId = null,
            searchReturnQuery = null,
            searchReturnRoute = null,
        )

    companion object {
        fun restore(keys: List<String>): Navigation {
            val tab = keys.lastOrNull { it == "qibla" || it == "adzan" }
            val values = keys.drop(2).associate {
                val separator = it.indexOf('=')
                if (separator < 0) it to "" else it.substring(0, separator) to it.substring(separator + 1)
            }
            val origin = values["searchOrigin"]?.let(::routeFromKey)
            return Navigation(
                route = keys.mapNotNull(::routeFromKey).lastOrNull() ?: SalahRoute,
                qibla = tab == "qibla",
                quranIndex = values.containsKey("quranIndex"),
                quranChapter = values["quranIndex"]?.toIntOrNull(),
                plannerDate = values["plannerDate"]?.let(::decodeNavigationValue),
                plannerEntryId = values["plannerEntry"]?.let(::decodeNavigationValue),
                searchReturnQuery = values["searchQuery"]?.let(::decodeNavigationValue),
                searchReturnRoute = origin,
            )
        }
    }
}

private val BackStackSaver = listSaver<MutableState<Navigation>, String>(
    save = { it.value.keys() },
    restore = { mutableStateOf(Navigation.restore(it)) },
)

private data class BottomDestination(
    val route: WaktuRoute,
    val labelRes: Int,
    val icon: Int,
)

private val bottomDestinations = listOf(
    BottomDestination(HomeRoute, R.string.tab_home, R.drawable.ic_home),
    BottomDestination(QiraahRoute, R.string.tab_qiraah, R.drawable.ic_qiraah),
    BottomDestination(SalahRoute, R.string.tab_salah, R.drawable.ic_salah),
    BottomDestination(SettingsRoute, R.string.tab_settings, R.drawable.ic_settings),
)

@Composable
fun WaktuApp() {
    val context = LocalContext.current
    val container = (context.applicationContext as? WaktuApplication)?.container
    val themeFlow = container?.appearanceStore?.theme ?: flowOf(AppTheme.default)
    val theme by themeFlow.collectAsStateWithLifecycle(initialValue = AppTheme.default)
    val modeFlow = container?.appearanceStore?.mode ?: flowOf(DisplayMode.SYSTEM)
    val mode by modeFlow.collectAsStateWithLifecycle(initialValue = DisplayMode.SYSTEM)
    var navigation by rememberSaveable(saver = BackStackSaver) { mutableStateOf(Navigation()) }
    var qiraahFocused by rememberSaveable { mutableStateOf(false) }
    var restoredSearchQuery by rememberSaveable { mutableStateOf<String?>(null) }
    // The dock is measured instead of assumed: 84 dp was an estimate that clipped at large type.
    val density = LocalDensity.current
    var dockHeight by remember { mutableStateOf(84.dp) }

    fun select(route: WaktuRoute) {
        navigation = navigation.clearTransientContext().copy(route = route)
    }

    fun goBack() {
        if (navigation.searchReturnQuery != null) {
            restoredSearchQuery = navigation.searchReturnQuery
            navigation = navigation.consumeSearchReturn()
        } else {
            navigation.back()?.let { navigation = it }
        }
    }

    BackHandler(
        enabled = navigation.route != SalahRoute || navigation.searchReturnQuery != null,
        onBack = ::goBack,
    )
    val darkTheme = mode.isDark(isSystemInDarkTheme())

    WaktuTheme(theme = theme, darkTheme = darkTheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            val waveBase = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
            val waveAccent = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.28f)
            Canvas(Modifier.matchParentSize()) {
                val boundary = size.height * 0.40f
                val first = Path().apply {
                    moveTo(0f, boundary + size.height * .10f)
                    cubicTo(
                        size.width * .18f,
                        boundary,
                        size.width * .32f,
                        boundary,
                        size.width * .5f,
                        boundary,
                    )
                    cubicTo(
                        size.width * .68f,
                        boundary + size.height * .01f,
                        size.width * .83f,
                        boundary + size.height * .12f,
                        size.width,
                        boundary + size.height * .05f,
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(first, waveBase)
                val second = Path().apply {
                    moveTo(0f, boundary + size.height * .22f)
                    cubicTo(
                        size.width * .22f,
                        boundary + size.height * .16f,
                        size.width * .37f,
                        boundary + size.height * .27f,
                        size.width * .58f,
                        boundary + size.height * .18f,
                    )
                    cubicTo(
                        size.width * .75f,
                        boundary + size.height * .10f,
                        size.width * .88f,
                        boundary + size.height * .22f,
                        size.width,
                        boundary + size.height * .15f,
                    )
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(second, waveAccent)
            }
            NavDisplay(
                backStack = listOf(navigation.route),
                onBack = ::goBack,
                entryProvider = { key ->
                    when (key) {
                        HomeRoute -> NavEntry(key) {
                            HomeTabScreen(
                                bottomPadding = dockHeight,
                                plannerDate = navigation.plannerDate?.let {
                                    runCatching { java.time.LocalDate.parse(it) }.getOrNull()
                                },
                                plannerEntryId = navigation.plannerEntryId,
                                onPlannerConsumed = {
                                    navigation = navigation.consumePlannerLaunch()
                                },
                            )
                        }

                        QiraahRoute -> NavEntry(key) {
                            // The reading surface owns its own layout; the dock yields while it
                            // reports focus so reading is not clipped by navigation chrome.
                            QiraahScreen(
                                onFocusChange = { qiraahFocused = it },
                                openQuran = navigation.quranIndex,
                                openQuranChapter = navigation.quranChapter,
                                onQuranLaunchConsumed = {
                                    navigation = navigation.consumeQuranLaunch()
                                },
                                searchReturnQuery = restoredSearchQuery,
                                onSearchReturnConsumed = { restoredSearchQuery = null },
                                onReaderSearchBack = {
                                    if (navigation.searchReturnQuery != null) goBack()
                                },
                                onOpenDestination = { target, targetId, query ->
                                    val fromSearch = query.isNotBlank()
                                    if (fromSearch) {
                                        navigation = navigation.rememberSearchReturn(query, QiraahRoute)
                                    }
                                    when (target) {
                                        KnowledgeDestinationTarget.HOME ->
                                            navigation = navigation.copy(route = HomeRoute)
                                        KnowledgeDestinationTarget.QURAN ->
                                            navigation = navigation.launchQuran(targetId?.toIntOrNull())
                                        KnowledgeDestinationTarget.SALAH ->
                                            navigation = navigation.copy(route = SalahRoute)
                                        KnowledgeDestinationTarget.SETTINGS ->
                                            navigation = navigation.copy(route = SettingsRoute)
                                        KnowledgeDestinationTarget.MUKTAYAT,
                                        KnowledgeDestinationTarget.NOTES -> Unit
                                        KnowledgeDestinationTarget.PLANNER ->
                                            targetId?.let { id ->
                                                val separator = id.indexOf('|')
                                                val date = if (separator >= 0) id.take(separator) else id
                                                val entry = if (separator >= 0) id.drop(separator + 1) else null
                                                navigation = navigation.launchPlanner(date, entry)
                                            }
                                    }
                                },
                                theme = theme,
                                darkTheme = darkTheme,
                                bottomPadding = dockHeight,
                            )
                        }

                        SalahRoute -> NavEntry(key) {
                            SalahScreen(
                                qibla = navigation.qibla,
                                onSelect = { navigation = navigation.copy(qibla = it) },
                                onOpenSettings = { select(SettingsRoute) },
                                bottomPadding = dockHeight,
                            )
                        }

                        SettingsRoute -> NavEntry(key) {
                            SettingsScreen(
                                onBack = ::goBack,
                                bottomPadding = dockHeight,
                            )
                        }

                        else -> NavEntry(key) { }
                    }
                },
            )
            if (!qiraahFocused) {
                val safeBottom = with(density) {
                    WindowInsets.safeDrawing.getBottom(density).toDp()
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
                        )
                        .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
                        .onSizeChanged { size ->
                            dockHeight = with(density) { size.height.toDp() } +
                                safeBottom + 12.dp + 8.dp
                        },
                    shape = RoundedCornerShape(percent = 50),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.90f),
                    tonalElevation = 0.dp,
                    shadowElevation = 6.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val current = navigation.route
                        bottomDestinations.forEach { destination ->
                            val selected = current == destination.route
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .selectable(
                                        selected = selected,
                                        onClick = { select(destination.route) },
                                        role = Role.Tab,
                                    )
                                    .padding(horizontal = 2.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                            ) {
                                Icon(
                                    painter = painterResource(destination.icon),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = stringResource(destination.labelRes),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = WaktuType.navigation,
                                        lineHeight = 14.sp,
                                    ),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
