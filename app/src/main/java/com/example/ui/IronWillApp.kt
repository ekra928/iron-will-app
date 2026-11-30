package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.AtmosphericBackground
import com.example.ui.components.StatusBarTopScrim
import com.example.ui.screens.AchievementsScreen
import com.example.ui.screens.CalendarHeatmapScreen
import com.example.ui.screens.DisciplineLevelsScreen
import com.example.ui.screens.GoalScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.JournalEditorScreen
import com.example.ui.screens.MyWhyScreen
import com.example.ui.screens.ProgressReportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SosScreen
import com.example.ui.screens.StoryScreen
import com.example.ui.theme.IronWillTheme
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

object Routes {
    const val HOME = "home"
    const val GOAL = "goal"
    const val STORY = "story"
    const val ACHIEVEMENTS = "achievements"
    const val SETTINGS = "settings"
    const val DISCIPLINE_LEVELS = "discipline_levels"
    const val CALENDAR_HEATMAP = "calendar_heatmap"
    const val PROGRESS_REPORT = "progress_report"
    const val SOS = "sos"
    const val MY_WHY = "my_why"
    const val JOURNAL_EDITOR = "journal_editor?entryId={entryId}"

    fun journalEditor(entryId: Long?): String =
        if (entryId != null) "journal_editor?entryId=$entryId" else "journal_editor"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val bottomNavTabs = listOf(
    NavTab(Routes.HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavTab(Routes.GOAL, "Goal", Icons.Rounded.Flag, Icons.Outlined.Flag, "nav_goal"),
    NavTab(Routes.STORY, "Story", Icons.Rounded.AutoStories, Icons.Outlined.AutoStories, "nav_story"),
    NavTab(Routes.ACHIEVEMENTS, "Badges", Icons.Rounded.EmojiEvents, Icons.Outlined.EmojiEvents, "nav_achievements"),
    NavTab(Routes.SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun IronWillApp(viewModel: IronWillViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val appContext = LocalContext.current
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, appContext) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                Lifecycle.Event.ON_RESUME -> resumeTick++
                Lifecycle.Event.ON_STOP -> {
                    val isChangingConfig = findHostActivity(appContext)?.isChangingConfigurations == true
                    viewModel.onAppBackgrounded(isChangingConfig)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    IronWillTheme(palette = uiState.themePalette) {
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        val palette = LocalAppPalette.current
        val currentRoute = currentDestination?.route
        val showChrome = currentRoute !in setOf(
            Routes.DISCIPLINE_LEVELS,
            Routes.CALENDAR_HEATMAP,
            Routes.PROGRESS_REPORT,
            Routes.SOS,
            Routes.MY_WHY,
            Routes.JOURNAL_EDITOR
        )

        fun navigateToTab(route: String) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        AtmosphericBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        ) { data ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, palette.primaryAccent.copy(alpha = 0.55f)),
                                color = Color.Transparent
                            ) {
                                Snackbar(
                                    snackbarData = data,
                                    containerColor = palette.surfaceCardElevated,
                                    contentColor = TextPrimary,
                                    actionColor = palette.secondaryAccent,
                                    shape = RoundedCornerShape(16.dp)
                                )
                            }
                        }
                    },
                    bottomBar = {
                        if (showChrome && !useNavigationRail) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    thickness = 1.dp
                                )
                                Surface(
                                    color = palette.navBarBg.copy(alpha = 0.96f),
                                    contentColor = TextPrimary
                                ) {
                                    NavigationBar(
                                        containerColor = Color.Transparent,
                                        contentColor = TextPrimary,
                                        windowInsets = WindowInsets.navigationBars,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    ) {
                                        bottomNavTabs.forEach { tab ->
                                            val selected = currentDestination?.hierarchy?.any {
                                                it.route == tab.route
                                            } == true
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigateToTab(tab.route) },
                                                modifier = Modifier.testTag(tab.testTag),
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tab.label
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = tab.label,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = palette.primaryAccent,
                                                    selectedTextColor = palette.secondaryAccent,
                                                    indicatorColor = palette.primaryAccent.copy(alpha = 0.18f),
                                                    unselectedIconColor = TextSecondary,
                                                    unselectedTextColor = TextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (showChrome && useNavigationRail) {
                            NavigationRail(
                                containerColor = palette.navBarBg.copy(alpha = 0.95f),
                                windowInsets = WindowInsets(0, 0, 0, 0),
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                                    .navigationBarsPadding()
                                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                            ) {
                                bottomNavTabs.forEach { tab ->
                                    val selected = currentDestination?.hierarchy?.any {
                                        it.route == tab.route
                                    } == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = palette.primaryAccent,
                                            selectedTextColor = palette.secondaryAccent,
                                            indicatorColor = palette.primaryAccent.copy(alpha = 0.18f),
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary
                                        )
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .then(
                                    if (!showChrome) {
                                        Modifier.statusBarsPadding()
                                    } else {
                                        Modifier
                                    }
                                )
                                .then(
                                    if (!showChrome || useNavigationRail) {
                                        Modifier.navigationBarsPadding()
                                    } else {
                                        Modifier.windowInsetsPadding(
                                            WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
                                        )
                                    }
                                )
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(
                                        if (showChrome && useNavigationRail) {
                                            WindowInsetsSides.End
                                        } else {
                                            WindowInsetsSides.Horizontal
                                        }
                                    )
                                )
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = Routes.HOME,
                                enterTransition = { fadeIn(tween(220)) },
                                exitTransition = { fadeOut(tween(180)) }
                            ) {
                                composable(Routes.HOME) {
                                    HomeScreen(
                                        uiState = uiState,
                                        liveTimerStateFlow = viewModel.liveTimerState,
                                        onOpenAchievements = { navigateToTab(Routes.ACHIEVEMENTS) },
                                        onOpenDisciplineLevels = {
                                            navController.navigate(Routes.DISCIPLINE_LEVELS) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenCalendar = {
                                            navController.navigate(Routes.CALENDAR_HEATMAP) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenReports = {
                                            navController.navigate(Routes.PROGRESS_REPORT) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenSos = {
                                            navController.navigate(Routes.SOS) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenMyWhy = {
                                            navController.navigate(Routes.MY_WHY) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onResetStreak = { note -> viewModel.resetStreak(note) },
                                        onCustomizeBadge = { label, iconId ->
                                            viewModel.setBadge(label, iconId)
                                        },
                                        onShowMessage = { msg -> viewModel.showMessage(msg) }
                                    )
                                }

                                composable(Routes.GOAL) {
                                    GoalScreen(
                                        uiState = uiState,
                                        onSelectGoal = { days, title ->
                                            viewModel.setActiveGoal(days, title)
                                        },
                                        onUpdateMilestoneTitle = { title ->
                                            viewModel.setPersonalMilestoneTitle(title)
                                        },
                                        onAddCustomGoal = { days, title, desc ->
                                            viewModel.addCustomGoal(days, title, desc)
                                        },
                                        onDeleteCustomGoal = { id ->
                                            viewModel.deleteGoal(id)
                                        }
                                    )
                                }

                                composable(Routes.STORY) {
                                    StoryScreen(
                                        uiState = uiState,
                                        onOpenJournalEditor = { entryId ->
                                            navController.navigate(Routes.journalEditor(entryId)) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onDeleteJournalEntry = { id ->
                                            viewModel.deleteJournalEntry(id)
                                        },
                                        onDeleteStreakRecord = { id ->
                                            viewModel.deleteStreakRecord(id)
                                        },
                                        onBiometricUnlocked = { viewModel.markDeviceUnlocked() },
                                        onExternalPromptLaunched = { viewModel.markExternalFlowLaunched() },
                                        onLockNow = { viewModel.lockJournalManually() },
                                        onTouchSession = { viewModel.touchJournalSession() },
                                        onOpenCalendar = {
                                            navController.navigate(Routes.CALENDAR_HEATMAP) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenReports = {
                                            navController.navigate(Routes.PROGRESS_REPORT) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenMyWhy = {
                                            navController.navigate(Routes.MY_WHY) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onShowMessage = { msg -> viewModel.showMessage(msg) },
                                        resumeTick = resumeTick
                                    )
                                }

                                composable(Routes.ACHIEVEMENTS) {
                                    AchievementsScreen(uiState = uiState)
                                }

                                composable(Routes.SETTINGS) {
                                    SettingsScreen(
                                        uiState = uiState,
                                        onSelectTheme = { id -> viewModel.setTheme(id) },
                                        onUpdateQuote = { quote -> viewModel.setCustomQuote(quote) },
                                        onCustomizeBadge = { label, iconId ->
                                            viewModel.setBadge(label, iconId)
                                        },
                                        onUpdateStartDate = { millis ->
                                            viewModel.updateStreakStartDate(millis)
                                        },
                                        onSetReminder = { enabled, hour, minute ->
                                            viewModel.setReminder(enabled, hour, minute)
                                        },
                                        onSendTestNotification = {
                                            viewModel.sendTestNotification()
                                        },
                                        onSetDeviceLockEnabled = { enabled ->
                                            viewModel.setDeviceLockEnabled(enabled)
                                        },
                                        onSetJournalLockTimeout = { minutes ->
                                            viewModel.setJournalLockTimeoutMinutes(minutes)
                                        },
                                        onSetReduceMotion = { enabled ->
                                            viewModel.setReduceMotion(enabled)
                                        },
                                        onExportBackup = { viewModel.exportBackupDetails() },
                                        onPrepareBackupPreview = { json -> viewModel.prepareBackupPreview(json) },
                                        onImportBackup = { json -> viewModel.importBackupJson(json) },
                                        onResetAllData = { viewModel.resetAllData() },
                                        onDeviceUnlocked = { viewModel.markDeviceUnlocked() },
                                        onExternalPickerLaunched = { viewModel.markExternalFlowLaunched() },
                                        onShowMessage = { msg -> viewModel.showMessage(msg) },
                                        resumeTick = resumeTick
                                    )
                                }

                                composable(Routes.DISCIPLINE_LEVELS) {
                                    DisciplineLevelsScreen(
                                        uiState = uiState,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(Routes.CALENDAR_HEATMAP) {
                                    CalendarHeatmapScreen(
                                        uiState = uiState,
                                        onBack = { navController.popBackStack() }
                                    )
                                }

                                composable(Routes.PROGRESS_REPORT) {
                                    ProgressReportScreen(
                                        uiState = uiState,
                                        onBack = { navController.popBackStack() },
                                        onShowMessage = { msg -> viewModel.showMessage(msg) }
                                    )
                                }

                                composable(Routes.SOS) {
                                    SosScreen(
                                        uiState = uiState,
                                        onClose = { navController.popBackStack() },
                                        onResetStreak = { note -> viewModel.resetStreak(note) },
                                        onAddAction = { action -> viewModel.addSosAction(action) },
                                        onUpdateAction = { index, text ->
                                            viewModel.updateSosAction(index, text)
                                        },
                                        onDeleteAction = { index -> viewModel.deleteSosAction(index) }
                                    )
                                }

                                composable(Routes.MY_WHY) {
                                    MyWhyScreen(
                                        uiState = uiState,
                                        onBack = { navController.popBackStack() },
                                        onAddReason = { text, emoji ->
                                            viewModel.addMyWhyReason(text, emoji)
                                        },
                                        onUpdateReason = { reason ->
                                            viewModel.updateMyWhyReason(reason)
                                        },
                                        onDeleteReason = { id ->
                                            viewModel.deleteMyWhyReason(id)
                                        },
                                        onMoveReason = { id, moveUp ->
                                            viewModel.moveMyWhyReason(id, moveUp)
                                        }
                                    )
                                }

                                composable(
                                    route = Routes.JOURNAL_EDITOR,
                                    arguments = listOf(
                                        navArgument("entryId") {
                                            type = NavType.LongType
                                            defaultValue = -1L
                                        }
                                    )
                                ) { backStackEntry ->
                                    val rawId = backStackEntry.arguments?.getLong("entryId") ?: -1L
                                    val targetId = rawId.takeIf { it > 0L }
                                    val initialEntry = remember(targetId, uiState.journalEntries) {
                                        targetId?.let { id ->
                                            uiState.journalEntries.firstOrNull { it.id == id }
                                        }
                                    }
                                    JournalEditorScreen(
                                        entryId = targetId,
                                        initialEntry = initialEntry,
                                        onLoadDraft = { viewModel.loadJournalDraft() },
                                        onSaveDraft = { title, content, category, mood ->
                                            viewModel.saveJournalDraft(title, content, category, mood)
                                        },
                                        onClearDraft = { viewModel.clearJournalDraft() },
                                        onSave = { title, content, category, mood ->
                                            if (initialEntry == null) {
                                                viewModel.addJournalEntry(title, content, category, mood)
                                            } else {
                                                viewModel.updateJournalEntry(
                                                    initialEntry.copy(
                                                        title = title.trim().ifEmpty { "Daily Reflection" },
                                                        content = content.trim(),
                                                        category = category,
                                                        mood = mood
                                                    )
                                                )
                                            }
                                            navController.popBackStack()
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }

                            if (showChrome) {
                                StatusBarTopScrim(modifier = Modifier.align(Alignment.TopCenter))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun findHostActivity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
