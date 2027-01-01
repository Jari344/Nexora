package com.nexora.learning.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nexora.learning.AppContainer
import com.nexora.learning.core.datastore.UserPreferences
import com.nexora.learning.core.designsystem.NexoraAiChipArtwork
import com.nexora.learning.core.designsystem.NexoraBrandWordmark
import com.nexora.learning.core.designsystem.NexoraCard
import com.nexora.learning.core.designsystem.NexoraCircularProgressRing
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraProgressBar
import com.nexora.learning.core.designsystem.NexoraSearchTrigger
import com.nexora.learning.core.designsystem.NexoraSectionHeader
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.engine.ProgressAnalytics
import com.nexora.learning.data.model.Course
import com.nexora.learning.data.repository.AiConnectionMode

/**
 * Screen 3 — Home Dashboard strictly faithful to Screen 2 of nex.png.
 * Zero preloaded demo courses, zero clutter, crisp obsidian + luminous orange craft.
 * Adaptive 2-column balanced layout on tablets (>= 600dp).
 */
@Composable
fun HomeScreen(
    container: AppContainer,
    isWide: Boolean,
    onOpenSearch: () -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenLesson: (String) -> Unit,
    onOpenCourses: () -> Unit,
    onOpenExplore: () -> Unit,
    onOpenTutor: (String?) -> Unit,
    onOpenGeminiSettings: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val colors = NexoraTheme.colors
    val profile by container.progress.profile.collectAsStateWithLifecycle(null)
    val prefs by container.preferences.preferences.collectAsStateWithLifecycle(UserPreferences())
    val courses by container.curriculum.coursesFlow.collectAsStateWithLifecycle()
    val enrollments by container.progress.enrollments.collectAsStateWithLifecycle(emptyList())
    val lessonProgress by container.progress.lessonProgress.collectAsStateWithLifecycle(emptyList())
    val sessions by container.progress.studySessions.collectAsStateWithLifecycle(emptyList())
    val todaySec by container.progress.todaySeconds().collectAsStateWithLifecycle(0L)
    val isOnline by container.networkMonitor.observeOnline().collectAsStateWithLifecycle(container.networkMonitor.isOnline())

    var aiMode by remember { mutableStateOf(AiConnectionMode.UNCONFIGURED) }
    LaunchedEffect(prefs.geminiConnectionMode, prefs.aiBackendUrl, prefs.geminiModel) {
        aiMode = container.aiCourses.resolveActiveMode()
    }

    val completedIds = remember(lessonProgress) { lessonProgress.filter { it.completed }.map { it.lessonId }.toSet() }
    val activeDates = remember(sessions) { sessions.map { it.dateKey }.toSet() }
    val streak = remember(activeDates) { ProgressAnalytics.computeStreak(activeDates) }
    val todayMins = (todaySec / 60L).toInt()
    val displayName = profile?.name?.takeIf { it.isNotBlank() } ?: "Learner"

    val activeCoursePair = remember(courses, enrollments, completedIds) {
        val enrolled = enrollments.firstNotNullOfOrNull { en -> courses.firstOrNull { it.id == en.courseId }?.let { it to en.lastLessonId } }
        val fallback = courses.firstOrNull()?.let { it to null }
        val picked = enrolled ?: fallback
        picked?.let { (course, lastLid) ->
            val nextLid = lastLid?.takeIf { id -> course.allLessons.any { it.id == id } }
                ?: course.allLessons.firstOrNull { it.id !in completedIds }?.id
                ?: course.allLessons.firstOrNull()?.id
            val done = course.allLessons.count { it.id in completedIds }
            val pct = if (course.lessonCount > 0) done.toFloat() / course.lessonCount else 0f
            Triple(course, nextLid, pct)
        }
    }

    val recentCourses = remember(courses) { courses.take(3) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(horizontal = if (isWide) 28.dp else 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header: Orange NEXORA wordmark + Bell / status icon
        item(key = "hdr") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                NexoraBrandWordmark(logoSize = 26.dp, showLogo = false, reducedMotion = prefs.reducedMotion)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!isOnline) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.warningMuted)
                                .border(1.dp, colors.warning.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text("Offline", style = MaterialTheme.typography.labelSmall, color = colors.warning, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable(onClick = onOpenGeminiSettings),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            NexoraIcons.Bell,
                            contentDescription = "AI status & notifications",
                            tint = if (aiMode == AiConnectionMode.UNCONFIGURED) colors.warning else colors.textPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }

        // Greeting + Search pill matching nex.png Screen 2
        item(key = "greeting_search") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Hello, $displayName",
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Ready to learn something new today?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
                NexoraSearchTrigger(
                    placeholder = "Search or generate any course…",
                    trailingFilterIcon = true,
                    onClick = onOpenSearch,
                )
            }
        }

        if (isWide) {
            item(key = "tablet_top_row") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FeaturedAiHeroBanner(
                        aiConfigured = aiMode != AiConnectionMode.UNCONFIGURED,
                        activeModel = prefs.geminiModel,
                        featuredCourse = courses.firstOrNull(),
                        modifier = Modifier.weight(1.2f),
                        onClick = {
                            if (aiMode == AiConnectionMode.UNCONFIGURED) onOpenGeminiSettings()
                            else onOpenExplore()
                        },
                    )
                    LearningPathHeroCard(
                        activeCoursePair = activeCoursePair,
                        completedIds = completedIds,
                        streak = streak,
                        todayMins = todayMins,
                        goalMins = prefs.dailyGoalMinutes,
                        modifier = Modifier.weight(1f),
                        onResume = { lid -> onOpenLesson(lid) },
                        onOpenCourse = onOpenCourse,
                        onOpenExplore = onOpenExplore,
                    )
                }
            }
        } else {
            // Featured AI hero banner matching nex.png
            item(key = "hero") {
                FeaturedAiHeroBanner(
                    aiConfigured = aiMode != AiConnectionMode.UNCONFIGURED,
                    activeModel = prefs.geminiModel,
                    featuredCourse = courses.firstOrNull(),
                    onClick = {
                        if (aiMode == AiConnectionMode.UNCONFIGURED) onOpenGeminiSettings()
                        else onOpenExplore()
                    },
                )
            }

            // Your Learning Path card with circular orange ring
            item(key = "learning_path") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NexoraSectionHeader(
                        title = "Your Learning Path",
                        actionLabel = "See all →",
                        onAction = onOpenCourses,
                    )
                    LearningPathHeroCard(
                        activeCoursePair = activeCoursePair,
                        completedIds = completedIds,
                        streak = streak,
                        todayMins = todayMins,
                        goalMins = prefs.dailyGoalMinutes,
                        onResume = { lid -> onOpenLesson(lid) },
                        onOpenCourse = onOpenCourse,
                        onOpenExplore = onOpenExplore,
                    )
                }
            }
        }

        // Recently Generated Courses (3-column mini card strip matching nex.png Popular Courses)
        item(key = "recent_courses") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NexoraSectionHeader(
                    title = if (recentCourses.isNotEmpty()) "Recently Generated" else "AI Course Studio",
                    actionLabel = "See all →",
                    onAction = if (recentCourses.isNotEmpty()) onOpenCourses else onOpenExplore,
                )
                if (recentCourses.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        recentCourses.forEach { course ->
                            MiniCourseTile(
                                course = course,
                                modifier = Modifier.weight(1f),
                                onClick = { onOpenCourse(course.id) },
                            )
                        }
                        repeat((3 - recentCourses.size).coerceAtLeast(0)) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    // Honest empty state — zero preloaded demo courses!
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudioActionTile("Generate\nCourse", NexoraIcons.Spark, colors.accent, Modifier.weight(1f), onOpenExplore)
                        StudioActionTile("Ask AI\nTutor", NexoraIcons.Lightbulb, colors.accentSecondary, Modifier.weight(1f)) { onOpenTutor(null) }
                        StudioActionTile("API\nSetup", NexoraIcons.Key, colors.success, Modifier.weight(1f), onOpenGeminiSettings)
                    }
                }
            }
        }

        // Learning Progress summary strip
        item(key = "progress_strip") {
            NexoraCard(elevated = true, onClick = onOpenHistory, padding = 16.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Learning Progress", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "${completedIds.size} lesson(s) done · ${courses.size} AI course(s) · ${streak}d streak",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    Text("${todayMins}/${prefs.dailyGoalMinutes}m", style = MaterialTheme.typography.labelLarge, color = colors.accentSecondary)
                }
                Spacer(Modifier.height(10.dp))
                NexoraProgressBar((todayMins.toFloat() / prefs.dailyGoalMinutes.coerceAtLeast(1)).coerceIn(0f, 1f), color = colors.accent, height = 6.dp)
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun FeaturedAiHeroBanner(
    aiConfigured: Boolean,
    activeModel: String,
    featuredCourse: Course?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NexoraTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1F160E), Color(0xFF14110E), Color(0xFF17191D)),
                ),
            )
            .border(1.dp, colors.accent.copy(alpha = 0.42f), RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.accent.copy(alpha = 0.16f))
                        .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = if (aiConfigured) "★ AI Ready" else "★ Setup Needed",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accentSecondary,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = when {
                        !aiConfigured -> "Connect Gemini AI"
                        featuredCourse != null -> featuredCourse.title
                        else -> "Generate Any Course"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        !aiConfigured -> "Add your API key & auto-discover working models."
                        featuredCourse != null -> "Verified model: ${activeModel.ifBlank { "auto" }}"
                        else -> "Search any topic to build a full AI course live."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.ArrowRight, contentDescription = "Open", tint = colors.onAccent, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            NexoraAiChipArtwork(size = 108.dp)
        }
    }
}

