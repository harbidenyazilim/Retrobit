package com.retrobit.app.ui

import com.retrobit.app.ui.components.LocalConstrained
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.UiEffect
import com.retrobit.app.ui.screens.PhonePadLan
import com.retrobit.app.ui.screens.PhonePadPairingDialog
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import com.retrobit.app.ui.components.LocalNavAnimScope
import com.retrobit.app.ui.components.LocalSharedScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.ui.components.importStageLabel
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.ui.components.GameCover
import com.retrobit.app.ui.components.ImportWaitScreen
import com.retrobit.app.ui.components.IntroVideo
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalReducedMotion
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.OrionCookie9
import com.retrobit.app.ui.components.OrionSnackbarCard
import com.retrobit.app.ui.components.RetroBackdrop
import com.retrobit.app.ui.components.RetroInk
import com.retrobit.app.ui.components.RetrobitSplashOverlay
import com.retrobit.app.ui.components.RouteSweep
import com.retrobit.app.ui.components.ThemeRevealHost
import com.retrobit.app.ui.components.UiSound
import com.retrobit.app.ui.components.rememberGamepadPresent
import com.retrobit.app.ui.components.rememberIsTv
import com.retrobit.app.ui.components.tvFocus
import com.retrobit.app.ui.minigames.MiniGamesScreen
import com.retrobit.app.ui.`import`.ExternalImportConfirmDialog
import com.retrobit.app.ui.screens.CustomCatalogScreen
import com.retrobit.app.ui.screens.CoverManagerScreen
import com.retrobit.app.ui.screens.FavoritesScreen
import com.retrobit.app.ui.screens.GameListScreen
import com.retrobit.app.ui.screens.LibraryDetailScreen
import com.retrobit.app.ui.screens.SearchScreen
import com.retrobit.app.ui.screens.SettingsScreen
import com.retrobit.app.ui.screens.SetupScreen
import com.retrobit.app.ui.screens.ShowcaseScreen
import com.retrobit.app.ui.screens.StatsScreen
import com.retrobit.app.ui.screens.SupportersScreen
import com.retrobit.app.ui.screens.SystemsScreen
import com.retrobit.app.ui.screens.TouchStudioScreen
import com.retrobit.app.ui.theme.RetroTypographyTv
import coil.imageLoader
import coil.request.ImageRequest
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun RetrobitApp(vm: AppViewModel, onSelectRomFolder: () -> Unit) {
    PhonePadPairingDialog()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val isTv = rememberIsTv(settings.layoutMode)
    val constrained = DeviceClass.isConstrained(LocalContext.current)
    // A tablet keeps the touch-first look but must still accept D-pad focus as soon as a pad is
    // connected, so "pad use" is broader than the TV layout flag.
    val padUse = isTv || rememberGamepadPresent()
    val dir = LocalLayoutDirection.current
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
    // TVs crop the picture edge, so the frontend keeps a fixed overscan margin instead of insets.
    val safe = if (isTv) {
        PaddingValues(horizontal = 40.dp, vertical = 22.dp)
    } else {
        PaddingValues(
            start = bars.calculateStartPadding(dir) + 20.dp,
            top = bars.calculateTopPadding() + 10.dp,
            end = bars.calculateEndPadding(dir) + 20.dp,
            bottom = bars.calculateBottomPadding() + 8.dp
        )
    }
    CompositionLocalProvider(
        LocalIsTv provides isTv,
        com.retrobit.app.ui.components.LocalPadUse provides padUse,
        LocalSafeArea provides safe,
        LocalRetroTheme provides settings.retroTheme,
        LocalConstrained provides (constrained || isTv),
        LocalReducedMotion provides (settings.reducedMotion || constrained || isTv),
        LocalUiEffects provides settings,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground
    ) {
        ThemeRevealHost {
            if (isTv) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme,
                    typography = RetroTypographyTv
                ) { RetrobitAppContent(vm, onSelectRomFolder = null) }
            } else {
                RetrobitAppContent(vm, onSelectRomFolder)
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun RetrobitAppContent(vm: AppViewModel, onSelectRomFolder: (() -> Unit)?) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val isTr by vm.isTr.collectAsStateWithLifecycle()
    val settings = LocalUiEffects.current
    val settingsLoaded by vm.settingsLoaded.collectAsStateWithLifecycle()
    val libraryLoaded by vm.libraryLoaded.collectAsStateWithLifecycle()
    val libraryError by vm.libraryError.collectAsStateWithLifecycle()
    val importing by vm.importing.collectAsStateWithLifecycle()
    val pendingExternalImport by vm.pendingExternalImport.collectAsStateWithLifecycle()
    val arcadeWallet by vm.arcadeWallet.collectAsStateWithLifecycle()
    val arcadeShopVisible by vm.arcadeShopVisible.collectAsStateWithLifecycle()
    val pendingInAppReview by vm.pendingInAppReview.collectAsStateWithLifecycle()
    var catalogVisible by rememberSaveable { mutableStateOf(false) }
    var catalogInitialSource by remember { mutableStateOf<com.retrobit.app.data.external.CustomCatalogSource?>(null) }
    val pendingOpenCatalog by vm.openCatalogSource.collectAsStateWithLifecycle()
    LaunchedEffect(pendingOpenCatalog) {
        pendingOpenCatalog?.let { source ->
            catalogInitialSource = source
            catalogVisible = true
            vm.consumeOpenCatalogSource()
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)

    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            val text = context.getString(message.resId, *message.args.toTypedArray())
            if (message.playGameId != null) {
                val result = snackbarHostState.showSnackbar(
                    text, actionLabel = context.getString(R.string.import_play_action),
                    duration = SnackbarDuration.Long
                )
                if (result == SnackbarResult.ActionPerformed) vm.launchGame(message.playGameId)
            } else {
                snackbarHostState.showSnackbar(text)
            }
        }
    }

    LaunchedEffect(lifecycleState) {
        if (lifecycleState == Lifecycle.State.RESUMED) vm.checkPendingReviewAndShop()
    }
    LaunchedEffect(pendingInAppReview, lifecycleState) {
        if (pendingInAppReview && lifecycleState == Lifecycle.State.RESUMED) {
            val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<android.app.Activity>()
                .firstOrNull()
            if (activity != null) {
                com.retrobit.app.review.InAppReview.requestAndLaunch(activity)
            }
            vm.consumeInAppReview()
        }
    }
    if (!settingsLoaded || !libraryLoaded) {
        StartupGate(error = libraryError, onRetry = vm::retryLibraryLoad)
        return
    }

    // The branded intro always plays FIRST on cold launch — before Quick-Start / SetupScreen —
    // and can be replayed on demand from About. Rendering a black gate while introVisible is true
    // guarantees SetupScreen never flashes underneath before IntroVideoActivity opens.
    var introVisible by remember { mutableStateOf(!settings.introShown) }
    var splashDismissed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!settings.introShown) {
            vm.markIntroShown()
            introVisible = true
            splashDismissed = true
        }
    }
    LaunchedEffect(Unit) {
        vm.replayIntro.collect { introVisible = true }
    }
    LaunchedEffect(pendingExternalImport, pendingOpenCatalog, catalogVisible) {
        if (pendingExternalImport != null || pendingOpenCatalog != null || catalogVisible) {
            splashDismissed = true
        }
    }
    if (introVisible) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            IntroVideo(onDone = {
                introVisible = false
            })
        }
        return
    }
    if (!splashDismissed) {
        RetrobitSplashOverlay(onFinished = { splashDismissed = true })
        return
    }

    // One owner for background indexing. On TV, let the first interactive frame draw
    // before competing with navigation for CPU. Visible covers still load on demand.
    val deferIndex = LocalConstrained.current
    LaunchedEffect(lifecycleState, importing, deferIndex) {
        if (lifecycleState != Lifecycle.State.RESUMED || importing) return@LaunchedEffect
        try {
            if (deferIndex) androidx.compose.runtime.withFrameNanos { }
            vm.library.map { it.size }.distinctUntilChanged().collect {
                vm.cancelPrefetch()
                vm.prefetchCovers()
            }
        } finally {
            vm.cancelPrefetch()
        }
    }

    val syncingCatalog by vm.syncingCatalog.collectAsStateWithLifecycle()
    val syncFinished by vm.catalogSyncFinished.collectAsStateWithLifecycle()
    if (syncingCatalog) {
        LaunchedEffect(Unit) {
            catalogVisible = false
            catalogInitialSource = null
        }
        com.retrobit.app.ui.screens.CatalogSyncDialog(vm)
    } else if (catalogVisible && !syncFinished) CustomCatalogScreen(
        vm = vm,
        initialSource = catalogInitialSource,
        onClose = {
            catalogVisible = false
            catalogInitialSource = null
        }
    )
    if (arcadeShopVisible) {
        com.retrobit.app.ui.screens.ArcadeShopScreen(
            vm = vm,
            onClose = vm::closeArcadeShop
        )
    }
    pendingExternalImport?.let { request ->
        ExternalImportConfirmDialog(request, importing,
            onConfirm = { vm.confirmExternalImport(request) },
            onCancel = { vm.cancelExternalImport(request) },
            onAddCloud = { vm.addCloudExternalImport(request) },
            onConfirmCatalog = { syncMode -> vm.confirmExternalImport(request, syncMode) },
            hasUnlimitedCloud = arcadeWallet.hasUnlimitedPass)
    }

    if (!settings.onboardingDone) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            SetupScreen(vm, onCustomCatalog = { catalogVisible = true })
            SnackbarHost(
                snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(LocalSafeArea.current)
            )
        }
        return
    }

    LaunchedEffect(syncFinished, currentRoute) {
        if (syncFinished && currentRoute != null) {
            catalogVisible = false
            catalogInitialSource = null
            if (currentRoute != "systems") navController.popBackStack("systems", inclusive = false)
            vm.consumeCatalogSyncFinished()
        }
    }

    // Leave library-dependent destinations when an import starts.
    LaunchedEffect(importing) {
        if (importing && !canOpenRouteDuringImport(currentRoute.orEmpty())) {
            navController.popBackStack("systems", inclusive = false)
        }
    }

    fun open(route: String) {
        if (importing && !canOpenRouteDuringImport(route)) return
        navController.navigate(route) { launchSingleTop = true }
    }

    val sounds = LocalUiSounds.current
    // Menus reached from anywhere replace each other instead of piling up, so B always returns
    // to the system or game list the user came from.
    fun openMenu(route: String) {
        if (importing && !canOpenRouteDuringImport(route)) return
        if (route == "search") sounds.play(UiSound.Search) else sounds.play(UiSound.TabSwitch)
        navController.navigate(route) {
            launchSingleTop = true
            if (currentRoute in menuRoutes) {
                currentRoute?.let { popUpTo(it) { inclusive = true } }
            }
        }
    }

    // TV attract mode: after 90s without input the box art takes over the screen. The timer
    // resets on any key or tap, and the slideshow runs in its own dialog window so the screen
    // underneath keeps its focus for when the user comes back.
    val attractEnabled = isTv && settings.supporterUnlocked && settings.attractMode &&
        !importing && !syncingCatalog && !catalogVisible && currentRoute != "arcade" && lifecycleState == Lifecycle.State.RESUMED
    val idle = remember { AttractIdleClock() }
    val input = if (!attractEnabled) Modifier else Modifier
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown) idle.reset()
            false
        }
        .pointerInput(idle) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.pressed }) idle.reset()
                }
            }
        }
    val constrained = LocalConstrained.current
    Box(
        Modifier.fillMaxSize()
            .background(if (settings.retroTheme) RetroInk else MaterialTheme.colorScheme.background)
            .then(input)
    ) {
        val allowBackdropMotion = (currentRoute == null || currentRoute == "systems") && !constrained
        val routeReducedMotion = settings.reducedMotion || !allowBackdropMotion
        val routeUiEffects = remember(settings, allowBackdropMotion, constrained) {
            when {
                constrained -> settings.copy(disabledUiEffects = settings.disabledUiEffects + setOf(
                    UiEffect.NAVIGATION.key, UiEffect.FOCUS.key, UiEffect.CAROUSEL.key,
                    UiEffect.CONSOLE_DETAILS.key, UiEffect.BACKDROP_MOTION.key, UiEffect.BACKDROP_TRANSITION.key
                ))
                allowBackdropMotion -> settings
                else -> settings.copy(disabledUiEffects = settings.disabledUiEffects + UiEffect.BACKDROP_MOTION.key)
            }
        }
        val cheap = !routeUiEffects.animates(UiEffect.NAVIGATION)
        NavigationLayout(constrained, routeUiEffects, routeReducedMotion) {
            NavHost(
                navController = navController,
                startDestination = "systems",
                modifier = Modifier.fillMaxSize(),
                enterTransition = { if (cheap) EnterTransition.None else fadeIn(tween(170)) },
                exitTransition = { if (cheap) ExitTransition.None else fadeOut(tween(140)) },
                popEnterTransition = { if (cheap) EnterTransition.None else fadeIn(tween(170)) },
                popExitTransition = { if (cheap) ExitTransition.None else fadeOut(tween(140)) }
            ) {
                composable("systems") {
                    SystemsScreen(
                        vm = vm,
                        isTr = isTr,
                        onOpenSystem = { open("system/$it") },
                        onOpenSystemGame = { consoleId, gameId -> open("system/$consoleId?game=$gameId") },
                        onFavorites = { openMenu("favorites") },
                        onSearch = { openMenu("search") },
                        onSettings = { openMenu("settings") },
                        onArcade = { open("arcade") },
                        onSelectRomFolder = onSelectRomFolder,
                        onCustomCatalog = {
                            catalogVisible = true
                        }
                    )
                }
                composable("arcade") {
                    MiniGamesScreen(
                        importing = importing,
                        progress = vm.importProgress.collectAsStateWithLifecycle().value,
                        savedBests = settings.miniGameHighScores,
                        onSaveBest = vm::recordMiniGameScore,
                        onExit = { navController.popBackStack() }
                    )
                }
                composable(
                    "system/{consoleId}?game={game}",
                    arguments = listOf(navArgument("game") {
                        type = NavType.StringType
                        defaultValue = ""
                    })
                ) { entry ->
                    if (importing) {
                        ImportWaitScreen(
                            progress = vm.importProgress.collectAsStateWithLifecycle().value,
                            onArcade = { open("arcade") },
                            onBack = { navController.popBackStack() },
                            onCancel = vm::cancelImport
                        )
                    } else CompositionLocalProvider(LocalNavAnimScope provides this) {
                        GameListScreen(
                            vm = vm,
                            isTr = isTr,
                            consoleId = entry.arguments?.getString("consoleId").orEmpty(),
                            preselectedGameId = entry.arguments?.getString("game")?.takeIf { it.isNotEmpty() },
                            onBack = { navController.popBackStack() },
                            onDetails = { open("libgame/${it.id}") },
                            onFavorites = { openMenu("favorites") },
                            onSearch = { openMenu("search") },
                            onSettings = { openMenu("settings") }
                        )
                    }
                }
                composable("favorites") {
                    if (importing) {
                        ImportWaitScreen(
                            progress = vm.importProgress.collectAsStateWithLifecycle().value,
                            onArcade = { open("arcade") },
                            onBack = { navController.popBackStack() },
                            onCancel = vm::cancelImport
                        )
                    } else FavoritesScreen(
                        vm = vm,
                        isTr = isTr,
                        onBack = { navController.popBackStack() },
                        onDetails = { open("libgame/${it.id}") },
                        onSearch = { openMenu("search") },
                        onSettings = { openMenu("settings") }
                    )
                }
                composable("search") {
                    if (importing) {
                        ImportWaitScreen(
                            progress = vm.importProgress.collectAsStateWithLifecycle().value,
                            onArcade = { open("arcade") },
                            onBack = { navController.popBackStack() },
                            onCancel = vm::cancelImport
                        )
                    } else SearchScreen(
                        vm = vm,
                        isTr = isTr,
                        onBack = { navController.popBackStack() },
                        onDetails = { open("libgame/${it.id}") },
                        onSettings = { openMenu("settings") }
                    )
                }
                composable("libgame/{libraryId}") { entry ->
                    if (importing) {
                        ImportWaitScreen(
                            progress = vm.importProgress.collectAsStateWithLifecycle().value,
                            onArcade = { open("arcade") },
                            onBack = { navController.popBackStack() },
                            onCancel = vm::cancelImport
                        )
                    } else CompositionLocalProvider(LocalNavAnimScope provides this) {
                        LibraryDetailScreen(
                            vm = vm,
                            isTr = isTr,
                            libraryId = entry.arguments?.getString("libraryId").orEmpty(),
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
                composable("settings") {
                    RetroSheet(settings.uiScanlines) {
                        SettingsScreen(
                            vm = vm,
                            isTr = isTr,
                            onBack = { navController.popBackStack() },
                            onStats = { open("stats") },
                            onSupporters = { open("supporters") },
                            onShowcase = { open("showcase") },
                            onCoverManager = { open("covers") },
                            onSelectRomFolder = onSelectRomFolder,
                            onCustomCatalog = { catalogVisible = true },
                            onTouchStudio = { open("touchstudio") },
                            onHelp = { open("help") }
                        )
                    }
                }
                composable("help") {
                    RetroSheet(settings.uiScanlines) {
                        com.retrobit.app.ui.screens.HelpCenterScreen(
                            vm = vm,
                            isTr = isTr,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
                composable("touchstudio") {
                    RetroSheet(settings.uiScanlines) {
                        TouchStudioScreen(
                            vm = vm,
                            isTr = isTr,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
                composable("covers") {
                    RetroSheet(settings.uiScanlines) {
                        CoverManagerScreen(
                            vm = vm,
                            isTr = isTr,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
                composable("stats") {
                    RetroSheet(settings.uiScanlines) {
                        StatsScreen(vm = vm, isTr = isTr, onBack = { navController.popBackStack() })
                    }
                }
                composable("supporters") {
                    RetroSheet(settings.uiScanlines) {
                        SupportersScreen(vm = vm, onBack = { navController.popBackStack() })
                    }
                }
                composable("showcase") {
                    RetroSheet(settings.uiScanlines) {
                        ShowcaseScreen(vm = vm, onBack = { navController.popBackStack() })
                    }
                }
            }
        }

        if (!cheap) RouteSweep(currentRoute, Modifier.matchParentSize())

        SnackbarHost(
            snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(LocalSafeArea.current)
                .padding(bottom = 36.dp),
            snackbar = { data -> OrionSnackbarCard(data) }
        )

        if (importing && currentRoute in setOf("settings", "covers", "stats", "supporters", "showcase", "touchstudio", "help")) {
            ImportStatusPill(
                vm = vm,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(LocalSafeArea.current)
                    .padding(bottom = 44.dp)
            )
        }
        StatusBanners(vm)
    }

    if (attractEnabled) {
        AttractTimer(idle, currentRoute, vm, isTr) { game -> open("libgame/${game.id}") }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun NavigationLayout(
    constrained: Boolean,
    settings: SettingsData,
    reducedMotion: Boolean,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion, LocalUiEffects provides settings) {
        if (constrained) content() else SharedTransitionLayout(Modifier.fillMaxSize()) {
            val shared = if (settings.animates(UiEffect.NAVIGATION)) this else null
            CompositionLocalProvider(LocalSharedScope provides shared, content = content)
        }
    }
}

// All input and the timer run on Main. Input only moves the deadline, without a snapshot
// write, coroutine restart or allocation per repeat. Recheck after waking before showing.
internal class AttractIdleClock {
    private val deadline = AtomicLong()

    fun reset(nowMs: Long = android.os.SystemClock.uptimeMillis()) {
        deadline.set(nowMs + 90_000L)
    }

    fun remainingMs(nowMs: Long = android.os.SystemClock.uptimeMillis()): Long =
        (deadline.get() - nowMs).coerceAtLeast(0L)
}

@Composable
private fun AttractTimer(
    idle: AttractIdleClock,
    route: String?,
    vm: AppViewModel,
    isTr: Boolean,
    onOpenGame: (LibraryGame) -> Unit
) {
    var visible by remember(route) { mutableStateOf(false) }
    LaunchedEffect(route, visible) {
        if (visible) return@LaunchedEffect
        idle.reset()
        while (true) {
            val remaining = idle.remainingMs()
            if (remaining == 0L) break
            delay(remaining)
        }
        visible = true
    }
    if (visible) AttractModeDialog(
        vm = vm,
        isTr = isTr,
        onDismiss = { visible = false },
        onOpenGame = { visible = false; onOpenGame(it) }
    )
}

@Composable
private fun BoxScope.StatusBanners(vm: AppViewModel) {
    val context = LocalContext.current
    val livePreview by vm.livePreview.collectAsStateWithLifecycle()
    val supporterPrice by vm.supporterPrice.collectAsStateWithLifecycle()
    var previewUpgradeHighlight by remember { mutableStateOf<String?>(null) }
    val constrained = LocalConstrained.current
    val peers = PhonePadLan.peerSeats
    val activePhoneSeats = remember(peers) { peers.filterValues { it }.keys }
    var prevPhoneSeats by remember { mutableStateOf(activePhoneSeats) }
    var phoneBannerText by remember { mutableStateOf<String?>(null) }
    var phoneBannerConnected by remember { mutableStateOf(false) }
    LaunchedEffect(activePhoneSeats) {
        val added = (activePhoneSeats - prevPhoneSeats).sorted()
        val removed = prevPhoneSeats - activePhoneSeats
        prevPhoneSeats = activePhoneSeats
        phoneBannerText = null
        when {
            added.isNotEmpty() -> {
                phoneBannerConnected = true
                phoneBannerText = context.getString(R.string.pad_connected_banner, added.first() + 1)
                delay(3600)
                phoneBannerText = null
            }
            removed.isNotEmpty() && activePhoneSeats.isEmpty() -> {
                phoneBannerConnected = false
                phoneBannerText = context.getString(R.string.pad_disconnected_banner)
                delay(2400)
                phoneBannerText = null
            }
        }
    }

    AnimatedVisibility(
        visible = phoneBannerText != null,
        enter = if (constrained) EnterTransition.None else fadeIn(tween(180)),
        exit = if (constrained) ExitTransition.None else fadeOut(tween(220)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(LocalSafeArea.current)
            .padding(top = 6.dp)
    ) {
        val pillAccent = if (phoneBannerConnected) Color(0xFF4ADE80) else MaterialTheme.colorScheme.error
        Surface(
            shape = RoundedCornerShape(50),
            color = RetroInk.copy(alpha = 0.92f),
            border = BorderStroke(1.2.dp, pillAccent.copy(alpha = 0.7f)),
            shadowElevation = if (constrained) 0.dp else 6.dp
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.SportsEsports, null, Modifier.size(16.dp), tint = pillAccent)
                Text(
                    phoneBannerText.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
    AnimatedVisibility(
        visible = livePreview != null,
        enter = if (constrained) EnterTransition.None else fadeIn(tween(180)),
        exit = if (constrained) ExitTransition.None else fadeOut(tween(220)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(LocalSafeArea.current)
            .padding(top = if (phoneBannerText != null) 48.dp else 8.dp, start = 12.dp, end = 12.dp)
    ) {
        livePreview?.let { activePreview ->
            val pillGold = Color(0xFFFFD166)
            val pillViolet = Color(0xFF9B7BFF)
            Surface(
                shape = RoundedCornerShape(50),
                color = RetroInk.copy(alpha = 0.94f),
                border = BorderStroke(1.2.dp, pillViolet.copy(alpha = 0.78f)),
                shadowElevation = if (constrained) 0.dp else 8.dp
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        stringResource(
                            R.string.supporter_live_preview_pill,
                            activePreview.label,
                            activePreview.secondsRemaining
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    androidx.compose.material3.Button(
                        onClick = { previewUpgradeHighlight = activePreview.label },
                        shape = RoundedCornerShape(50),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = pillViolet,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            supporterPrice?.let { "$it · ${stringResource(R.string.supporter_live_preview_unlock)}" }
                                ?: stringResource(R.string.supporter_live_preview_unlock),
                            style = MaterialTheme.typography.labelSmall,
                            color = pillGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    androidx.compose.material3.TextButton(
                        onClick = { vm.clearLivePreview() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(
                            "✕",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
            }
        }
    }

    if (previewUpgradeHighlight != null && !LocalUiEffects.current.supporterUnlocked) {
        com.retrobit.app.ui.components.SupporterUpgradeDialog(
            supporterPrice = supporterPrice,
            featureHighlight = previewUpgradeHighlight,
            onBuy = { (context as? android.app.Activity)?.let { vm.purchaseSupporter(it) } },
            onDismiss = { previewUpgradeHighlight = null }
        )
    }

}

/**
 * First frame before the library is ready. A read failure used to leave this box blank forever,
 * so the error state now says what happened, promises the files are untouched, and focuses Retry
 * for the remote. Nothing is reset or deleted here.
 */
@Composable
private fun StartupGate(error: Boolean, onRetry: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(error) {
        if (error) runCatching { retryFocus.requestFocus() }
    }
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 520.dp).padding(horizontal = 32.dp)
        ) {
            Box(
                Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, OrionCookie9),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    modifier = Modifier.size(34.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(20.dp))
            if (!error) {
                CircularProgressIndicator(strokeWidth = 3.dp)
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.library_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    stringResource(R.string.library_load_error_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.library_load_error_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .focusRequester(retryFocus)
                        .tvFocus(RoundedCornerShape(12.dp))
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 30.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.retry),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Non-blocking import status for screens without an inline banner. It is never focusable, so the
 * D-pad keeps working on whatever the user is doing while the ZIP keeps importing.
 */
@Composable
private fun ImportStatusPill(vm: AppViewModel, modifier: Modifier = Modifier) {
    val progress = vm.importProgress.collectAsStateWithLifecycle().value
    val fraction = progress?.fraction
    Surface(
        modifier = modifier.width(300.dp),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    importStageLabel(progress),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (fraction != null) {
                    Text(
                        "${(fraction * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private val menuRoutes = setOf("favorites", "search", "settings")

internal fun canOpenRouteDuringImport(route: String): Boolean =
    route.startsWith("settings") || route == "help" || route == "about" ||
        route == "systems" || route == "arcade"

/** Long form screens sit on an Orion-styled rounded tonal sheet over the calm backdrop. */
@Composable
private fun RetroSheet(scanlines: Boolean, content: @Composable () -> Unit) {
    val retro = LocalRetroTheme.current
    val sheetShape = remember { RoundedCornerShape(28.dp) }
    Box(Modifier.fillMaxSize()) {
        RetroBackdrop(null, scanlines = scanlines, dim = 0.58f)
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = LocalSafeArea.current.calculateTopPadding() + 4.dp,
                    bottom = LocalSafeArea.current.calculateBottomPadding() + 4.dp
                )
                .fillMaxHeight(),
            shape = sheetShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (retro) 0.94f else 0.98f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            shadowElevation = if (LocalConstrained.current) 0.dp else 8.dp
        ) {
            content()
        }
    }
}

@Composable
private fun AttractModeDialog(
    vm: AppViewModel,
    isTr: Boolean,
    onDismiss: () -> Unit,
    onOpenGame: (LibraryGame) -> Unit
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val covers by vm.coverUrls.collectAsStateWithLifecycle()
    val settings = LocalUiEffects.current
    val context = LocalContext.current
    val constrained = LocalConstrained.current
    val reducedMotion = !settings.animates(UiEffect.BACKDROP_MOTION) || constrained
    val slideFadeMillis = if (!constrained && settings.animates(UiEffect.BACKDROP_TRANSITION)) 300 else 0
    // Attract mode is the shop window: only real box art earns a slide, and the library keeps
    // producing new batches instead of looping the same handful of games forever.
    val games = remember(library, covers, settings.customCovers) {
        library.filter { game ->
            val link = settings.customCovers[game.id]
                ?: covers["lib:${game.id}"]
                ?: game.coverUrl
            !link.isNullOrBlank()
        }
    }
    var order by remember(games) { mutableStateOf(games.shuffled()) }
    var index by remember(games) { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val loader = context.imageLoader

    suspend fun prefetch(game: LibraryGame?) {
        val url = game?.let { vm.coverLink(it, settings, covers) }
        if (url.isNullOrBlank()) return
        withContext(Dispatchers.IO) {
            withTimeoutOrNull(5_000) {
                val request = ImageRequest.Builder(context).data(url)
                if (constrained) request.size(384, 512)
                runCatching { loader.execute(request.build()) }
            }
        }
    }

    // Warm the incoming cover before the timer fires; loading it cold after the switch shows the
    // console backdrop first and makes one slide change feel like two separate transitions.
    LaunchedEffect(order, index) {
        val upcoming = if (index + 1 < order.size) {
            order[index + 1]
        } else {
            games.shuffled().firstOrNull { it.id != order.lastOrNull()?.id }
        }
        prefetch(upcoming)
    }

    LaunchedEffect(order, index) {
        if (order.size > 1) {
            delay(6000)
            if (index + 1 < order.size) {
                index += 1
            } else {
                var next = games.shuffled()
                if (next.size > 1 && next.first().id == order.last().id) {
                    next = next.drop(1) + next.first()
                }
                order = next
                index = 0
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(120)
        runCatching { focus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        com.retrobit.app.ui.screens.BindPhonePadDialog(onDismiss = onDismiss)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(focus)
                .focusable()
                .onKeyEvent { event ->
                    val confirm = event.key == Key.DirectionCenter ||
                        event.key == Key.Enter || event.key == Key.NumPadEnter
                    when {
                        // Hold the confirm until release so it is not also read as "any key".
                        confirm && event.type == KeyEventType.KeyDown -> true
                        confirm -> {
                            order.getOrNull(index)?.let(onOpenGame)
                            true
                        }
                        else -> {
                            onDismiss()
                            true
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val game = order.getOrNull(index)
            if (game == null) {
                Text(
                    stringResource(R.string.attract_collection),
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {
                val slide: @Composable (LibraryGame) -> Unit = { current ->
                    val console = ConsoleCatalog.get(current.consoleId)
                    // Each slide zooms slowly for its 6 s on screen (Ken Burns).
                    val zoom = if (reducedMotion) null else remember { Animatable(1f) }
                    if (zoom != null) LaunchedEffect(current.id) {
                        zoom.snapTo(1f)
                        zoom.animateTo(1.12f, tween(7_000, easing = LinearEasing))
                    }
                    Box(Modifier.fillMaxSize()) {
                        GameCover(
                            url = vm.coverLink(current, settings, covers),
                            title = current.title,
                            console = console,
                            modifier = if (zoom == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer {
                                scaleX = zoom.value
                                scaleY = zoom.value
                            },
                            corner = 0.dp
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.25f),
                                        0.5f to Color.Transparent,
                                        1f to Color.Black.copy(alpha = 0.9f)
                                    )
                                )
                        )
                        Column(
                            Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 72.dp, vertical = 56.dp)
                        ) {
                            Text(
                                console?.localizedName(isTr) ?: current.consoleId,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.7f)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                current.title,
                                style = MaterialTheme.typography.displayLarge,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            stringResource(R.string.app_name).uppercase(java.util.Locale.ROOT),
                            style = MaterialTheme.typography.labelLarge,
                            letterSpacing = 6.sp,
                            color = Color.White.copy(alpha = 0.55f),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(horizontal = 44.dp, vertical = 36.dp)
                        )
                        Text(
                            stringResource(R.string.attract_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(horizontal = 44.dp, vertical = 44.dp)
                        )
                    }
                }
                if (slideFadeMillis == 0) slide(game)
                else Crossfade(game, animationSpec = tween(slideFadeMillis), label = "attract", content = slide)
            }
        }
    }
}
