// app/src/main/java/com/songcraft/studio/navigation/AppNavigation.kt
package com.songcraft.studio.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.songcraft.studio.ui.screens.auth.AuthScreen
import com.songcraft.studio.ui.screens.detail.MixerScreen
import com.songcraft.studio.ui.screens.detail.PianoRollScreen
import com.songcraft.studio.ui.screens.detail.ProjectDetailScreen
import com.songcraft.studio.ui.screens.list.ProjectListScreen
import com.songcraft.studio.ui.screens.profile.ProfileScreen
import com.songcraft.studio.ui.screens.settings.SettingsScreen
import com.songcraft.studio.ui.screens.social.PublicProjectsScreen
import com.songcraft.studio.ui.screens.social.SearchUsersScreen
import com.songcraft.studio.viewmodel.MainViewModel

object Routes {
    const val AUTH = "auth"
    const val PROJECT_LIST = "project_list"
    const val PROJECT_DETAIL = "project_detail/{projectId}"
    const val MIXER = "mixer/{projectId}"
    const val PIANO_ROLL = "piano_roll/{projectId}/{trackId}"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"
    const val SEARCH_USERS = "search_users"
    const val PUBLIC_PROJECTS = "public_projects"

    fun projectDetail(projectId: String) = "project_detail/$projectId"
    fun mixer(projectId: String) = "mixer/$projectId"
    fun pianoRoll(projectId: String, trackId: Int) = "piano_roll/$projectId/$trackId"
}

@Composable
fun AppNavigation(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()

    val startDestination = if (currentUser == null) Routes.AUTH else Routes.PROJECT_LIST

    NavHost(navController = navController, startDestination = startDestination) {

        // Auth Screen
        composable(Routes.AUTH) {
            AuthScreen(
                viewModel = viewModel,
                onAuthSuccess = {
                    navController.navigate(Routes.PROJECT_LIST) {
                        popUpTo(Routes.AUTH) { inclusive = true }
                    }
                }
            )
        }

        // Project List (Home)
        composable(Routes.PROJECT_LIST) {
            ProjectListScreen(
                viewModel = viewModel,
                onProjectSelect = { projectId ->
                    viewModel.selectProject(projectId)
                    navController.navigate(Routes.projectDetail(projectId))
                },
                onNavigateToProfile = {
                    navController.navigate(Routes.PROFILE)
                },
                onNavigateToSearch = {
                    navController.navigate(Routes.SEARCH_USERS)
                },
                onNavigateToDiscover = {
                    navController.navigate(Routes.PUBLIC_PROJECTS)
                },
                onNavigateToSettings = {
                    navController.navigate(Routes.SETTINGS)
                }
            )
        }

        // Project Detail
        composable(
            route = Routes.PROJECT_DETAIL,
            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable

            ProjectDetailScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onNavigateToMixer = {
                    navController.navigate(Routes.mixer(projectId))
                },
                onNavigateToPianoRoll = { trackId ->
                    navController.navigate(Routes.pianoRoll(projectId, trackId))
                }
            )
        }

        // Mixer View
        composable(
            route = Routes.MIXER,
            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
        ) {
            MixerScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }

        // Piano Roll
        composable(
            route = Routes.PIANO_ROLL,
            arguments = listOf(
                navArgument("projectId") { type = NavType.StringType },
                navArgument("trackId") { type = NavType.IntType }
            )
        ) { backStackEntry ->
            val trackId = backStackEntry.arguments?.getInt("trackId") ?: -1

            PianoRollScreen(
                viewModel = viewModel,
                trackId = trackId,
                onBack = { navController.popBackStack() }
            )
        }

        // Profile
        composable(Routes.PROFILE) {
            ProfileScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }

        // Search Users
        composable(Routes.SEARCH_USERS) {
            SearchUsersScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }

        // Public Projects (Discover)
        composable(Routes.PUBLIC_PROJECTS) {
            PublicProjectsScreen(
                viewModel = viewModel,
                onProjectClick = { projectId ->
                    navController.navigate(Routes.projectDetail(projectId))
                }
            )
        }

        // Settings
        composable(Routes.SETTINGS) {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}

// app/src/main/java/com/songcraft/studio/MainActivity.kt
package com.songcraft.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.songcraft.studio.navigation.AppNavigation
import com.songcraft.studio.ui.theme.SongCraftStudioTheme
import com.songcraft.studio.viewmodel.MainViewModel
import com.songcraft.studio.viewmodel.MainViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SongCraftStudioTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val viewModel: MainViewModel = viewModel(
                        factory = MainViewModelFactory(application)
                    )

                    AppNavigation(viewModel = viewModel)
                }
            }
        }
    }
}

// app/src/main/java/com/songcraft/studio/ui/theme/Theme.kt
package com.songcraft.studio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Dark color scheme for professional studio aesthetic
val DarkPrimary = Color(0xFF64B5F6) // Light Blue
val DarkSecondary = Color(0xFF81C784) // Light Green
val DarkTertiary = Color(0xFFB39DDB) // Light Purple
val DarkBackground = Color(0xFF121212) // Very Dark Gray
val DarkSurface = Color(0xFF1E1E1E) // Dark Gray
val DarkError = Color(0xFFCF6679)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF0D47A1),
    onPrimaryContainer = Color.White,
    secondary = DarkSecondary,
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF1B5E20),
    onSecondaryContainer = Color.White,
    tertiary = DarkTertiary,
    onTertiary = Color.Black,
    tertiaryContainer = Color(0xFF4527A0),
    onTertiaryContainer = Color.White,
    background = DarkBackground,
    onBackground = Color.White,
    surface = DarkSurface,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF424242),
    onSurfaceVariant = Color(0xFFBDBDBD),
    error = DarkError,
    onError = Color.Black
)

@Composable
fun SongCraftStudioTheme(
    darkTheme: Boolean = true, // Force dark theme for DAW aesthetic
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}

// app/src/main/java/com/songcraft/studio/ui/theme/Type.kt
package com.songcraft.studio.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Typography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)