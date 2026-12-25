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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.Scene
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.ui.screens.about.AboutScreen
import com.po4yka.runatal.ui.screens.addeditquote.AddEditQuoteScreen
import com.po4yka.runatal.ui.screens.archive.ArchiveScreen
import com.po4yka.runatal.ui.screens.create.CreateScreen
import com.po4yka.runatal.ui.screens.notificationsettings.NotificationSettingsScreen
import com.po4yka.runatal.ui.screens.onboarding.OnboardingScreen
import com.po4yka.runatal.ui.screens.packs.PackDetailScreen
import com.po4yka.runatal.ui.screens.packs.PacksScreen
import com.po4yka.runatal.ui.screens.references.SavedRunesScreen
import com.po4yka.runatal.ui.screens.history.ReadingHistoryScreen
import com.po4yka.runatal.ui.screens.profile.ProfileScreen
import com.po4yka.runatal.ui.screens.quote.QuoteScreen
import com.po4yka.runatal.ui.screens.quotelist.QuoteListScreen
import com.po4yka.runatal.ui.screens.references.ReferencesScreen
import com.po4yka.runatal.ui.screens.references.RuneDetailScreen
import com.po4yka.runatal.ui.screens.settings.SettingsScreen
import com.po4yka.runatal.ui.screens.share.ShareScreen
import com.po4yka.runatal.ui.screens.translation.TranslationAccuracyScreen
import com.po4yka.runatal.ui.screens.translation.TranslationScreen
import com.po4yka.runatal.ui.theme.LocalReduceMotion
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme
import androidx.navigationevent.NavigationEvent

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
    val currentRoute = backStack.lastOrNull()
    val requiredRoot = startupRoot(currentRoute, hasCompletedOnboarding)
    if (requiredRoot != null) {
        // Do not compose Today (and record a read) before onboarding is complete.
        LaunchedEffect(requiredRoot) { switchTopLevelRoute(backStack, requiredRoot) }
        return
    }
    val route = requireNotNull(currentRoute)
    val showNavigation = destinations.any { it.route == route }
    val useRail = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() >= 600.dp }
    val reducedMotion = LocalReduceMotion.current
    val motion = RunicExpressiveTheme.motion

    val bottomBarDuration = motion.duration(
        reducedMotion = reducedMotion,
        base = motion.shortDurationMillis
    )

    Scaffold(
        bottomBar = {
            AnimatedVisibility(
                visible = showNavigation && !useRail,
                enter = bottomBarEnterTransition(reducedMotion, bottomBarDuration),
                exit = bottomBarExitTransition(reducedMotion, bottomBarDuration)
            ) {
                TopLevelBottomBar(currentRoute = route, backStack = backStack)
            }
        }
    ) { paddingValues ->
        Row(Modifier.padding(paddingValues).consumeWindowInsets(paddingValues)) {
            if (showNavigation && useRail) {
                TopLevelRail(route, backStack)
            }
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.popDetail(route) },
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
                    backStack = backStack,
                    selectedScript = selectedScript,
                    onSelectOnboardingStyle = onSelectOnboardingStyle,
                    onCompleteOnboarding = onCompleteOnboarding
                )
            )
        }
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
    TopLevelDestination("Today", Icons.Default.AutoAwesome, QuoteRoute, "tab_today"),
    TopLevelDestination("Library", Icons.AutoMirrored.Filled.MenuBook, QuoteListRoute, "tab_library"),
    TopLevelDestination("Create", Icons.Default.EditNote, CreateRoute, "tab_create"),
    TopLevelDestination("Settings", Icons.Default.Settings, SettingsRoute, "tab_settings")
)

@Composable
private fun TopLevelRail(currentRoute: NavKey, backStack: MutableList<NavKey>) {
    NavigationRail(
        modifier = Modifier.testTag("navigation_rail"),
        windowInsets = WindowInsets(0, 0, 0, 0)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            destinations.forEach { destination ->
                NavigationRailItem(
                    modifier = Modifier.testTag(destination.testTag),
                    selected = currentRoute == destination.route,
                    onClick = { switchTopLevelRoute(backStack, destination.route) },
                    icon = { Icon(destination.icon, contentDescription = null) },
                    label = { Text(destination.label) }
                )
            }
        }
    }
}

