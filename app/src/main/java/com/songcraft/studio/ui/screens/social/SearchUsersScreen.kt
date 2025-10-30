// app/src/main/java/com/songcraft/studio/ui/screens/social/SearchUsersScreen.kt
package com.songcraft.studio.ui.screens.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.songcraft.studio.data.model.ConnectionStatus
import com.songcraft.studio.data.model.UserSearchResult
import com.songcraft.studio.viewmodel.MainViewModel

@Composable
fun SearchUsersScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var searchMode by remember { mutableStateOf(SearchMode.NAME) }
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Find Collaborators") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // Search Mode Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = searchMode == SearchMode.NAME,
                    onClick = { searchMode = SearchMode.NAME },
                    label = { Text("By Name") },
                    leadingIcon = {
                        Icon(Icons.Default.Person, null, modifier = Modifier.size(18.dp))
                    }
                )
                FilterChip(
                    selected = searchMode == SearchMode.EMAIL,
                    onClick = { searchMode = SearchMode.EMAIL },
                    label = { Text("By Email") },
                    leadingIcon = {
                        Icon(Icons.Default.Email, null, modifier = Modifier.size(18.dp))
                    }
                )
            }

            Spacer(Modifier.height(16.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    if (it.length >= 2) {
                        viewModel.searchUsers(it)
                    } else {
                        viewModel.clearSearchResults()
                    }
                },
                label = {
                    Text(if (searchMode == SearchMode.EMAIL) "Enter email address" else "Enter name")
                },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = {
                            searchQuery = ""
                            viewModel.clearSearchResults()
                        }) {
                            Icon(Icons.Default.Clear, "Clear")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(Modifier.height(16.dp))

            // Privacy Notice based on current user's cloak mode
            currentUser?.let { user ->
                if (!user.cloakMode.canBeSearchedByEmail() || !user.cloakMode.canBeSearchedByName()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Your Cloak Mode is active. Others cannot search for you, but you can search for them.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }

            // Results
            if (searchQuery.length < 2) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.PersonSearch,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "Search for collaborators",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (searchResults.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.SearchOff,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "No users found",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            "Try a different search term",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(searchResults, key = { it.userId }) { user ->
                        UserSearchResultCard(
                            user = user,
                            onConnect = { viewModel.sendFriendRequest(user.userId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserSearchResultCard(
    user: UserSearchResult,
    onConnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Profile Picture
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
            ) {
                if (user.profilePictureUrl != null) {
                    AsyncImage(
                        model = user.profilePictureUrl,
                        contentDescription = "Profile",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.width(16.dp))

            // User Info
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = user.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (user.isOnline) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(8.dp)
                        ) {}
                    }
                }

                Text(
                    text = user.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (user.bio.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2
                    )
                }

                if (user.mutualCollaborations > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${user.mutualCollaborations} mutual collaborations",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(Modifier.width(8.dp))

            // Action Button
            when (user.connectionStatus) {
                ConnectionStatus.ACCEPTED -> {
                    AssistChip(
                        onClick = {},
                        label = { Text("Connected") },
                        leadingIcon = { Icon(Icons.Default.Check, null, Modifier.size(18.dp)) }
                    )
                }
                ConnectionStatus.PENDING_OUTGOING -> {
                    AssistChip(
                        onClick = {},
                        label = { Text("Pending") },
                        leadingIcon = { Icon(Icons.Default.Schedule, null, Modifier.size(18.dp)) }
                    )
                }
                ConnectionStatus.PENDING_INCOMING -> {
                    AssistChip(
                        onClick = {},
                        label = { Text("Accept") },
                        leadingIcon = { Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp)) }
                    )
                }
                else -> {
                    if (user.canSendRequest) {
                        FilledTonalButton(
                            onClick = onConnect,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.PersonAdd, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Connect")
                        }
                    } else {
                        Text(
                            "Private",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

enum class SearchMode {
    NAME, EMAIL
}

// app/src/main/java/com/songcraft/studio/ui/screens/social/PublicProjectsScreen.kt
package com.songcraft.studio.ui.screens.social

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.songcraft.studio.data.model.PublicProjectInfo
import com.songcraft.studio.viewmodel.MainViewModel

@Composable
fun PublicProjectsScreen(
    viewModel: MainViewModel,
    onProjectClick: (String) -> Unit
) {
    val publicProjects by viewModel.publicProjects.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadPublicProjects()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Discover") }
            )
        }
    ) { padding ->
        if (publicProjects.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "No public projects yet",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Be the first to share your music!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(publicProjects, key = { it.projectId }) { project ->
                    PublicProjectCard(
                        project = project,
                        onLike = { viewModel.likeProject(project.projectId) },
                        onClick = { onProjectClick(project.projectId) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PublicProjectCard(
    project: PublicProjectInfo,
    onLike: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Cover Art
            if (project.coverArtUrl != null) {
                AsyncImage(
                    model = project.coverArtUrl,
                    contentDescription = "Cover Art",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Album,
                        contentDescription = null,
                        modifier = Modifier.size(80.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.padding(16.dp)) {
                // Title and Artist
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleLarge
                )

                Text(
                    text = "by ${project.ownerDisplayName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (project.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = project.description,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Genre and Tags
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    project.genre?.let { genre ->
                        AssistChip(
                            onClick = {},
                            label = { Text(genre) }
                        )
                    }

                    project.tags.take(2).forEach { tag ->
                        AssistChip(
                            onClick = {},
                            label = { Text(tag) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Stats and Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PlayArrow, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                project.playCount.toString(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Favorite, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                project.likeCount.toString(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Comment, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                project.commentCount.toString(),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    IconButton(onClick = onLike) {
                        Icon(Icons.Default.FavoriteBorder, "Like")
                    }
                }
            }
        }
    }
}