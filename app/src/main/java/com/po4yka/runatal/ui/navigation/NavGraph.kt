@file:Suppress("TooManyFunctions")

package com.po4yka.runatal.ui.navigation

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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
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
    hasCompletedOnboarding: Boolean?,
    selectedScript: RunicScript,
    onSelectOnboardingStyle: (RunicScript, String) -> Unit,
    onCompleteOnboarding: () -> Unit
) {
    // Keep the saved stack intact and defer navigation until the persisted startup decision is known.
    if (hasCompletedOnboarding == null) return

    var showingPacks by rememberSaveable { mutableStateOf(false) }
    val currentRoute = backStack.lastOrNull() ?: QuoteRoute
    val showBottomBar = currentRoute.isRoot()
    val reducedMotion = LocalReduceMotion.current
    val motion = RunicExpressiveTheme.motion

    LaunchedEffect(hasCompletedOnboarding, currentRoute) {
        if (hasCompletedOnboarding == false && currentRoute !is OnboardingRoute) {
            backStack.clear()
            backStack.add(OnboardingRoute)
        } else if (hasCompletedOnboarding == true && currentRoute is OnboardingRoute) {
            backStack.clear()
            backStack.add(QuoteRoute)
        }
    }

    val bottomBarDuration = motion.duration(
        reducedMotion = reducedMotion,
        base = motion.shortDurationMillis
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val rail = maxWidth >= 600.dp
        Scaffold(
            bottomBar = {
                AnimatedVisibility(
                    visible = showBottomBar && !rail,
                    enter = bottomBarEnterTransition(reducedMotion, bottomBarDuration),
                    exit = bottomBarExitTransition(reducedMotion, bottomBarDuration)
                ) {
                    TopLevelBottomBar(currentRoute, backStack)
                }
            }
        ) { paddingValues ->
            Row(Modifier.fillMaxSize().padding(paddingValues).consumeWindowInsets(paddingValues)) {
                if (showBottomBar && rail) TopLevelRail(currentRoute, backStack)
                NavDisplay(
                    backStack = backStack,
                    onBack = { backStack.removeLastOrNull() },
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
                        showingPacks = showingPacks,
                        onShowPacks = { showingPacks = it },
                        backStack = backStack,
                        selectedScript = selectedScript,
                        onSelectOnboardingStyle = onSelectOnboardingStyle,
                        onCompleteOnboarding = onCompleteOnboarding
                    )
                )
            }
        }
    }
}

@Composable
private fun TopLevelRail(currentRoute: NavKey, backStack: MutableList<NavKey>) {
    Column(
        Modifier.width(96.dp).verticalScroll(rememberScrollState()).selectableGroup(),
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
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(item.icon, null, Modifier.size(22.dp), tint = ink)
        Text(item.label, style = MaterialTheme.typography.labelMedium, color = ink, textAlign = TextAlign.Center)
    }
}

private val destinations = listOf(
    TopLevelDestination("Today", Icons.AutoMirrored.Filled.MenuBook, QuoteRoute, "tab_today"),
    TopLevelDestination("Library", Icons.AutoMirrored.Filled.LibraryBooks, QuoteListRoute, "tab_library"),
    TopLevelDestination("Write", Icons.Default.Edit, CreateRoute, "tab_create"),
    TopLevelDestination("Runes", Icons.Default.GridView, ReferencesRoute, "tab_runes")
)

private data class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val route: NavKey,
    val testTag: String
)

@Composable
private fun navEntryProvider(
    showingPacks: Boolean,
    onShowPacks: (Boolean) -> Unit,
    backStack: MutableList<NavKey>,
    selectedScript: RunicScript,
    onSelectOnboardingStyle: (RunicScript, String) -> Unit,
    onCompleteOnboarding: () -> Unit
) = entryProvider<NavKey> {
    OnboardingEntries(selectedScript, onSelectOnboardingStyle, onCompleteOnboarding)
    val viewLibrary = {
        while (backStack.isNotEmpty() && !backStack.last().isRoot()) backStack.removeLastOrNull()
        onShowPacks(false)
        switchTopLevelRoute(backStack, QuoteListRoute)
    }
    TopLevelEntries(backStack, selectedScript, showingPacks, onShowPacks, viewLibrary)
    DetailEntries(backStack, selectedScript, viewLibrary)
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
    showingPacks: Boolean,
    onShowPacks: (Boolean) -> Unit,
    viewLibrary: () -> Unit
) {
    entry<QuoteRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        QuoteScreen(
            onNavigateToHistory = { backStack.add(ReadingHistoryRoute) },
            onNavigateToShare = { id, script -> backStack.add(ShareRoute(id, script)) },
            onSettings = { backStack.add(SettingsRoute) },
            onRead = { id, script -> backStack.add(ReadQuoteRoute(id, script)) },
            onOpenRune = { id, example -> backStack.add(RuneDetailRoute(id, example)) },
            onBrowseLibrary = viewLibrary
        )
    }
    entry<SettingsRoute> {
        SettingsScreen(
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToNotifications = {
                backStack.add(NotificationSettingsRoute)
            },
            onNavigateToAbout = { backStack.add(AboutRoute) },
            onNavigateToProfile = { backStack.add(ProfileRoute) },
            onNavigateToReferences = { backStack.add(ReferenceLookupRoute) },
            onNavigateToTranslation = { backStack.add(TranslationRoute) },
            onNavigateToPacks = { backStack.add(PacksRoute) }
        )
    }
    entry<QuoteListRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        QuoteListScreen(
            onRead = { id, script -> backStack.add(ReadQuoteRoute(id, script)) },
            onNavigateToAddQuote = {
                backStack.add(AddEditQuoteRoute())
            },
            onNavigateToEditQuote = { quoteId ->
                backStack.add(AddEditQuoteRoute(quoteId = quoteId))
            },
            onNavigateToShare = { quoteId ->
                backStack.add(ShareRoute(quoteId = quoteId))
            },
            onNavigateToArchive = {
                backStack.add(ArchiveRoute)
            },
            showingPacks = showingPacks,
            onShowPacks = onShowPacks,
            onOpenPack = { backStack.add(PackDetailRoute(it)) }
        )
    }
    entry<CreateRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        AddEditQuoteScreen(
            quoteId = 0,
            onNavigateBack = { switchTopLevelRoute(backStack, QuoteRoute) },
            onViewLibrary = viewLibrary,
            onOpenTools = { backStack.add(TranslationRoute) },
            onOpenRune = { id, example -> backStack.add(RuneDetailRoute(id, example)) }
        )
    }
    entry<ReferencesRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        ReferencesScreen(
            initialScript = selectedScript,
            onSavedRunes = { backStack.add(SavedRunesRoute) },
            onNavigateToRuneDetail = { backStack.add(RuneDetailRoute(it)) }
        )
    }
    entry<PacksRoute> {
        PacksScreen(
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToPackDetail = { packId ->
                backStack.add(PackDetailRoute(packId))
            }
        )
    }
}

