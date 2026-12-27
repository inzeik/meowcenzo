package com.meowcenzo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.meowcenzo.data.Preferences
import com.meowcenzo.ui.components.MiniPlayer
import com.meowcenzo.ui.screens.LibraryScreen
import com.meowcenzo.ui.screens.NowPlayingScreen
import com.meowcenzo.ui.screens.OnboardingScreen
import com.meowcenzo.ui.screens.SettingsScreen
import com.meowcenzo.ui.screens.SplashScreen
import com.meowcenzo.ui.theme.BgBottom
import com.meowcenzo.ui.theme.BgTop
import com.meowcenzo.ui.theme.MeowcenzoTheme
import com.meowcenzo.viewmodel.PlayerViewModel

private enum class AppStage {
    SPLASH,
    TERMS,
    ONBOARDING,
    MAIN
}

class MainActivity : ComponentActivity() {

    private val viewModel: PlayerViewModel by viewModels()
    private var onPermissionResult: (() -> Unit)? = null
    private var pendingExternalUri: Uri? = null

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onPermissionResult?.invoke()
        if (hasAudioPermission()) {
            pendingExternalUri?.let { uri ->
                pendingExternalUri = null
                viewModel.playExternalUri(uri)
            }
        } else {
            pendingExternalUri = null
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        onPermissionResult?.invoke()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        NativePlayer.ensureInit()

        val prefs = Preferences(applicationContext)
        if (prefs.acceptedTermsVersion >= com.meowcenzo.data.Legal.VERSION &&
            prefs.onboardingCompleted && hasAudioPermission()
        ) {
            viewModel.scanLibrary()
        }

        handleExternalIntent(intent)

        com.meowcenzo.ui.theme.applyTheme(
            runCatching {
                com.meowcenzo.ui.theme.ThemeMode.valueOf(
                    com.meowcenzo.data.Preferences(this).text("theme_mode", "DARK")
                )
            }.getOrDefault(com.meowcenzo.ui.theme.ThemeMode.DARK)
        )

        setContent {
            MeowcenzoTheme {
                var stage by remember { mutableStateOf(AppStage.SPLASH) }
                var hasAudio by remember { mutableStateOf(hasAudioPermission()) }
                var hasNotif by remember { mutableStateOf(hasNotificationPermission()) }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            hasAudio = hasAudioPermission()
                            hasNotif = hasNotificationPermission()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = BgBottom
                ) { innerPadding ->
                    AnimatedContent(
                        targetState = stage,
                        transitionSpec = {
                            (fadeIn(tween(320)) + scaleIn(initialScale = 0.97f)) togetherWith
                                    (fadeOut(tween(220)) + scaleOut(targetScale = 1.03f))
                        },
                        label = "appStage"
                    ) { currentStage ->
                        when (currentStage) {
                            AppStage.SPLASH -> {
                                SplashScreen(
                                    onFinished = {
                                        val p = Preferences(applicationContext)
                                        if (p.acceptedTermsVersion < com.meowcenzo.data.Legal.VERSION) {
                                            stage = AppStage.TERMS
                                        } else if (!p.onboardingCompleted || !hasAudioPermission()) {
                                            stage = AppStage.ONBOARDING
                                        } else {
                                            viewModel.scanLibrary()
                                            stage = AppStage.MAIN
                                        }
                                    }
                                )
                            }

                            AppStage.TERMS -> {
                                com.meowcenzo.ui.screens.TermsScreen(
                                    onAccept = {
                                        val p = Preferences(applicationContext)
                                        p.acceptedTermsVersion = com.meowcenzo.data.Legal.VERSION
                                        if (!p.onboardingCompleted || !hasAudioPermission()) {
                                            stage = AppStage.ONBOARDING
                                        } else {
                                            viewModel.scanLibrary()
                                            stage = AppStage.MAIN
                                        }
                                    },
                                    onDecline = { finish() }
                                )
                            }

                            AppStage.ONBOARDING -> {
                                OnboardingScreen(
                                    hasAudioPermission = hasAudio,
                                    hasNotificationPermission = hasNotif,
                                    onRequestAudioPermission = {
                                        onPermissionResult = {
                                            hasAudio = hasAudioPermission()
                                            hasNotif = hasNotificationPermission()
                                            if (hasAudio) viewModel.scanLibrary()
                                        }
                                        requestAudioPermission()
                                    },
                                    onRequestNotificationPermission = {
                                        onPermissionResult = {
                                            hasAudio = hasAudioPermission()
                                            hasNotif = hasNotificationPermission()
                                        }
                                        requestNotificationPermission()
                                    },
                                    onComplete = {
                                        Preferences(applicationContext).onboardingCompleted = true
                                        hasAudio = hasAudioPermission()
                                        hasNotif = hasNotificationPermission()
                                        viewModel.scanLibrary()
                                        stage = AppStage.MAIN
                                    }
                                )
                            }

                            AppStage.MAIN -> {
                                PlayerRoot(
                                    viewModel = viewModel,
                                    hasPermission = hasAudio,
                                    onRequestPermission = { requestAudioPermission() },
                                    modifier = Modifier.padding(innerPadding)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleExternalIntent(intent)
    }

    private fun handleExternalIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (hasAudioPermission()) {
            viewModel.playExternalUri(uri, intent.type)
        } else {
            pendingExternalUri = uri
            requestAudioPermission()
        }
    }

    private fun hasAudioPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                    PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestAudioPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            audioPermissionLauncher.launch(arrayOf(Manifest.permission.READ_MEDIA_AUDIO))
        } else {
            audioPermissionLauncher.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE))
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun PlayerRoot(
    viewModel: PlayerViewModel,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = viewModel.showSettings || viewModel.nowPlayingExpanded) {
        when {
            viewModel.showSettings -> viewModel.showSettings = false
            viewModel.nowPlayingExpanded -> viewModel.closeNowPlaying()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgBottom)))
    ) {
        LibraryScreen(
            viewModel = viewModel,
            hasPermission = hasPermission,
            onRequestPermission = onRequestPermission,
            modifier = Modifier.fillMaxSize()
        )

        AnimatedVisibility(
            visible = viewModel.showBrowse,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180))
        ) {
            com.meowcenzo.ui.screens.BrowseScreen(viewModel)
        }