@Composable
private fun LearningPathHeroCard(
    activeCoursePair: Triple<Course, String?, Float>?,
    completedIds: Set<String>,
    streak: Int,
    todayMins: Int,
    goalMins: Int,
    modifier: Modifier = Modifier,
    onResume: (String) -> Unit,
    onOpenCourse: (String) -> Unit,
    onOpenExplore: () -> Unit,
) {
    val colors = NexoraTheme.colors
    if (activeCoursePair != null) {
        val (course, nextLid, pct) = activeCoursePair
        NexoraCard(
            modifier = modifier.fillMaxWidth(),
            elevated = true,
            padding = 16.dp,
            onClick = { if (nextLid != null) onResume(nextLid) else onOpenCourse(course.id) },
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NexoraCircularProgressRing(progress = pct, size = 60.dp, strokeWidth = 6.dp)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(course.title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (pct >= 1f) "Course completed · Review →" else "Continue Lesson →",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.accentSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    NexoraProgressBar(pct, color = colors.accent, height = 4.dp)
                }
                Spacer(Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accentMuted)
                        .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NexoraIcons.forCategory(course.categoryId), null, tint = colors.accent, modifier = Modifier.size(22.dp))
                }
            }
        }
    } else {
        NexoraCard(modifier = modifier.fillMaxWidth(), elevated = true, padding = 16.dp, onClick = onOpenExplore) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NexoraCircularProgressRing(
                    progress = (todayMins.toFloat() / goalMins.coerceAtLeast(1)).coerceIn(0f, 1f),
                    size = 60.dp,
                    strokeWidth = 6.dp,
                    label = "${streak}d",
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("No courses generated yet", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Spacer(Modifier.height(3.dp))
                    Text("Create your first AI course →", style = MaterialTheme.typography.bodySmall, color = colors.accentSecondary)
                }
            }
        }
    }
}

@Composable
private fun MiniCourseTile(course: Course, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = NexoraTheme.colors
    val tint = when (course.categoryId.uppercase()) {
        "AI" -> colors.accent
        "TECHNOLOGY" -> colors.info
        "SCIENCE" -> colors.success
        else -> colors.accentSecondary
    }
    NexoraCard(modifier = modifier, elevated = true, padding = 12.dp, onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(NexoraIcons.forCategory(course.categoryId), null, tint = tint, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(
                course.title,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "${course.lessonCount} lessons",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun StudioActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = NexoraTheme.colors
    NexoraCard(modifier = modifier, elevated = true, padding = 12.dp, onClick = onClick) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 2)
        }
    }
}