@Composable
private fun TopLevelBottomBar(
    currentRoute: NavKey,
    backStack: MutableList<NavKey>
) {
    val navigationPadding = WindowInsets.navigationBars.asPaddingValues()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(
                start = 10.dp,
                end = 10.dp,
                top = 4.dp,
                bottom = navigationPadding.calculateBottomPadding().coerceAtLeast(10.dp)
            )
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RunicExpressiveTheme.shapes.panel,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
            shadowElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                destinations.forEach { destination ->
                    TopLevelBottomBarItem(
                        label = destination.label,
                        icon = destination.icon,
                        selected = currentRoute == destination.route,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(destination.testTag),
                        onClick = { switchTopLevelRoute(backStack, destination.route) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TopLevelBottomBarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RunicExpressiveTheme.shapes.segment)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 32.dp)
                .clip(RunicExpressiveTheme.shapes.pill)
                .background(
                    if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

private data class TopLevelDestination(
    val label: String,
    val icon: ImageVector,
    val route: NavKey,
    val testTag: String
)

@Composable
private fun navEntryProvider(
    backStack: MutableList<NavKey>,
    selectedScript: RunicScript,
    onSelectOnboardingStyle: (RunicScript, String) -> Unit,
    onCompleteOnboarding: () -> Unit
) = entryProvider<NavKey> {
    OnboardingEntries(selectedScript, onSelectOnboardingStyle, onCompleteOnboarding)
    TopLevelEntries(backStack)
    DetailEntries(backStack)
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
    backStack: MutableList<NavKey>
) {
    entry<QuoteRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        QuoteScreen(
            onNavigateToHistory = { backStack.pushDetail(ReadingHistoryRoute) },
            onNavigateToShare = { quoteId ->
                backStack.pushDetail(ShareRoute(quoteId = quoteId))
            },
            onBrowseLibrary = {
                switchTopLevelRoute(backStack, QuoteListRoute)
            }
        )
    }
    entry<SettingsRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        SettingsScreen(
            onNavigateToNotifications = {
                backStack.pushDetail(NotificationSettingsRoute)
            },
            onNavigateToAbout = { backStack.pushDetail(AboutRoute) },
            onNavigateToProfile = { backStack.pushDetail(ProfileRoute) },
            onNavigateToReferences = { backStack.pushDetail(ReferencesRoute) },
            onNavigateToTranslation = { backStack.pushDetail(TranslationRoute) },
            onNavigateToPacks = { backStack.pushDetail(PacksRoute) }
        )
    }
    entry<QuoteListRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        QuoteListScreen(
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
            onNavigateToPacks = {
                backStack.pushDetail(PacksRoute)
            }
        )
    }
    entry<CreateRoute>(metadata = mapOf(ROUTE_KIND to RouteKind.TOP_LEVEL)) {
        CreateScreen(
            onCreateQuote = { backStack.pushDetail(AddEditQuoteRoute()) },
            onBrowsePacks = { backStack.pushDetail(PacksRoute) },
            onOpenTranslation = { backStack.pushDetail(TranslationRoute) }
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
private fun EntryProviderScope<NavKey>.DetailEntries(
    backStack: MutableList<NavKey>
) {
    entry<AddEditQuoteRoute> { route ->
        AddEditQuoteScreen(
            quoteId = route.quoteId,
            onNavigateBack = { backStack.popDetail(route) },
            onViewLibrary = {
                switchTopLevelRoute(backStack, QuoteListRoute)
            }
        )
    }
    entry<PackDetailRoute> { route ->
        PackDetailScreen(
            packId = route.packId,
            onNavigateBack = { backStack.popDetail(route) },
            onViewLibrary = {
                switchTopLevelRoute(backStack, QuoteListRoute)
            }
        )
    }
    entry<ArchiveRoute> {
        ArchiveScreen(
            onNavigateBack = { backStack.popDetail(ArchiveRoute) }
        )
    }
    entry<ReferencesRoute> {
        ReferencesScreen(
            onNavigateBack = { backStack.popDetail(ReferencesRoute) },
            onNavigateToRuneDetail = { runeId ->
                backStack.pushDetail(RuneDetailRoute(runeId))
            }
        )
    }
    entry<RuneDetailRoute> { route ->
        RuneDetailScreen(
            runeId = route.runeId,
            onNavigateBack = { backStack.popDetail(route) }
        )
    }
    entry<ShareRoute> { route ->
        ShareScreen(
            quoteId = route.quoteId,
            onNavigateBack = { backStack.popDetail(route) }
        )
    }
    entry<TranslationRoute> {
        TranslationScreen(
            onNavigateBack = { backStack.popDetail(TranslationRoute) },
            onNavigateToAccuracyContext = { backStack.pushDetail(TranslationAccuracyRoute) }
        )
    }
    entry<TranslationAccuracyRoute> {
        TranslationAccuracyScreen(
            onNavigateBack = { backStack.popDetail(TranslationAccuracyRoute) },
            onNavigateToReferences = { backStack.pushDetail(ReferencesRoute) }
        )
    }
    entry<ReadingHistoryRoute> {
        ReadingHistoryScreen(
            onNavigateBack = { backStack.popDetail(ReadingHistoryRoute) },
            onShareQuote = { backStack.pushDetail(ShareRoute(it)) }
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

private fun switchTopLevelRoute(backStack: MutableList<NavKey>, route: NavKey) {
    if (backStack.lastOrNull() == route) {
        return
    }
    backStack.clear()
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
