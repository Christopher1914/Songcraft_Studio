// app/src/main/java/com/songcraft/studio/ui/layout/LayoutManager.kt
package com.songcraft.studio.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Advanced Layout System supporting multiple view modes
 * - Grid View (Cards)
 * - List View (Detailed rows)
 * - Compact View (Dense information)
 * - Studio View (Pro layout)
 * - Custom layouts with saved preferences
 */

enum class ProjectViewMode {
    GRID,           // 2-column cards with thumbnails
    LIST,           // Full-width rows with details
    COMPACT,        // Dense list for power users
    STUDIO,         // Professional 3-pane layout
    TIMELINE,       // Horizontal timeline view
    CUSTOM          // User-defined layout
}

data class LayoutConfig(
    val viewMode: ProjectViewMode = ProjectViewMode.GRID,
    val itemsPerRow: Int = 2,
    val itemHeight: Dp = 180.dp,
    val showThumbnails: Boolean = true,
    val showMetadata: Boolean = true,
    val compactSpacing: Boolean = false,
    val customConfig: CustomLayoutConfig? = null
)

data class CustomLayoutConfig(
    val columns: Int = 2,
    val cardStyle: CardStyle = CardStyle.ROUNDED,
    val infoPosition: InfoPosition = InfoPosition.BOTTOM,
    val thumbnailSize: ThumbnailSize = ThumbnailSize.LARGE,
    val showWaveform: Boolean = false,
    val showStats: Boolean = true
)

enum class CardStyle {
    ROUNDED,
    SHARP,
    MINIMAL,
    GLASSMORPHIC
}

enum class InfoPosition {
    TOP,
    BOTTOM,
    OVERLAY,
    SIDE
}

enum class ThumbnailSize {
    SMALL,
    MEDIUM,
    LARGE,
    FULL
}

/**
 * Layout calculator for responsive design
 */
class ResponsiveLayoutCalculator {

    fun calculateLayout(
        screenWidth: Dp,
        viewMode: ProjectViewMode,
        userPreference: LayoutConfig?
    ): ComputedLayout {
        return when (viewMode) {
            ProjectViewMode.GRID -> calculateGridLayout(screenWidth, userPreference)
            ProjectViewMode.LIST -> calculateListLayout(screenWidth)
            ProjectViewMode.COMPACT -> calculateCompactLayout(screenWidth)
            ProjectViewMode.STUDIO -> calculateStudioLayout(screenWidth)
            ProjectViewMode.TIMELINE -> calculateTimelineLayout(screenWidth)
            ProjectViewMode.CUSTOM -> calculateCustomLayout(screenWidth, userPreference)
        }
    }

    private fun calculateGridLayout(screenWidth: Dp, config: LayoutConfig?): ComputedLayout {
        val columns = when {
            screenWidth >= 900.dp -> 3
            screenWidth >= 600.dp -> 2
            else -> 1
        }

        val itemWidth = (screenWidth - (16.dp * (columns + 1))) / columns
        val itemHeight = config?.itemHeight ?: 180.dp

        return ComputedLayout(
            columns = columns,
            itemWidth = itemWidth,
            itemHeight = itemHeight,
            spacing = 16.dp,
            showThumbnail = true,
            showFullInfo = true
        )
    }

    private fun calculateListLayout(screenWidth: Dp): ComputedLayout {
        return ComputedLayout(
            columns = 1,
            itemWidth = screenWidth - 32.dp,
            itemHeight = 80.dp,
            spacing = 8.dp,
            showThumbnail = true,
            showFullInfo = true
        )
    }

    private fun calculateCompactLayout(screenWidth: Dp): ComputedLayout {
        return ComputedLayout(
            columns = 1,
            itemWidth = screenWidth - 32.dp,
            itemHeight = 56.dp,
            spacing = 4.dp,
            showThumbnail = false,
            showFullInfo = false
        )
    }

    private fun calculateStudioLayout(screenWidth: Dp): ComputedLayout {
        return ComputedLayout(
            columns = 1,
            itemWidth = screenWidth - 32.dp,
            itemHeight = 120.dp,
            spacing = 12.dp,
            showThumbnail = true,
            showFullInfo = true,
            showWaveform = true,
            showStats = true
        )
    }

    private fun calculateTimelineLayout(screenWidth: Dp): ComputedLayout {
        return ComputedLayout(
            columns = 0, // Horizontal scroll
            itemWidth = 240.dp,
            itemHeight = 160.dp,
            spacing = 16.dp,
            showThumbnail = true,
            showFullInfo = true,
            horizontalScroll = true
        )
    }

    private fun calculateCustomLayout(screenWidth: Dp, config: LayoutConfig?): ComputedLayout {
        val custom = config?.customConfig ?: CustomLayoutConfig()
        val itemWidth = (screenWidth - (16.dp * (custom.columns + 1))) / custom.columns

        return ComputedLayout(
            columns = custom.columns,
            itemWidth = itemWidth,
            itemHeight = when (custom.thumbnailSize) {
                ThumbnailSize.SMALL -> 120.dp
                ThumbnailSize.MEDIUM -> 180.dp
                ThumbnailSize.LARGE -> 240.dp
                ThumbnailSize.FULL -> 320.dp
            },
            spacing = if (config.compactSpacing) 8.dp else 16.dp,
            showThumbnail = true,
            showFullInfo = custom.showStats,
            showWaveform = custom.showWaveform
        )
    }
}