        AnimatedVisibility(
            visible = viewModel.currentTrack != null && !viewModel.nowPlayingExpanded && !viewModel.showSettings,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.76f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it * 2 }
            ) + fadeIn(tween(220)) + scaleIn(initialScale = 0.94f),
            exit = slideOutVertically(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMedium
                ),
                targetOffsetY = { it * 2 }
            ) + fadeOut(tween(180)) + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            val track = viewModel.currentTrack ?: return@AnimatedVisibility
            MiniPlayer(
                track = track,
                isPlaying = viewModel.isPlaying,
                positionMs = viewModel.positionMs,
                durationMs = viewModel.durationMs,
                style = viewModel.miniStyle,
                showArtwork = viewModel.miniArtwork,
                barStyle = viewModel.miniBar,
                showPrevious = viewModel.miniPrevious,
                onExpand = { viewModel.openNowPlaying() },
                onPlayPause = { viewModel.togglePlayPause() },
                onPrevious = { viewModel.previous() },
                onNext = { viewModel.next() },
                onQueue = { viewModel.showQueue = true },
                onSeek = { viewModel.seekTo(it) }
            )
        }

        AnimatedVisibility(
            visible = viewModel.nowPlayingExpanded,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it }
            ) + fadeIn() + scaleIn(initialScale = 0.96f),
            exit = slideOutVertically(
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMedium
                ),
                targetOffsetY = { it }
            ) + fadeOut() + scaleOut(targetScale = 0.96f)
        ) {
            com.meowcenzo.ui.components.DragDownToClose(onClose = { viewModel.closeNowPlaying() }) {
                NowPlayingScreen(
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        AnimatedVisibility(
            visible = viewModel.showSettings,
            enter = slideInVertically(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetY = { it }
            ) + fadeIn(),
            exit = slideOutVertically(
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMedium
                ),
                targetOffsetY = { it }
            ) + fadeOut()
        ) {
            SettingsScreen(
                viewModel = viewModel,
                modifier = Modifier.fillMaxSize()
            )
        }

        com.meowcenzo.ui.components.SelectionBar(
            viewModel,
            Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                .padding(bottom = if (viewModel.currentTrack != null) 112.dp else 0.dp)
        )
        com.meowcenzo.ui.components.UndoBar(
            viewModel,
            Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                .padding(bottom = if (viewModel.currentTrack != null) 124.dp else 24.dp)
        )

        AnimatedVisibility(
            visible = viewModel.showQueue,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180))
        ) {
            com.meowcenzo.ui.screens.QueueScreen(viewModel)
        }
        AnimatedVisibility(
            visible = viewModel.showEqualizer,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180))
        ) {
            com.meowcenzo.ui.screens.EqualizerScreen(viewModel)
        }
        AnimatedVisibility(
            visible = viewModel.showOutputInfo,
            enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)) { it / 3 } + fadeIn(),
            exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180))
        ) {
            com.meowcenzo.ui.screens.OutputInfoScreen(viewModel)
        }
        AnimatedVisibility(
            visible = viewModel.showDebugLog,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            com.meowcenzo.ui.screens.DebugLogScreen(viewModel)
        }

        
        val playing = viewModel.currentTrack
        androidx.compose.runtime.LaunchedEffect(playing?.path, playing?.customCoverPath, viewModel.dynamicColor) {
            val target = if (viewModel.dynamicColor && playing != null) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val custom = playing.customCoverPath?.let { android.graphics.BitmapFactory.decodeFile(it) }
                    com.meowcenzo.ui.theme.accentFrom(custom ?: com.meowcenzo.ui.components.loadAlbumArt(playing.path))
                }
            } else com.meowcenzo.ui.theme.DefaultAccent
            androidx.compose.animation.Animatable(com.meowcenzo.ui.theme.Accent)
                .animateTo(target, tween(700)) { com.meowcenzo.ui.theme.Accent = value }
        }
    }
}