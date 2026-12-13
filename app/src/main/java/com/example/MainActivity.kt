package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.repository.UltronFirestoreRepository
import com.example.firebase.configureAppCheck
import com.example.service.UltronOverlayService
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.findActivity
import com.example.ui.screens.BlueprintGalleryScreen
import com.example.ui.screens.FileVaultScreen
import com.example.ui.screens.HologramHubScreen
import com.example.ui.screens.UltronSettingsScreen
import com.example.ui.screens.WebConsoleScreen
import com.example.ui.theme.HoloPanelDark
import com.example.ui.theme.UltronPalettes
import com.example.ui.theme.UltronTheme
import com.example.ui.theme.VoidBlack
import com.example.ui.viewmodel.UltronViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

private enum class UltronTab(val label: String, val icon: ImageVector) {
    HUB("Core", Icons.Default.Hub),
    BLUEPRINTS("3D Lab", Icons.Default.ViewInAr),
    WEB("Web", Icons.Default.Language),
    VAULT("Vault", Icons.Default.Folder),
    MATRIX("Matrix", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureAppCheck(this, intent)

        setContent {
            UltronTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = VoidBlack) {
                    AppRootNavigation()
                }
            }
        }
    }
}

@Composable
private fun AppRootNavigation() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        val uid = currentUser!!.uid
        key(uid) {
            UltronAppShell(currentUserId = uid)
        }
    }
}

@Composable
private fun UltronAppShell(currentUserId: String) {
    val context = LocalContext.current
    val activity = context.findActivity()

    val viewModel: UltronViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                UltronViewModel(app, UltronFirestoreRepository(db), currentUserId)
            }
        }
    )

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val localConfig by viewModel.localConfig.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val palette = UltronPalettes.fromId(settings.hologramTheme)

    var selectedTab by remember { mutableStateOf(UltronTab.HUB) }
    val snackbarHostState = remember { SnackbarHostState() }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }
    var hasPromptedMic by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                hasNotifPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted && settings.wakeWordEnabled) {
            viewModel.voiceEngine.startWakeStandby()
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    // Apply lockscreen flags after first frame so SurfaceSyncGroup never stalls on cold start
    LaunchedEffect(settings.alwaysOnLockscreen) {
        withFrameNanos { }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            activity?.setShowWhenLocked(settings.alwaysOnLockscreen)
            activity?.setTurnScreenOn(settings.alwaysOnLockscreen)
        }
    }

    // Prompt microphone permission once after UI settles, or start wake standby smoothly
    LaunchedEffect(hasMicPermission, settings.wakeWordEnabled) {
        withFrameNanos { }
        delay(350L)
        if (!hasMicPermission && !hasPromptedMic) {
            hasPromptedMic = true
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (hasMicPermission && settings.wakeWordEnabled) {
            viewModel.voiceEngine.startWakeStandby()
        }
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    // Back gesture handling: sub-tabs return to Core Hub; Hub launches 50% floating overlay & minimizes!
    BackHandler {
        if (selectedTab != UltronTab.HUB) {
            selectedTab = UltronTab.HUB
        } else if (localConfig.backgroundOverlayEnabled &&
            Settings.canDrawOverlays(context) &&
            hasMicPermission
        ) {
            UltronOverlayService.startOrUpdate(
                context = context,
                opacityPercent = settings.overlayOpacityPercent.toInt(),
                themeId = settings.hologramTheme,
                showVisual = true
            )
            activity?.moveTaskToBack(true)
        } else {
            activity?.moveTaskToBack(true)
        }
    }

    UltronTheme(palette = palette) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                containerColor = VoidBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(containerColor = HoloPanelDark) {
                            UltronTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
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
                    if (useRail) {
                        NavigationRail(containerColor = HoloPanelDark) {
                            UltronTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (selectedTab) {
                            UltronTab.HUB -> HologramHubScreen(
                                viewModel = viewModel,
                                hasMicPermission = hasMicPermission,
                                onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onOpenProjectsTab = { selectedTab = UltronTab.BLUEPRINTS }
                            )
                            UltronTab.BLUEPRINTS -> BlueprintGalleryScreen(
                                viewModel = viewModel,
                                onProjectedToHub = { selectedTab = UltronTab.HUB }
                            )
                            UltronTab.WEB -> WebConsoleScreen(viewModel = viewModel)
                            UltronTab.VAULT -> FileVaultScreen(viewModel = viewModel)
                            UltronTab.MATRIX -> UltronSettingsScreen(
                                viewModel = viewModel,
                                hasMicPermission = hasMicPermission,
                                hasNotifPermission = hasNotifPermission,
                                onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onRequestNotifPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