@Composable
private fun EntryProviderScope<NavKey>.DetailEntries(
    backStack: MutableList<NavKey>,
    selectedScript: RunicScript,
    viewLibrary: () -> Unit
) {
    entry<AddEditQuoteRoute> { route ->
        AddEditQuoteScreen(
            quoteId = route.quoteId,
            onOpenRune = { id, example -> backStack.add(RuneDetailRoute(id, example)) },
            onNavigateBack = { backStack.removeLastOrNull() },
            onViewLibrary = viewLibrary
        )
    }
    entry<PackDetailRoute> { route ->
        PackDetailScreen(
            packId = route.packId,
            onNavigateBack = { backStack.removeLastOrNull() },
            onViewLibrary = viewLibrary
        )
    }
    entry<ArchiveRoute> {
        ArchiveScreen(
            onNavigateBack = { backStack.removeLastOrNull() }
        )
    }
    entry<ReferenceLookupRoute> {
        ReferencesScreen(
            initialScript = selectedScript,
            onSavedRunes = { backStack.add(SavedRunesRoute) },
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToRuneDetail = { runeId ->
                backStack.add(RuneDetailRoute(runeId))
            }
        )
    }
    entry<RuneDetailRoute> { route ->
        RuneDetailScreen(
            runeId = route.runeId,
            example = route.example,
            onAdjacent = { id -> backStack[backStack.lastIndex] = RuneDetailRoute(id) },
            onNavigateBack = { backStack.removeLastOrNull() }
        )
    }
    entry<ReadQuoteRoute> { route ->
        QuoteReader(
            route.quoteId, route.script,
            onBack = { backStack.removeLastOrNull() },
            onShare = { backStack.add(ShareRoute(route.quoteId, it)) },
            onOpenRune = { id, example -> backStack.add(RuneDetailRoute(id, example)) }
        )
    }
    entry<ShareRoute> { route ->
        ShareScreen(
            script = route.script,
            quoteId = route.quoteId,
            onNavigateBack = { backStack.removeLastOrNull() }
        )
    }
    entry<TranslationRoute> {
        TranslationScreen(
            onOpenRune = { id, example -> backStack.add(RuneDetailRoute(id, example)) },
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToAccuracyContext = { backStack.add(TranslationAccuracyRoute) }
        )
    }
    entry<TranslationAccuracyRoute> {
        TranslationAccuracyScreen(
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToReferences = { backStack.add(ReferenceLookupRoute) }
        )
    }
    entry<ReadingHistoryRoute> {
        ReadingHistoryScreen(
            onNavigateBack = { backStack.removeLastOrNull() },
            onReadQuote = { id, script -> backStack.add(ReadQuoteRoute(id, script)) }
        )
    }
    entry<SavedRunesRoute> {
        SavedRunesScreen(
            onNavigateBack = { backStack.removeLastOrNull() },
            onSelectRune = { backStack.add(RuneDetailRoute(it)) }
        )
    }
    entry<ProfileRoute> {
        ProfileScreen(
            onNavigateBack = { backStack.removeLastOrNull() },
            onNavigateToHistory = { backStack.add(ReadingHistoryRoute) },
            onNavigateToSavedRunes = { backStack.add(SavedRunesRoute) }
        )
    }
    entry<NotificationSettingsRoute> {
        NotificationSettingsScreen(
            onNavigateBack = { backStack.removeLastOrNull() }
        )
    }
    entry<AboutRoute> {
        AboutScreen(
            onNavigateBack = { backStack.removeLastOrNull() }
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
