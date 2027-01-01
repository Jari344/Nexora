package com.nexora.learning.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraLogo3D
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.feature.career.CareerDetailScreen
import com.nexora.learning.feature.career.CareerScreen
import com.nexora.learning.feature.community.CommunityScreen
import com.nexora.learning.feature.course.AssessmentScreen
import com.nexora.learning.feature.course.CourseDetailScreen
import com.nexora.learning.feature.course.LessonScreen
import com.nexora.learning.feature.documents.DocumentsScreen
import com.nexora.learning.feature.explore.ExploreScreen
import com.nexora.learning.feature.home.HomeScreen
import com.nexora.learning.feature.mylearning.MyLearningScreen
import com.nexora.learning.feature.onboarding.OnboardingScreen
import com.nexora.learning.feature.practice.FlashcardsScreen
import com.nexora.learning.feature.practice.PracticeScreen
import com.nexora.learning.feature.practice.PracticeSessionScreen
import com.nexora.learning.feature.profile.GeminiSettingsScreen
import com.nexora.learning.feature.profile.NotesBookmarksScreen
import com.nexora.learning.feature.profile.ProfileScreen
import com.nexora.learning.feature.profile.SettingsScreen
import com.nexora.learning.feature.search.SearchScreen
import com.nexora.learning.feature.skilltree.SkillTreeScreen
import com.nexora.learning.feature.studio.CodingStudioScreen
import com.nexora.learning.feature.tutor.TutorScreen
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

private fun dec(raw: String?): String =
    if (raw.isNullOrEmpty()) "" else runCatching {
        URLDecoder.decode(raw, StandardCharsets.UTF_8.toString())
    }.getOrDefault(raw)

private data class SidebarItem(val route: String, val label: String, val icon: ImageVector, val isTab: Boolean = false)

