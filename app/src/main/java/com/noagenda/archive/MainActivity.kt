package com.noagenda.archive

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noagenda.archive.ui.MainViewModel
import com.noagenda.archive.ui.player.FullPlayerOverlay
import com.noagenda.archive.ui.player.MiniPlayerBar
import com.noagenda.archive.ui.screens.ArchiveScreen
import com.noagenda.archive.ui.screens.LibraryScreen
import com.noagenda.archive.ui.screens.SearchScreen
import com.noagenda.archive.ui.screens.SettingsSheet
import com.noagenda.archive.ui.screens.UniverseScreen
import com.noagenda.archive.ui.theme.NoAgendaTheme

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.noagenda.archive.EXTRA_OPEN_PLAYER"
    }

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory((application as NoAgendaApp).container)
    }

    private val openPlayerTrigger = androidx.compose.runtime.mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
        handleDeepLink(intent)

        setContent {
            NoAgendaRootApp(
                viewModel = viewModel,
                openPlayerSignal = openPlayerTrigger.intValue
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    private fun handleDeepLink(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) {
            openPlayerTrigger.intValue += 1
        }
        val data = intent?.data ?: return
        if (data.host?.contains("noagendashow.net", ignoreCase = true) == true) {
            val segments = data.pathSegments
            val listenIdx = segments.indexOf("listen")
            val code = segments.getOrNull(listenIdx + 1)
            if (!code.isNullOrBlank()) {
                viewModel.playEpisode(code, autoPlay = true)
                openPlayerTrigger.intValue += 1
            }
        }
    }
}

@Composable
private fun NoAgendaRootApp(viewModel: MainViewModel, openPlayerSignal: Int) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableIntStateOf(0) }
    var isPlayerExpanded by rememberSaveable { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(openPlayerSignal) {
        if (openPlayerSignal > 0) {
            isPlayerExpanded = true
        }
    }

    LaunchedEffect(playbackState.errorMessage) {
        val msg = playbackState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.playerController.clearError()
        }
    }

    NoAgendaTheme(themeMode = prefs.themeMode) {
        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    Column(modifier = Modifier.navigationBarsPadding()) {
                        if (playbackState.currentEpisode != null) {
                            MiniPlayerBar(
                                state = playbackState,
                                onExpand = { isPlayerExpanded = true },
                                onTogglePlay = { viewModel.playerController.togglePlayPause() },
                                onSkipBack = { viewModel.playerController.skipBackward() }
                            )
                        }
                        NavigationBar {
                            NavigationBarItem(
                                selected = currentTab == 0,
                                onClick = { currentTab = 0 },
                                icon = { Icon(Icons.Default.Podcasts, contentDescription = "Archive") },
                                label = { Text("Archive") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 1,
                                onClick = { currentTab = 1 },
                                icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                                label = { Text("BingIt & MCP") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 2,
                                onClick = { currentTab = 2 },
                                icon = { Icon(Icons.Default.Bookmarks, contentDescription = "Library") },
                                label = { Text("Library") }
                            )
                            NavigationBarItem(
                                selected = currentTab == 3,
                                onClick = { currentTab = 3 },
                                icon = { Icon(Icons.Default.Public, contentDescription = "Universe") },
                                label = { Text("Universe") }
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                ) {
                    val bottomSpace = innerPadding.calculateBottomPadding()
                    when (currentTab) {
                        0 -> ArchiveScreen(
                            viewModel = viewModel,
                            onOpenSettings = { showSettings = true },
                            onOpenFullPlayer = { isPlayerExpanded = true },
                            contentBottomPadding = bottomSpace
                        )
                        1 -> SearchScreen(
                            viewModel = viewModel,
                            onOpenFullPlayer = { isPlayerExpanded = true },
                            contentBottomPadding = bottomSpace
                        )
                        2 -> LibraryScreen(
                            viewModel = viewModel,
                            onOpenFullPlayer = { isPlayerExpanded = true },
                            contentBottomPadding = bottomSpace
                        )
                        3 -> UniverseScreen(
                            viewModel = viewModel,
                            contentBottomPadding = bottomSpace
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = isPlayerExpanded && playbackState.currentEpisode != null,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                BackHandler(enabled = isPlayerExpanded) {
                    isPlayerExpanded = false
                }
                FullPlayerOverlay(
                    viewModel = viewModel,
                    onDismiss = { isPlayerExpanded = false }
                )
            }

            if (showSettings) {
                SettingsSheet(
                    viewModel = viewModel,
                    onDismiss = { showSettings = false }
                )
            }
        }
    }
}