data class ComputedLayout(
    val columns: Int,
    val itemWidth: Dp,
    val itemHeight: Dp,
    val spacing: Dp,
    val showThumbnail: Boolean,
    val showFullInfo: Boolean,
    val showWaveform: Boolean = false,
    val showStats: Boolean = false,
    val horizontalScroll: Boolean = false
)

// app/src/main/java/com/songcraft/studio/ui/components/AdaptiveProjectCard.kt
package com.songcraft.studio.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.songcraft.studio.data.model.SongProject
import com.songcraft.studio.ui.layout.ComputedLayout
import com.songcraft.studio.ui.layout.ProjectViewMode

/**
 * Adaptive project card that changes layout based on view mode
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AdaptiveProjectCard(
    project: SongProject,
    viewMode: ProjectViewMode,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (viewMode) {
        ProjectViewMode.GRID -> GridProjectCard(project, layout, onClick, onLongClick, modifier)
        ProjectViewMode.LIST -> ListProjectCard(project, layout, onClick, onLongClick, modifier)
        ProjectViewMode.COMPACT -> CompactProjectCard(project, layout, onClick, onLongClick, modifier)
        ProjectViewMode.STUDIO -> StudioProjectCard(project, layout, onClick, onLongClick, modifier)
        ProjectViewMode.TIMELINE -> TimelineProjectCard(project, layout, onClick, onLongClick, modifier)
        ProjectViewMode.CUSTOM -> CustomProjectCard(project, layout, onClick, onLongClick, modifier)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridProjectCard(
    project: SongProject,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier
) {
    Card(
        modifier = modifier
            .width(layout.itemWidth)
            .height(layout.itemHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .animateContentSize(spring(stiffness = Spring.StiffnessMedium)),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column {
            // Thumbnail/Waveform
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            ) {
                if (project.coverArtUrl != null) {
                    AsyncImage(
                        model = project.coverArtUrl,
                        contentDescription = "Cover Art",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    // Gradient placeholder
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.secondary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }

                // Visibility badge
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            when (project.visibility) {
                                com.songcraft.studio.data.model.ProjectVisibility.PRIVATE -> Icons.Default.Lock
                                com.songcraft.studio.data.model.ProjectVisibility.COLLABORATORS -> Icons.Default.Group
                                com.songcraft.studio.data.model.ProjectVisibility.PUBLIC -> Icons.Default.Public
                            },
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Info section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1
                )

                if (layout.showFullInfo) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${project.arrangement.tracks.size} tracks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatDate(project.dateModified),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ListProjectCard(
    project: SongProject,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(layout.itemHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Thumbnail
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.MusicNote, null, modifier = Modifier.size(32.dp))
            }

            Spacer(Modifier.width(16.dp))

            // Info
            Column(modifier = Modifier.weight(1f)) {
                Text(project.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Row {
                    AssistChip(
                        onClick = {},
                        label = { Text("${project.arrangement.tracks.size} tracks") },
                        leadingIcon = { Icon(Icons.Default.QueueMusic, null, Modifier.size(18.dp)) }
                    )
                    Spacer(Modifier.width(8.dp))
                    if (project.collaborators.isNotEmpty()) {
                        AssistChip(
                            onClick = {},
                            label = { Text("${project.collaborators.size} collaborators") },
                            leadingIcon = { Icon(Icons.Default.People, null, Modifier.size(18.dp)) }
                        )
                    }
                }
            }

            IconButton(onClick = {}) {
                Icon(Icons.Default.MoreVert, "More options")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactProjectCard(
    project: SongProject,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(layout.itemHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        color = MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                when (project.visibility) {
                    com.songcraft.studio.data.model.ProjectVisibility.PRIVATE -> Icons.Default.Lock
                    com.songcraft.studio.data.model.ProjectVisibility.COLLABORATORS -> Icons.Default.Group
                    com.songcraft.studio.data.model.ProjectVisibility.PUBLIC -> Icons.Default.Public
                },
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(Modifier.width(12.dp))

            Text(
                text = project.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = "${project.arrangement.tracks.size}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Icon(Icons.Default.ChevronRight, null, modifier = Modifier.size(20.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StudioProjectCard(
    project: SongProject,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .height(layout.itemHeight)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            // Left: Waveform preview
            Box(
                modifier = Modifier
                    .weight(0.4f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                // Mock waveform
                Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(48.dp))
            }

            Spacer(Modifier.width(16.dp))

            // Right: Detailed info
            Column(
                modifier = Modifier.weight(0.6f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(project.title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        formatDate(project.dateModified),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Stats row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatItem("Tracks", project.arrangement.tracks.size.toString())
                    StatItem("BPM", project.projectSettings.tempo.toString())
                    StatItem("Key", project.projectSettings.projectKey)
                }

                // Action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = {}) {
                        Icon(Icons.Default.PlayArrow, "Play")
                    }
                    IconButton(onClick = {}) {
                        Icon(Icons.Default.Edit, "Edit")
                    }
                    IconButton(onClick = {}) {
                        Icon(Icons.Default.Share, "Share")
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineProjectCard(
    project: SongProject,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier
) {
    // Horizontal card for timeline view
    GridProjectCard(project, layout, onClick, onLongClick, modifier)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CustomProjectCard(
    project: SongProject,
    layout: ComputedLayout,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier
) {
    // Use grid as base for custom
    GridProjectCard(project, layout, onClick, onLongClick, modifier)
}

private fun formatDate(timestamp: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60000 -> "Just now"
        diff < 3600000 -> "${diff / 60000}m ago"
        diff < 86400000 -> "${diff / 3600000}h ago"
        diff < 604800000 -> "${diff / 86400000}d ago"
        else -> java.text.SimpleDateFormat("MMM dd", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    }
}