@Composable
fun NexoraApp(
    container: AppContainer,
    prefs: UserPreferences,
) {
    val colors = NexoraTheme.colors
    var catalogReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        container.curriculum.ensureLoaded()
        catalogReady = true
    }

    if (!catalogReady) {
        Box(
            modifier = Modifier.fillMaxSize().background(colors.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NexoraLogo3D(size = 76.dp, animated = true, reducedMotion = prefs.reducedMotion)
                Spacer(Modifier.height(14.dp))
                Text("NEXORA", style = MaterialTheme.typography.headlineLarge, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                CircularProgressIndicator(color = colors.accent, trackColor = colors.borderSubtle, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
            }
        }
        return
    }

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val topRoutes = remember { TopTab.entries.map { it.route }.toSet() }
    val showChrome = currentRoute in topRoutes
    var showEcosystemMenu by remember { mutableStateOf(false) }

    val startDest = if (prefs.onboardingCompleted) TopTab.HOME.route else Routes.ONBOARDING

    val navigateTab: (TopTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    val navigateRoute: (String) -> Unit = { route ->
        if (route in topRoutes) {
            navigateTab(TopTab.entries.first { it.route == route })
        } else {
            navController.navigate(route) { launchSingleTop = true }
        }
    }

    val sidebarItems = remember {
        listOf(
            SidebarItem(TopTab.HOME.route, "Home", NexoraIcons.Home, true),
            SidebarItem(TopTab.EXPLORE.route, "Explore", NexoraIcons.Explore, true),
            SidebarItem(Routes.MY_LEARNING, "My Learning", NexoraIcons.BookOpen),
            SidebarItem(TopTab.AI.route, "AI Workspace", NexoraIcons.Spark, true),
            SidebarItem(TopTab.PRACTICE.route, "Practice", NexoraIcons.Practice, true),
            SidebarItem(Routes.CODING_STUDIO, "Coding Studio", NexoraIcons.Code),
            SidebarItem(Routes.CAREER, "Roadmaps", NexoraIcons.Career),
            SidebarItem(Routes.SKILL_TREE, "Skill Tree", NexoraIcons.Nodes),
            SidebarItem(Routes.DOCUMENTS, "Documents", NexoraIcons.Document),
            SidebarItem(Routes.COMMUNITY, "Community", NexoraIcons.Users),
            SidebarItem(TopTab.PROFILE.route, "Achievements", NexoraIcons.Trophy, true),
            SidebarItem(Routes.SETTINGS, "Settings", NexoraIcons.Settings),
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(colors.background)) {
        val isWide = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (isWide && currentRoute != Routes.ONBOARDING) {
                ExpandableSidebar(
                    items = sidebarItems,
                    currentRoute = currentRoute,
                    reducedMotion = prefs.reducedMotion,
                    onSelect = navigateRoute,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .statusBarsPadding()
                    .then(if (!showChrome || isWide) Modifier.navigationBarsPadding() else Modifier),
            ) {
                val animMs = if (prefs.reducedMotion) 0 else 180
                NavHost(
                    navController = navController,
                    startDestination = startDest,
                    modifier = Modifier.weight(1f),
                    enterTransition = { fadeIn(tween(animMs)) + slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, tween(animMs)) { it / 20 } },
                    exitTransition = { fadeOut(tween(animMs)) },
                    popEnterTransition = { fadeIn(tween(animMs)) },
                    popExitTransition = { fadeOut(tween(animMs)) + slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, tween(animMs)) { it / 20 } },
                ) {
                    composable(Routes.ONBOARDING) {
                        OnboardingScreen(
                            container = container,
                            onFinished = {
                                navController.navigate(TopTab.HOME.route) {
                                    popUpTo(Routes.ONBOARDING) { inclusive = true }
                                }
                            },
                        )
                    }
                    composable(TopTab.HOME.route) {
                        HomeScreen(
                            container = container,
                            isWide = isWide,
                            onOpenSearch = { navController.navigate(Routes.SEARCH) },
                            onOpenCourse = { id -> navController.navigate(Routes.course(id)) },
                            onOpenLesson = { id -> navController.navigate(Routes.lesson(id)) },
                            onOpenTutor = { lessonId -> navController.navigate(Routes.tutor(lessonId)) },
                            onOpenExplore = { navigateTab(TopTab.EXPLORE) },
                            onOpenPractice = { mode, filter -> navController.navigate(Routes.practiceSession(mode, filter)) },
                            onOpenFlashcards = { navController.navigate(Routes.flashcards("all")) },
                            onOpenNotes = { navController.navigate(Routes.notesBookmarks("notes")) },
                            onOpenCareer = { navController.navigate(Routes.CAREER) },
                            onOpenCodingStudio = { navController.navigate(Routes.CODING_STUDIO) },
                            onOpenDocuments = { navController.navigate(Routes.DOCUMENTS) },
                            onOpenSkillTree = { navController.navigate(Routes.SKILL_TREE) },
                            onOpenCommunity = { navController.navigate(Routes.COMMUNITY) },
                            onOpenMyLearning = { navController.navigate(Routes.MY_LEARNING) },
                            onOpenEcosystemMenu = { showEcosystemMenu = true },
                        )
                    }
                    composable(TopTab.EXPLORE.route) {
                        ExploreScreen(
                            container = container,
                            isWide = isWide,
                            onOpenSearch = { navController.navigate(Routes.SEARCH) },
                            onOpenCourse = { id -> navController.navigate(Routes.course(id)) },
                        )
                    }
                    composable(TopTab.AI.route) {
                        TutorScreen(
                            lessonId = null,
                            container = container,
                            onBack = { navigateTab(TopTab.HOME) },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        )
                    }
                    composable(TopTab.PRACTICE.route) {
                        PracticeScreen(
                            container = container,
                            isWide = isWide,
                            onStartSession = { mode, filter -> navController.navigate(Routes.practiceSession(mode, filter)) },
                            onOpenFlashcards = { sid -> navController.navigate(Routes.flashcards(sid)) },
                        )
                    }
                    composable(TopTab.PROFILE.route) {
                        ProfileScreen(
                            container = container,
                            isWide = isWide,
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                            onOpenNotes = { navController.navigate(Routes.notesBookmarks("notes")) },
                            onOpenBookmarks = { navController.navigate(Routes.notesBookmarks("bookmarks")) },
                            onOpenTutor = { navigateTab(TopTab.AI) },
                            onOpenLesson = { id -> navController.navigate(Routes.lesson(id)) },
                        )
                    }
                    composable(Routes.CAREER) {
                        CareerScreen(
                            container = container,
                            isWide = isWide,
                            onOpenCareer = { id -> navController.navigate(Routes.careerDetail(id)) },
                        )
                    }
                    composable(Routes.SKILL_TREE) {
                        SkillTreeScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenCourse = { id -> navController.navigate(Routes.course(id)) },
                        )
                    }
                    composable(Routes.MY_LEARNING) {
                        MyLearningScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenCourse = { id -> navController.navigate(Routes.course(id)) },
                            onOpenLesson = { id -> navController.navigate(Routes.lesson(id)) },
                            onOpenNotes = { navController.navigate(Routes.notesBookmarks("notes")) },
                            onOpenExplore = { navigateTab(TopTab.EXPLORE) },
                        )
                    }
                    composable(Routes.CODING_STUDIO) {
                        CodingStudioScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                            onAskAi = { prompt -> navController.navigate(Routes.tutor(null, prompt)) },
                        )
                    }
                    composable(Routes.DOCUMENTS) {
                        DocumentsScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.COMMUNITY) {
                        CommunityScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(Routes.SEARCH) {
                        SearchScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenCourse = { id -> navController.navigate(Routes.course(id)) },
                            onOpenLesson = { id -> navController.navigate(Routes.lesson(id)) },
                            onOpenCareer = { id -> navController.navigate(Routes.careerDetail(id)) },
                        )
                    }
                    composable(Routes.COURSE, arguments = listOf(navArgument("courseId") { type = NavType.StringType })) { entry ->
                        CourseDetailScreen(
                            courseId = dec(entry.arguments?.getString("courseId")),
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenLesson = { lid -> navController.navigate(Routes.lesson(lid)) },
                            onOpenAssessment = { cid, chId -> navController.navigate(Routes.assessment(cid, chId)) },
                            onOpenPractice = { sid -> navController.navigate(Routes.practiceSession("subject", sid)) },
                            onOpenTutor = { lid -> navController.navigate(Routes.tutor(lid)) },
                        )
                    }
                    composable(Routes.LESSON, arguments = listOf(navArgument("lessonId") { type = NavType.StringType })) { entry ->
                        LessonScreen(
                            lessonId = dec(entry.arguments?.getString("lessonId")),
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenLesson = { nextId ->
                                navController.navigate(Routes.lesson(nextId)) { popUpTo(entry.destination.id) { inclusive = true } }
                            },
                            onOpenAssessment = { cid, chId -> navController.navigate(Routes.assessment(cid, chId)) },
                            onOpenTutor = { lid -> navController.navigate(Routes.tutor(lid)) },
                            onOpenNotes = { navController.navigate(Routes.notesBookmarks("notes")) },
                            onOpenGeminiSettings = { navController.navigate(Routes.GEMINI_SETTINGS) },
                        )
                    }
                    composable(
                        Routes.ASSESSMENT,
                        arguments = listOf(navArgument("courseId") { type = NavType.StringType }, navArgument("chapterId") { type = NavType.StringType }),
                    ) { entry ->
                        val rawCh = dec(entry.arguments?.getString("chapterId"))
                        AssessmentScreen(
                            courseId = dec(entry.arguments?.getString("courseId")),
                            chapterId = if (rawCh == "final" || rawCh.isBlank()) null else rawCh,
                            container = container,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        Routes.PRACTICE_SESSION,
                        arguments = listOf(navArgument("mode") { type = NavType.StringType }, navArgument("filter") { type = NavType.StringType }),
                    ) { entry ->
                        PracticeSessionScreen(
                            mode = dec(entry.arguments?.getString("mode")).ifBlank { "all" },
                            filter = dec(entry.arguments?.getString("filter")).ifBlank { "all" },
                            container = container,
                            onBack = { navController.popBackStack() },
                            onAskTutor = { navController.navigate(Routes.tutor(null)) },
                        )
                    }
                    composable(Routes.FLASHCARDS, arguments = listOf(navArgument("subjectId") { type = NavType.StringType })) { entry ->
                        FlashcardsScreen(
                            subjectId = dec(entry.arguments?.getString("subjectId")).ifBlank { "all" },
                            container = container,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        Routes.TUTOR,
                        arguments = listOf(
                            navArgument("lessonId") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("prompt") { type = NavType.StringType; nullable = true; defaultValue = null },
                        ),
                    ) { entry ->
                        TutorScreen(
                            lessonId = dec(entry.arguments?.getString("lessonId")).takeIf { it.isNotBlank() },
                            initialPrompt = dec(entry.arguments?.getString("prompt")).takeIf { it.isNotBlank() },
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                        )
                    }
                    composable(Routes.CAREER_DETAIL, arguments = listOf(navArgument("careerId") { type = NavType.StringType })) { entry ->
                        CareerDetailScreen(
                            careerId = dec(entry.arguments?.getString("careerId")),
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenCourse = { cid -> navController.navigate(Routes.course(cid)) },
                        )
                    }
                    composable(Routes.NOTES_BOOKMARKS, arguments = listOf(navArgument("tab") { type = NavType.StringType })) { entry ->
                        NotesBookmarksScreen(
                            initialTab = dec(entry.arguments?.getString("tab")).ifBlank { "notes" },
                            container = container,
                            onBack = { navController.popBackStack() },
                            onOpenLesson = { lid -> navController.navigate(Routes.lesson(lid)) },
                        )
                    }
                    composable(Routes.SETTINGS) {
                        val latestPrefs by container.preferences.preferences.collectAsStateWithLifecycle(prefs)
                        SettingsScreen(
                            container = container,
                            prefs = latestPrefs,
                            onBack = { navController.popBackStack() },
                            onOpenGeminiSettings = { navController.navigate(Routes.GEMINI_SETTINGS) },
                            onResetCompleted = { navController.navigate(Routes.ONBOARDING) { popUpTo(0) { inclusive = true } } },
                        )
                    }
                    composable(Routes.GEMINI_SETTINGS) {
                        GeminiSettingsScreen(
                            container = container,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                if (showChrome && !isWide) {
                    NexoraBottomBar(currentRoute = currentRoute, onSelectTab = navigateTab)
                }
            }
        }
    }

    if (showEcosystemMenu) {
        AlertDialog(
            onDismissRequest = { showEcosystemMenu = false },
            containerColor = colors.surface,
            title = { Text("NEXORA Ecosystem", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sidebarItems.filterNot { it.isTab }.forEach { item ->
                        NexoraCard(padding = 12.dp, onClick = {
                            showEcosystemMenu = false
                            navigateRoute(item.route)
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(item.icon, null, tint = colors.accent, modifier = Modifier.size(19.dp))
                                Text(item.label, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEcosystemMenu = false }) { Text("Close", color = colors.textSecondary) } },
        )
    }
}

@Composable
private fun NexoraBottomBar(currentRoute: String?, onSelectTab: (TopTab) -> Unit) {
    val colors = NexoraTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.navBarBg)) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.borderSubtle))
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().height(66.dp).padding(horizontal = 6.dp),
        ) {
            val selectedIdx = TopTab.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
            val tabWidth = maxWidth / TopTab.entries.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIdx + (tabWidth - 28.dp) / 2,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "nav_indicator",
            )
            Box(
                modifier = Modifier
                    .padding(start = indicatorOffset)
                    .width(28.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(colors.accent),
            )
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
                TopTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    Column(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onSelectTab(tab) }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (selected) colors.accentMuted else colors.navBarBg).padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Icon(tab.icon, tab.label, tint = if (selected) colors.accent else colors.textTertiary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(tab.label, style = MaterialTheme.typography.labelSmall, color = if (selected) colors.textPrimary else colors.textTertiary, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandableSidebar(
    items: List<SidebarItem>,
    currentRoute: String?,
    reducedMotion: Boolean,
    onSelect: (String) -> Unit,
) {
    val colors = NexoraTheme.colors
    var expanded by remember { mutableStateOf(false) }
    val width by animateDpAsState(
        targetValue = if (expanded) 224.dp else 76.dp,
        animationSpec = if (reducedMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "sidebar_w",
    )

    Row(modifier = Modifier.fillMaxHeight().background(colors.navBarBg).safeDrawingPadding()) {
        Column(
            modifier = Modifier.width(width).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 14.dp, horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { expanded = !expanded }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
            ) {
                NexoraLogo3D(size = 34.dp, reducedMotion = reducedMotion)
                if (expanded) {
                    Spacer(Modifier.width(10.dp))
                    Text("NEXORA", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            items.forEach { item ->
                val selected = currentRoute == item.route
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) colors.accentMuted else colors.navBarBg)
                        .clickable { onSelect(item.route) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = if (expanded) Arrangement.Start else Arrangement.Center,
                ) {
                    Icon(item.icon, item.label, tint = if (selected) colors.accent else colors.textTertiary, modifier = Modifier.size(19.dp))
                    if (expanded) {
                        Spacer(Modifier.width(12.dp))
                        Text(item.label, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.textPrimary else colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(colors.borderSubtle))
    }
}
