@file:Suppress("TooManyFunctions")

package com.po4yka.runatal.ui.navigation

import androidx.compose.ui.res.stringResource
import com.po4yka.runatal.R
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.MutableState
import com.po4yka.runatal.ui.screens.quotelist.QuoteFilter
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.Scene
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.ui.screens.about.AboutScreen
import com.po4yka.runatal.ui.screens.addeditquote.AddEditQuoteScreen
import com.po4yka.runatal.ui.screens.archive.ArchiveScreen
import com.po4yka.runatal.ui.screens.history.ReadingHistoryScreen
import com.po4yka.runatal.ui.screens.notificationsettings.NotificationSettingsScreen
import com.po4yka.runatal.ui.screens.onboarding.OnboardingScreen
import com.po4yka.runatal.ui.screens.packs.PackDetailScreen
import com.po4yka.runatal.ui.screens.packs.PacksScreen
import com.po4yka.runatal.ui.screens.profile.ProfileScreen
import com.po4yka.runatal.ui.screens.quote.QuoteReader
import com.po4yka.runatal.ui.screens.quote.QuoteScreen
import com.po4yka.runatal.ui.screens.quotelist.QuoteListScreen
import com.po4yka.runatal.ui.screens.references.ReferencesScreen
import com.po4yka.runatal.ui.screens.references.RuneDetailScreen
import com.po4yka.runatal.ui.screens.references.SavedRunesScreen
import com.po4yka.runatal.ui.screens.settings.SettingsScreen
import com.po4yka.runatal.ui.screens.share.ShareScreen
import com.po4yka.runatal.ui.screens.translation.TranslationAccuracyScreen
import com.po4yka.runatal.ui.screens.translation.TranslationScreen
import com.po4yka.runatal.ui.theme.LocalReduceMotion
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme

/**
 * Main navigation graph using Navigation 3.
 * Uses NavDisplay with entryProvider DSL pattern for type-safe navigation.
 */
@Composable
fun NavGraph(
    backStack: MutableList<NavKey>,
    hasCompletedOnboarding: Boolean,
    selectedScript: RunicScript,
    onSelectOnboardingStyle: (RunicScript, String) -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    val draft = rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    val reveal = rememberSaveable { mutableStateOf<QuoteFilter?>(null) }
    var showingPacks by rememberSaveable { mutableStateOf(false) }
    val requiredRoot = startupRoot(backStack.lastOrNull(), hasCompletedOnboarding)
    if (requiredRoot != null) {
        // A completed setup must replace the onboarding entry before Today records a read.
        LaunchedEffect(requiredRoot) {
            backStack.clear()
            backStack.add(requiredRoot)
        }
        return
    }
    val currentRoute = backStack.last()
    LaunchedEffect(currentRoute) {
        if (currentRoute != TranslationRoute && currentRoute != TranslationAccuracyRoute) draft.value = null
    }
    val showBottomBar = currentRoute.isRoot()
    val reducedMotion = LocalReduceMotion.current
    val motion = RunicExpressiveTheme.motion

    val bottomBarDuration = motion.duration(
        reducedMotion = reducedMotion,
        base = motion.shortDurationMillis
    )

    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val rail = LocalWindowInfo.current.containerDpSize.width >= 600.dp
    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar && !rail && !typing,
                enter = bottomBarEnterTransition(reducedMotion, bottomBarDuration),
                exit = bottomBarExitTransition(reducedMotion, bottomBarDuration)
            ) {
                TopLevelBottomBar(currentRoute, backStack)
            }
        }
    ) { paddingValues ->
        Row(Modifier.fillMaxSize().padding(paddingValues).consumeWindowInsets(paddingValues).imePadding()) {
            if (showBottomBar && rail) TopLevelRail(currentRoute, backStack)
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.popDetail(currentRoute) },
                modifier = Modifier.weight(1f).testTag("nav_content"),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator()
                ),
                transitionSpec = {
                    sceneTransitionOrNone(bottomBarDuration, motion.standardEasing, forward = true)
                },
                popTransitionSpec = {
                    sceneTransitionOrNone(bottomBarDuration, motion.standardEasing, forward = false)
                },
                predictivePopTransitionSpec = { swipeEdge ->
                    val duration = motion.duration(
                        reducedMotion = reducedMotion,
                        base = motion.shortDurationMillis
                    )
                    if (duration == 0) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                        val fromRight = swipeEdge == NavigationEvent.EDGE_RIGHT
                        val direction = if (fromRight) {
                            slideTransitionPair(AnimatedContentTransitionScope.SlideDirection.Right)
                        } else {
                            slideTransitionPair(AnimatedContentTransitionScope.SlideDirection.Left)
                        }
                        direction.first(duration, motion.standardEasing) togetherWith
                            direction.second(duration, motion.standardEasing)
                    }
                },
                entryProvider = navEntryProvider(
                    draft = draft,
                    library = LibraryNavigation(reveal, showingPacks) { showingPacks = it },
                    backStack = backStack,
                    selectedScript = selectedScript,
                    onSelectOnboardingStyle = onSelectOnboardingStyle,
                    onCompleteOnboarding = onCompleteOnboarding
                )
            )
        }
    }
}

