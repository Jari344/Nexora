package com.nexora.learning.feature.course

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexora.learning.core.database.LessonProgressEntity
import com.nexora.learning.core.designsystem.NexoraIcons
import com.nexora.learning.core.designsystem.NexoraTheme
import com.nexora.learning.core.engine.LessonJourneyEngine
import com.nexora.learning.core.engine.LessonStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class AttachedImagePayload(
    val displayName: String,
    val mimeType: String,
    val base64Data: String,
    val previewBitmap: Bitmap?,
)

/**
 * Downscales and JPEG-compresses selected photos off the main thread for safe Gemini Vision upload.
 * Keeps base64 payload well under server and mobile memory limits.
 */
object ImageUploadHelper {
    private const val MAX_DIMENSION_PX = 1024
    private const val MAX_BASE64_BYTES = 1_200_000

    suspend fun loadAndCompress(context: Context, uri: Uri): Result<AttachedImagePayload> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "attached-photo.jpg"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) displayName = c.getString(0) ?: displayName
            }

            // First decode bounds only to prevent OOM on large phone camera images.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                ?: error("Unable to open selected image.")

            val maxSide = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxSide / sampleSize > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: error("Unable to decode selected image.")

            val scaled = if (max(decoded.width, decoded.height) > MAX_DIMENSION_PX) {
                val ratio = MAX_DIMENSION_PX.toFloat() / max(decoded.width, decoded.height).toFloat()
                val w = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val h = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, w, h, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else decoded

            var quality = 82
            var jpegBytes: ByteArray
            do {
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                jpegBytes = baos.toByteArray()
                quality -= 12
            } while (jpegBytes.size > (MAX_BASE64_BYTES * 3 / 4) && quality >= 35)

            val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            require(b64.length <= MAX_BASE64_BYTES) { "Image is too large even after compression. Try cropping closer to the question." }

            val thumbSize = 140
            val thumbRatio = thumbSize.toFloat() / max(scaled.width, scaled.height).toFloat().coerceAtLeast(1f)
            val preview = Bitmap.createScaledBitmap(
                scaled,
                (scaled.width * thumbRatio).toInt().coerceAtLeast(1),
                (scaled.height * thumbRatio).toInt().coerceAtLeast(1),
                true,
            )
            if (preview !== scaled) scaled.recycle()

            AttachedImagePayload(
                displayName = displayName,
                mimeType = "image/jpeg",
                base64Data = b64,
                previewBitmap = preview,
            )
        }
    }
}

/**
 * Horizontal sleek connected stepper for phone & compact tablet screens:
 * LEARN -> PRACTICE -> QUESTIONS -> DOUBTS -> COMPLETED
 */
@Composable
fun HorizontalJourneyStepper(
    activeStage: LessonStage,
    progress: LessonProgressEntity?,
    reducedMotion: Boolean,
    onStageClick: (LessonStage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    val stages = LessonStage.entries

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.navBarBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            stages.forEachIndexed { idx, stage ->
                val completed = LessonJourneyEngine.isStageCompleted(stage, progress)
                val unlocked = LessonJourneyEngine.canAccessStage(stage, progress)
                val isCurrent = stage == activeStage

                val nodeBg by animateColorAsState(
                    targetValue = when {
                        isCurrent && completed -> colors.success
                        isCurrent -> colors.accent
                        completed -> colors.successMuted
                        unlocked -> colors.surfaceElevated
                        else -> colors.surfaceInset
                    },
                    animationSpec = if (reducedMotion) tween(0) else tween(220),
                    label = "node_bg_$idx",
                )
                val nodeBorder by animateColorAsState(
                    targetValue = when {
                        isCurrent -> if (completed) colors.success else colors.accent
                        completed -> colors.success
                        unlocked -> colors.accent.copy(alpha = 0.5f)
                        else -> colors.borderSubtle
                    },
                    animationSpec = if (reducedMotion) tween(0) else tween(220),
                    label = "node_border_$idx",
                )
                val scale by animateFloatAsState(
                    targetValue = if (isCurrent && !reducedMotion) 1.08f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "node_scale_$idx",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onStageClick(stage) }
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .clip(CircleShape)
                            .background(nodeBg)
                            .border(if (isCurrent) 2.dp else 1.dp, nodeBorder, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            completed && !isCurrent -> Icon(NexoraIcons.Check, contentDescription = "${stage.label} completed", tint = colors.success, modifier = Modifier.size(14.dp))
                            completed && isCurrent -> Icon(NexoraIcons.Check, contentDescription = "${stage.label} active and completed", tint = Color.White, modifier = Modifier.size(14.dp))
                            !unlocked -> Icon(NexoraIcons.Lock, contentDescription = "${stage.label} locked", tint = colors.textTertiary.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
                            else -> Text(
                                text = "${stage.stepNumber}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isCurrent) colors.onAccent else colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stage.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isCurrent -> colors.textPrimary
                            completed -> colors.success
                            unlocked -> colors.textSecondary
                            else -> colors.textTertiary.copy(alpha = 0.7f)
                        },
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }

                if (idx < stages.lastIndex) {
                    val connectorFilled = LessonJourneyEngine.isStageCompleted(stage, progress)
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(2.dp)
                            .padding(bottom = 14.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (connectorFilled) colors.success else colors.border),
                    )
                }
            }
        }
    }
}