@Composable
private fun TopLevelRail(currentRoute: NavKey, backStack: MutableList<NavKey>) {
    Column(
        Modifier.width(96.dp).testTag("navigation_rail").verticalScroll(rememberScrollState()).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        destinations.forEach { item ->
            Destination(item, currentRoute, backStack, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TopLevelBottomBar(currentRoute: NavKey, backStack: MutableList<NavKey>) {
    Column(Modifier.background(MaterialTheme.colorScheme.surface).navigationBarsPadding()) {
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            destinations.forEach { item ->
                Destination(item, currentRoute, backStack, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Destination(
    item: TopLevelDestination,
    currentRoute: NavKey,
    backStack: MutableList<NavKey>,
    modifier: Modifier
) {
    val active = currentRoute == item.route
    val ink = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.testTag(item.testTag)
            .selectable(active, role = Role.Tab) { switchTopLevelRoute(backStack, item.route) }
            .padding(top = 4.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.width(32.dp).then(
                if (active) Modifier.testTag("${item.testTag}_indicator") else Modifier
            ),
            thickness = 2.dp,
            color = if (active) ink else Color.Transparent
        )
        Icon(item.icon, null, Modifier.size(22.dp), tint = ink)
        Text(stringResource(item.label),
            style = MaterialTheme.typography.labelMedium, color = ink, textAlign = TextAlign.Center)
    }
}

internal fun startupRoot(current: NavKey?, completed: Boolean): NavKey? = when {
    !completed && current != OnboardingRoute -> OnboardingRoute
    completed && (current == null || current == OnboardingRoute) -> QuoteRoute
    else -> null
}

internal fun MutableList<NavKey>.popDetail(expected: NavKey) {
    if (size > 1 && last() == expected) removeAt(lastIndex)
}

internal fun MutableList<NavKey>.pushDetail(route: NavKey) {
    if (lastOrNull() != route) add(route)
}

private val destinations = listOf(
    TopLevelDestination(R.string.nav_today, Icons.AutoMirrored.Filled.MenuBook, QuoteRoute, "tab_today"),
    TopLevelDestination(R.string.nav_library, Icons.AutoMirrored.Filled.LibraryBooks, QuoteListRoute, "tab_library"),
    TopLevelDestination(R.string.nav_write, Icons.Default.Edit, CreateRoute, "tab_create"),
    TopLevelDestination(R.string.nav_runes, Icons.Default.GridView, ReferencesRoute, "tab_runes")
)

private data class TopLevelDestination(
    @androidx.annotation.StringRes val label: Int,
    val icon: ImageVector,
    val route: NavKey,
    val testTag: String
)

private data class LibraryNavigation(
    val reveal: MutableState<QuoteFilter?>,
    val showingPacks: Boolean,
    val onShowPacks: (Boolean) -> Unit
)

@Composable
private fun navEntryProvider(
    draft: MutableState<ArrayList<String>?>,
    library: LibraryNavigation,
    backStack: MutableList<NavKey>,
    selectedScript: RunicScript,
    onSelectOnboardingStyle: (RunicScript, String) -> Unit,
    onCompleteOnboarding: () -> Unit
) = entryProvider<NavKey> {
    val (reveal, showingPacks, onShowPacks) = library
    OnboardingEntries(selectedScript, onSelectOnboardingStyle, onCompleteOnboarding)
    val viewLibrary = {
        while (backStack.isNotEmpty() && !backStack.last().isRoot()) backStack.removeLastOrNull()
        if (reveal.value == null) reveal.value = QuoteFilter.ALL
        onShowPacks(false)
        switchTopLevelRoute(backStack, QuoteListRoute)
    }
    TopLevelEntries(backStack, selectedScript, draft, reveal, showingPacks, onShowPacks, viewLibrary)
    DetailEntries(backStack, selectedScript, draft, reveal, viewLibrary)
}

@Composable
private fun EntryProviderScope<NavKey>.OnboardingEntries(
    selectedScript: RunicScript,
    onSelectOnboardingStyle: (RunicScript, String) -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    entry<OnboardingRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.ONBOARDING)) {
        OnboardingScreen(
            selectedScript = selectedScript,
            onChooseStyle = onSelectOnboardingStyle,
            onComplete = onCompleteOnboarding
        )
    }
}

@Composable
private fun EntryProviderScope<NavKey>.TopLevelEntries(
    backStack: MutableList<NavKey>,
    selectedScript: RunicScript,
    draft: MutableState<ArrayList<String>?>,
    reveal: MutableState<QuoteFilter?>,
    showingPacks: Boolean,
    onShowPacks: (Boolean) -> Unit,
    viewLibrary: () -> Unit
) {
    entry<QuoteRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        QuoteScreen(
            onNavigateToHistory = { backStack.pushDetail(ReadingHistoryRoute) },
            onNavigateToShare = { id, script -> backStack.pushDetail(ShareRoute(id, script)) },
            onSettings = { backStack.pushDetail(SettingsRoute) },
            onRead = { id, script -> backStack.pushDetail(ReadQuoteRoute(id, script)) },
            onOpenRune = { id, example -> backStack.pushDetail(RuneDetailRoute(id, example)) },
            onBrowseLibrary = viewLibrary
        )
    }
    entry<SettingsRoute> {
        SettingsScreen(
            onNavigateBack = { backStack.popDetail(SettingsRoute) },
            onNavigateToNotifications = {
                backStack.pushDetail(NotificationSettingsRoute)
            },
            onNavigateToAbout = { backStack.pushDetail(AboutRoute) },
            onNavigateToProfile = { backStack.pushDetail(ProfileRoute) },
            onNavigateToReferences = { backStack.pushDetail(ReferenceLookupRoute) },
            onNavigateToTranslation = { backStack.pushDetail(TranslationRoute) },
            onNavigateToPacks = { backStack.pushDetail(PacksRoute) }
        )
    }
    entry<QuoteListRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        QuoteListScreen(
            reveal = reveal.value,
            onRevealed = { reveal.value = null },
            onRead = { id, script -> backStack.pushDetail(ReadQuoteRoute(id, script)) },
            onNavigateToAddQuote = {
                backStack.pushDetail(AddEditQuoteRoute())
            },
            onNavigateToEditQuote = { quoteId ->
                backStack.pushDetail(AddEditQuoteRoute(quoteId = quoteId))
            },
            onNavigateToShare = { quoteId ->
                backStack.pushDetail(ShareRoute(quoteId = quoteId))
            },
            onNavigateToArchive = {
                backStack.pushDetail(ArchiveRoute)
            },
            showingPacks = showingPacks,
            onShowPacks = onShowPacks,
            onOpenPack = { backStack.pushDetail(PackDetailRoute(it)) }
        )
    }
    entry<CreateRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        AddEditQuoteScreen(
            quoteId = 0,
            onNavigateBack = { switchTopLevelRoute(backStack, QuoteRoute) },
            onViewLibrary = { reveal.value = QuoteFilter.USER_CREATED; viewLibrary() },
            onOpenTools = { text, author ->
                draft.value = arrayListOf(text, author)
                backStack.pushDetail(TranslationRoute)
            },
            onOpenRune = { id, example -> backStack.pushDetail(RuneDetailRoute(id, example)) }
        )
    }
    entry<ReferencesRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        ReferencesScreen(
            initialScript = selectedScript,
            onSavedRunes = { backStack.pushDetail(SavedRunesRoute) },
            onNavigateToRuneDetail = { backStack.pushDetail(RuneDetailRoute(it)) }
        )
    }
    entry<PacksRoute> {
        PacksScreen(
            onNavigateBack = { backStack.popDetail(PacksRoute) },
            onNavigateToPackDetail = { packId ->
                backStack.pushDetail(PackDetailRoute(packId))
            }
        )
    }
}

@Composable
private fun EntryProviderScope<NavKey>.TranslationEntries(
    backStack: MutableList<NavKey>,
    draft: MutableState<ArrayList<String>?>
) {
    entry<TranslationRoute> {
        TranslationScreen(
            draftText = draft.value?.firstOrNull().orEmpty(),
            draftAuthor = draft.value?.lastOrNull().orEmpty(),
            onOpenRune = { id, example -> backStack.pushDetail(RuneDetailRoute(id, example)) },
            onNavigateBack = { backStack.popDetail(TranslationRoute) },
            onNavigateToAccuracyContext = { backStack.pushDetail(TranslationAccuracyRoute) }
        )
    }
    entry<TranslationAccuracyRoute> {
        TranslationAccuracyScreen(
            onNavigateBack = { backStack.popDetail(TranslationAccuracyRoute) },
            onNavigateToReferences = { backStack.pushDetail(ReferenceLookupRoute) }
        )
    }
}

@Composable
private fun EntryProviderScope<NavKey>.DetailEntries(
    backStack: MutableList<NavKey>,
    selectedScript: RunicScript,
    draft: MutableState<ArrayList<String>?>,
    reveal: MutableState<QuoteFilter?>,
    viewLibrary: () -> Unit
) {
    entry<AddEditQuoteRoute> { route ->
        AddEditQuoteScreen(
            quoteId = route.quoteId,
            onOpenRune = { id, example -> backStack.pushDetail(RuneDetailRoute(id, example)) },
            onNavigateBack = { backStack.popDetail(route) },
            onViewLibrary = { reveal.value = QuoteFilter.USER_CREATED; viewLibrary() }
        )
    }
    entry<PackDetailRoute> { route ->
        PackDetailScreen(
            onRead = { backStack.pushDetail(ReadQuoteRoute(it, selectedScript)) },
            packId = route.packId,
            onNavigateBack = { backStack.popDetail(route) },
            onViewLibrary = viewLibrary
        )
    }
    entry<ArchiveRoute> {
        ArchiveScreen(
            onNavigateBack = { backStack.popDetail(ArchiveRoute) }
        )
    }
    entry<ReferenceLookupRoute> {
        ReferencesScreen(
            initialScript = selectedScript,
            onSavedRunes = { backStack.pushDetail(SavedRunesRoute) },
            onNavigateBack = { backStack.popDetail(ReferenceLookupRoute) },
            onNavigateToRuneDetail = { runeId ->
                backStack.pushDetail(RuneDetailRoute(runeId))
            }
        )
    }
    entry<RuneDetailRoute> { route ->
        RuneDetailScreen(
            runeId = route.runeId,
            example = route.example,
            onAdjacent = { id ->
                if (backStack.lastOrNull() == route) backStack[backStack.lastIndex] = RuneDetailRoute(id)
            },
            onNavigateBack = { backStack.popDetail(route) }
        )
    }
    entry<ReadQuoteRoute> { route ->
        QuoteReader(
            route.quoteId, route.script,
            onBack = { backStack.popDetail(route) },
            onShare = { backStack.pushDetail(ShareRoute(route.quoteId, it)) },
            onOpenRune = { id, example -> backStack.pushDetail(RuneDetailRoute(id, example)) }
        )
    }
    entry<ShareRoute> { route ->
        ShareScreen(
            script = route.script,
            quoteId = route.quoteId,
            onNavigateBack = { backStack.popDetail(route) }
        )
    }
    TranslationEntries(backStack, draft)
    entry<ReadingHistoryRoute> {
        ReadingHistoryScreen(
            onNavigateBack = { backStack.popDetail(ReadingHistoryRoute) },
            onReadQuote = { id, script -> backStack.pushDetail(ReadQuoteRoute(id, script)) }
        )
    }
    entry<SavedRunesRoute> {
        SavedRunesScreen(
            onNavigateBack = { backStack.popDetail(SavedRunesRoute) },
            onSelectRune = { backStack.pushDetail(RuneDetailRoute(it)) }
        )
    }
    entry<ProfileRoute> {
        ProfileScreen(
            onNavigateBack = { backStack.popDetail(ProfileRoute) },
            onNavigateToHistory = { backStack.pushDetail(ReadingHistoryRoute) },
            onNavigateToSavedRunes = { backStack.pushDetail(SavedRunesRoute) }
        )
    }
    entry<NotificationSettingsRoute> {
        NotificationSettingsScreen(
            onNavigateBack = { backStack.popDetail(NotificationSettingsRoute) }
        )
    }
    entry<AboutRoute> {
        AboutScreen(
            onNavigateBack = { backStack.popDetail(AboutRoute) }
        )
    }
}

private fun bottomBarEnterTransition(
    reducedMotion: Boolean,
    duration: Int
): EnterTransition = if (reducedMotion) {
    EnterTransition.None
} else {
    fadeIn(animationSpec = tween(durationMillis = duration))
}

private fun bottomBarExitTransition(
    reducedMotion: Boolean,
    duration: Int
): ExitTransition = if (reducedMotion) {
    ExitTransition.None
} else {
    fadeOut(animationSpec = tween(durationMillis = duration))
}

private typealias SlideTransitionPair = Pair<
    (Int, Easing) -> EnterTransition,
    (Int, Easing) -> ExitTransition
>

private fun NavKey.isRoot(): Boolean = destinations.any { it.route == this }

private fun switchTopLevelRoute(backStack: MutableList<NavKey>, route: NavKey) {
    if (backStack.lastOrNull() == route) {
        return
    }
    backStack.remove(route)
    backStack.add(route)
}

private const val ROUTE_KIND = "runatal.routeKind"

private fun AnimatedContentTransitionScope<Scene<NavKey>>.sceneTransitionOrNone(
    duration: Int,
    easing: Easing,
    forward: Boolean
): ContentTransform = if (duration == 0) {
    EnterTransition.None togetherWith ExitTransition.None
} else {
    resolveSceneTransition(
        initialState = initialState,
        targetState = targetState,
        duration = duration,
        easing = easing,
        forward = forward
    )
}

private fun AnimatedContentTransitionScope<Scene<NavKey>>.resolveSceneTransition(
    initialState: Scene<NavKey>,
    targetState: Scene<NavKey>,
    duration: Int,
    easing: Easing,
    forward: Boolean
): ContentTransform {
    val initialKind = routeKind(initialState)
    val targetKind = routeKind(targetState)
    val shouldUseFade = (initialKind == RouteKind.TOP_LEVEL && targetKind == RouteKind.TOP_LEVEL) ||
        initialKind == RouteKind.ONBOARDING ||
        targetKind == RouteKind.ONBOARDING ||
        (initialKind == RouteKind.DETAIL && targetKind == RouteKind.TOP_LEVEL)

    if (shouldUseFade) {
        return fadeIn(animationSpec = tween(durationMillis = duration, easing = easing)) togetherWith
            fadeOut(animationSpec = tween(durationMillis = duration, easing = easing))
    }

    val direction = if (forward) {
        slideTransitionPair(AnimatedContentTransitionScope.SlideDirection.Left)
    } else {
        slideTransitionPair(AnimatedContentTransitionScope.SlideDirection.Right)
    }
    return direction.first(duration, easing) togetherWith direction.second(duration, easing)
}

private enum class RouteKind {
    ONBOARDING,
    TOP_LEVEL,
    DETAIL
}

private fun routeKind(scene: Scene<NavKey>): RouteKind =
    scene.entries.lastOrNull()?.metadata?.get(ROUTE_KIND) as? RouteKind ?: RouteKind.DETAIL

private fun AnimatedContentTransitionScope<Scene<NavKey>>.slideTransitionPair(
    direction: AnimatedContentTransitionScope.SlideDirection
): SlideTransitionPair = Pair(
    { duration, easing ->
        slideIntoContainer(
            towards = direction,
            animationSpec = tween(durationMillis = duration, easing = easing)
        ) + fadeIn(animationSpec = tween(durationMillis = duration))
    },
    { duration, easing ->
        slideOutOfContainer(
            towards = direction,
            animationSpec = tween(durationMillis = duration, easing = easing)
        ) + fadeOut(animationSpec = tween(durationMillis = duration))
    }
)