/**
 * Vertical journey timeline rail used on tablet / wide landscape viewports (>= 840dp).
 */
@Composable
fun VerticalJourneyRail(
    courseTitle: String,
    chapterTitle: String,
    activeStage: LessonStage,
    progress: LessonProgressEntity?,
    onStageClick: (LessonStage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    val stages = LessonStage.entries

    Column(
        modifier = modifier
            .width(236.dp)
            .background(colors.navBarBg)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = courseTitle.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.cyan,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = chapterTitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "LESSON JOURNEY",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(8.dp))

        stages.forEachIndexed { idx, stage ->
            val completed = LessonJourneyEngine.isStageCompleted(stage, progress)
            val unlocked = LessonJourneyEngine.canAccessStage(stage, progress)
            val isCurrent = stage == activeStage

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isCurrent) colors.accentMuted else Color.Transparent)
                    .border(
                        width = 1.dp,
                        color = if (isCurrent) colors.accent.copy(alpha = 0.4f) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                    )
                    .clickable { onStageClick(stage) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isCurrent && completed -> colors.success
                                isCurrent -> colors.accent
                                completed -> colors.successMuted
                                unlocked -> colors.surfaceElevated
                                else -> colors.surfaceInset
                            },
                        )
                        .border(
                            1.dp,
                            when {
                                completed -> colors.success
                                isCurrent -> colors.accent
                                unlocked -> colors.border
                                else -> colors.borderSubtle
                            },
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        completed && !isCurrent -> Icon(NexoraIcons.Check, null, tint = colors.success, modifier = Modifier.size(14.dp))
                        completed && isCurrent -> Icon(NexoraIcons.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        !unlocked -> Icon(NexoraIcons.Lock, null, tint = colors.textTertiary, modifier = Modifier.size(12.dp))
                        else -> Text(
                            text = "${stage.stepNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isCurrent) colors.onAccent else colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stage.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = when {
                            isCurrent -> colors.textPrimary
                            unlocked -> colors.textSecondary
                            else -> colors.textTertiary
                        },
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Text(
                        text = when {
                            isCurrent && completed -> "Reviewing"
                            isCurrent -> "Current stage"
                            completed -> "Completed"
                            unlocked -> "Unlocked"
                            else -> "Locked"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            completed -> colors.success
                            isCurrent -> colors.accent
                            else -> colors.textTertiary
                        },
                    )
                }
            }
            if (idx < stages.lastIndex) {
                Box(
                    modifier = Modifier
                        .padding(start = 23.dp)
                        .width(2.dp)
                        .height(10.dp)
                        .background(if (completed) colors.success else colors.borderSubtle),
                )
            }
        }
    }
}

/**
 * Compact 5-dot mini indicator for Course syllabus rows showing exact stage progression per lesson.
 */
@Composable
fun MiniStageDots(
    progress: LessonProgressEntity?,
    modifier: Modifier = Modifier,
) {
    val colors = NexoraTheme.colors
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LessonStage.entries.forEach { stage ->
            val done = LessonJourneyEngine.isStageCompleted(stage, progress)
            val unlocked = LessonJourneyEngine.canAccessStage(stage, progress)
            Box(
                modifier = Modifier
                    .size(if (done) 7.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            done -> colors.success
                            unlocked && progress != null -> colors.accent
                            else -> colors.border
                        },
                    ),
            )
        }
    }
}
