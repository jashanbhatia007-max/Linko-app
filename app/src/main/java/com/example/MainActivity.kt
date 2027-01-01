package com.example

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutLinko
import com.example.data.LinkoChatRepository
import com.example.data.LinkoPreferences
import com.example.data.LinkoRepository
import com.example.data.MediaUtils
import com.example.notifications.LinkoNotificationHelper
import com.example.notifications.LinkoNotificationState
import com.example.ui.LinkoViewModel
import com.example.ui.components.AppLockOverlay
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.CallOverlay
import com.example.ui.components.QrConnectModal
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsScreen
import com.example.ui.screens.EventsScreen
import com.example.ui.screens.FindScreen
import com.example.ui.screens.OnboardingProfileScreen
import com.example.ui.screens.RecoveryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatusScreen
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.theme.LinkoTheme
import com.example.ui.theme.LinkoThemeTokens
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pendingDeepLink = mutableStateOf<String?>(null)
    private var pendingConversationId = mutableStateOf<String?>(null)
    private var pendingOpenTab = mutableStateOf<Int?>(null)
    private var pendingCallId = mutableStateOf<String?>(null)
    private var pendingAutoAnswerCall = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.ai.configureAppCheck(this, intent)
        installCrashRecorder(applicationContext)
        val previousCrash = takeLastCrashReport(applicationContext)
        enableEdgeToEdge()
        runCatching { LinkoNotificationHelper.ensureChannels(applicationContext) }
        captureIntentExtras(intent)
        setContent {
            var crashReport by remember { mutableStateOf(previousCrash) }
            if (crashReport != null) {
                LinkoTheme(darkTheme = true) {
                    StartupErrorScreen(
                        title = "LINKO stopped unexpectedly",
                        details = crashReport.orEmpty(),
                        onDismiss = { crashReport = null }
                    )
                }
            } else {
                LinkoAppRoot(
                    deepLink = pendingDeepLink.value,
                    onDeepLinkConsumed = { pendingDeepLink.value = null },
                    openConversationId = pendingConversationId.value,
                    onOpenConversationConsumed = { pendingConversationId.value = null },
                    openTab = pendingOpenTab.value,
                    onOpenTabConsumed = { pendingOpenTab.value = null },
                    openCallId = pendingCallId.value,
                    autoAnswerCall = pendingAutoAnswerCall.value,
                    onOpenCallConsumed = {
                        pendingCallId.value = null
                        pendingAutoAnswerCall.value = false
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureIntentExtras(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) &&
            com.example.calls.LinkoCallService.currentRingingCallId != null
        ) {
            com.example.calls.LinkoCallService.silenceRinging(this)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun captureIntentExtras(intent: Intent?) {
        if (intent == null) return
        intent.dataString?.let { pendingDeepLink.value = it }
        intent.getStringExtra(LinkoNotificationHelper.EXTRA_OPEN_CONVERSATION_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { pendingConversationId.value = it }
        if (intent.hasExtra(LinkoNotificationHelper.EXTRA_OPEN_TAB)) {
            pendingOpenTab.value = intent.getIntExtra(LinkoNotificationHelper.EXTRA_OPEN_TAB, 0)
        }
        intent.getStringExtra(LinkoNotificationHelper.EXTRA_CALL_ID)
            ?.takeIf { it.isNotBlank() }
            ?.let { callId ->
                pendingCallId.value = callId
                pendingAutoAnswerCall.value = intent.getBooleanExtra(LinkoNotificationHelper.EXTRA_AUTO_ANSWER, false)
            }
    }
}

@Composable
private fun LinkoAppRoot(
    deepLink: String?,
    onDeepLinkConsumed: () -> Unit,
    openConversationId: String?,
    onOpenConversationConsumed: () -> Unit,
    openTab: Int?,
    onOpenTabConsumed: () -> Unit,
    openCallId: String?,
    autoAnswerCall: Boolean,
    onOpenCallConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { LinkoPreferences(context.applicationContext) }
    val darkTheme by prefs.darkTheme.collectAsState(initial = true)

    val firebaseReady = remember {
        runCatching {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            }
            FirebaseApp.getApps(context).isNotEmpty()
        }.getOrElse { e ->
            Log.e("LINKO", "Firebase init failed", e)
            false
        }
    }

    if (!firebaseReady) {
        LinkoTheme(darkTheme = darkTheme) {
            StartupErrorScreen(
                title = "Firebase config missing",
                details = "This APK was built without app/google-services.json, so Firebase could not initialize.\n\nPackage: ${context.packageName}",
                onDismiss = null
            )
        }
        return
    }

    var currentUser by remember { mutableStateOf(runCatching { Firebase.auth.currentUser }.getOrNull()) }
    var inRecoveryMode by remember { mutableStateOf(false) }

    // Preserve recovery input across anonymous sign-in transition
    var savedRecoveryKey by remember { mutableStateOf("") }
    var savedBackupContent by remember { mutableStateOf<String?>(null) }
    var savedBackupName by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LinkoTheme(darkTheme = darkTheme) {
        val c = LinkoThemeTokens.colors

        if (currentUser == null) {
            if (inRecoveryMode) {
                RecoveryScreen(
                    isSignedIn = false,
                    viewModel = null,
                    initialKey = savedRecoveryKey,
                    initialBackupContent = savedBackupContent,
                    initialBackupName = savedBackupName,
                    onKeyStateChanged = { k, bc, bn ->
                        savedRecoveryKey = k
                        savedBackupContent = bc
                        savedBackupName = bn
                    },
                    onSignedInKeepRecoveryOpen = {
                        inRecoveryMode = true
                        currentUser = Firebase.auth.currentUser
                    },
                    onRestoredToChats = { inRecoveryMode = false },
                    onBack = { inRecoveryMode = false }
                )
            } else {
                WelcomeAuthScreen(
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                    onOpenRecovery = { inRecoveryMode = true }
                )
            }
        } else {
            val uid = currentUser!!.uid
            key(uid) {
                val vm: LinkoViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory {
                        initializer {
                            val core = LinkoRepository(context.applicationContext)
                            val chat = LinkoChatRepository(core)
                            LinkoViewModel(uid, core, chat, prefs, context.applicationContext)
                        }
                    }
                )

                val profile by vm.profile.collectAsState()
                val profileLoaded by vm.profileLoaded.collectAsState()

                if (inRecoveryMode) {
                    // CRITICAL: Keep Recovery Screen open — never redirect to Onboarding!
                    RecoveryScreen(
                        isSignedIn = true,
                        viewModel = vm,
                        initialKey = savedRecoveryKey,
                        initialBackupContent = savedBackupContent,
                        initialBackupName = savedBackupName,
                        onKeyStateChanged = { k, bc, bn ->
                            savedRecoveryKey = k
                            savedBackupContent = bc
                            savedBackupName = bn
                        },
                        onSignedInKeepRecoveryOpen = { inRecoveryMode = true },
                        onRestoredToChats = {
                            savedRecoveryKey = ""
                            savedBackupContent = null
                            savedBackupName = null
                            inRecoveryMode = false
                        },
                        onBack = { inRecoveryMode = false }
                    )
                } else if (!profileLoaded) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(c.canvas),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = c.accent)
                    }
                } else if (profile == null) {
                    OnboardingProfileScreen(
                        viewModel = vm,
                        onOpenRecovery = { inRecoveryMode = true },
                        onCompleted = {}
                    )
                } else {
                    MainLinkoShell(
                        viewModel = vm,
                        darkTheme = darkTheme,
                        onToggleDarkTheme = { enabled ->
                            scope.launch { prefs.setDarkTheme(enabled) }
                        },
                        onSignOut = {
                            com.example.notifications.LinkoBackgroundSyncService.stop(context.applicationContext)
                            signOutLinko(scope) {
                                currentUser = null
                                inRecoveryMode = false
                            }
                        },
                        deepLink = deepLink,
                        onDeepLinkConsumed = onDeepLinkConsumed,
                        openConversationId = openConversationId,
                        onOpenConversationConsumed = onOpenConversationConsumed,
                        openTab = openTab,
                        onOpenTabConsumed = onOpenTabConsumed,
                        openCallId = openCallId,
                        autoAnswerCall = autoAnswerCall,
                        onOpenCallConsumed = onOpenCallConsumed
                    )
                }
            }
        }
    }
}

@Composable
private fun MainLinkoShell(
    viewModel: LinkoViewModel,
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    deepLink: String?,
    onDeepLinkConsumed: () -> Unit,
    openConversationId: String?,
    onOpenConversationConsumed: () -> Unit,
    openTab: Int?,
    onOpenTabConsumed: () -> Unit,
    openCallId: String?,
    autoAnswerCall: Boolean,
    onOpenCallConsumed: () -> Unit
) {
    val c = LinkoThemeTokens.colors
    val profile by viewModel.profile.collectAsState()
    val selectedConvId by viewModel.selectedConversationId.collectAsState()
    val activeCall by viewModel.activeCall.collectAsState()
    val toast by viewModel.snackbarMessage.collectAsState()
    val pinHashOrNull by viewModel.prefs.appLockPinHash.collectAsState(initial = null)
    val blockScreenshots by viewModel.blockScreenshots.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentTab by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    var showQrModal by remember { mutableStateOf(false) }
    var lockInitialized by remember { mutableStateOf(false) }
    var isAppLocked by remember { mutableStateOf(false) }
    var wasStopped by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(pinHashOrNull) {
        if (!lockInitialized && pinHashOrNull != null) {
            isAppLocked = pinHashOrNull!!.isNotBlank()
            lockInitialized = true
        }
    }

    LaunchedEffect(blockScreenshots) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        if (blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    DisposableEffect(lifecycleOwner, pinHashOrNull) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    LinkoNotificationState.isAppInForeground = true
                    viewModel.startPresenceHeartbeat()
                    viewModel.ensureBackgroundCallServiceRunning()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    LinkoNotificationState.isAppInForeground = false
                    viewModel.stopPresenceHeartbeat()
                    viewModel.setPresence(false)
                }
                Lifecycle.Event.ON_STOP -> wasStopped = true
                Lifecycle.Event.ON_START -> {
                    if (wasStopped && !pinHashOrNull.isNullOrBlank()) {
                        isAppLocked = true
                    }
                    wasStopped = false
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(toast) {
        if (!toast.isNullOrBlank()) {
            snackbarHostState.showSnackbar(toast.orEmpty())
            viewModel.consumeToast()
        }
    }

    LaunchedEffect(deepLink) {
        if (!deepLink.isNullOrBlank()) {
            val parsed = MediaUtils.parseQrPayload(deepLink)
            val query = parsed?.linkoId ?: parsed?.handle
            if (!query.isNullOrBlank()) {
                currentTab = 3
                viewModel.lookupUser(query)
            }
            onDeepLinkConsumed()
        }
    }

    LaunchedEffect(openConversationId) {
        if (!openConversationId.isNullOrBlank()) {
            showSettings = false
            currentTab = 0
            viewModel.openConversation(openConversationId)
            onOpenConversationConsumed()
        }
    }

    LaunchedEffect(openTab) {
        if (openTab != null) {
            if (openTab == 4) {
                showSettings = true
            } else {
                showSettings = false
                currentTab = openTab.coerceIn(0, 3)
            }
            onOpenTabConsumed()
        }
    }

    LaunchedEffect(openCallId, autoAnswerCall) {
        if (!openCallId.isNullOrBlank()) {
            viewModel.handleNotificationCallIntent(openCallId, autoAnswerCall)
            onOpenCallConsumed()
        }
    }

    if (!lockInitialized) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.canvas),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = c.accent)
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (selectedConvId != null) {
            ChatDetailScreen(
                conversationId = selectedConvId!!,
                viewModel = viewModel,
                onBack = { viewModel.openConversation(null) }
            )
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
            )
        } else if (showSettings) {
            Scaffold(
                containerColor = c.canvas,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    SettingsScreen(
                        viewModel = viewModel,
                        darkTheme = darkTheme,
                        onToggleDarkTheme = onToggleDarkTheme,
                        onOpenQr = { showQrModal = true },
                        onSignOut = {
                            showSettings = false
                            onSignOut()
                        },
                        onOpenConversation = { id ->
                            showSettings = false
                            currentTab = 0
                            viewModel.openConversation(id)
                        },
                        onBack = { showSettings = false }
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = c.canvas,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = c.surface,
                        tonalElevation = 0.dp
                    ) {
                        val tabs = listOf(
                            Triple("Chats", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
                            Triple("Status", Icons.Filled.RadioButtonChecked, Icons.Outlined.RadioButtonChecked),
                            Triple("Events", Icons.Filled.Event, Icons.Outlined.Event),
                            Triple("Find", Icons.Filled.Search, Icons.Outlined.Search)
                        )
                        tabs.forEachIndexed { idx, (label, filled, outlined) ->
                            val selected = currentTab == idx
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) filled else outlined,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = c.accent,
                                    selectedTextColor = c.textPrimary,
                                    unselectedIconColor = c.textTertiary,
                                    unselectedTextColor = c.textTertiary,
                                    indicatorColor = c.accentSoft
                                ),
                                modifier = Modifier.testTag("tab_${label.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        0 -> ChatsScreen(
                            viewModel = viewModel,
                            onOpenConversation = { id -> viewModel.openConversation(id) },
                            onOpenQr = { showQrModal = true },
                            onOpenFind = { currentTab = 3 },
                            onOpenSettings = { showSettings = true }
                        )
                        1 -> StatusScreen(
                            viewModel = viewModel,
                            onOpenSettings = { showSettings = true }
                        )
                        2 -> EventsScreen(
                            viewModel = viewModel,
                            onOpenSettings = { showSettings = true }
                        )
                        3 -> FindScreen(
                            viewModel = viewModel,
                            onOpenQr = { showQrModal = true },
                            onOpenConversation = { id ->
                                currentTab = 0
                                viewModel.openConversation(id)
                            },
                            onOpenSettings = { showSettings = true }
                        )
                    }
                }
            }
        }

        if (showQrModal && profile != null) {
            QrConnectModal(
                profile = profile!!,
                onDismiss = { showQrModal = false },
                onQrScanned = { raw ->
                    val parsed = MediaUtils.parseQrPayload(raw)
                    val q = parsed?.linkoId ?: parsed?.handle ?: raw
                    currentTab = 3
                    viewModel.lookupUser(q)
                },
                onToast = { viewModel.showToast(it) }
            )
        }

        activeCall?.let { call ->
            CallOverlay(call = call, viewModel = viewModel)
        }

        val activeGroupRoom by viewModel.activeGroupRoom.collectAsState()
        val allConvs by viewModel.conversations.collectAsState()
        activeGroupRoom?.let { room ->
            val roomTitle = allConvs.firstOrNull { it.id == room.conversationId }?.displayTitle(viewModel.uid)
                ?: "Group Room"
            com.example.ui.components.GroupCallOverlay(
                room = room,
                roomTitle = roomTitle,
                viewModel = viewModel
            )
        }

        if (isAppLocked) {
            AppLockOverlay(
                onVerifyPin = { pin -> viewModel.verifyAppLockPin(pin) },
                onUnlocked = { isAppLocked = false }
            )
        } else {
            val availableUpdate by viewModel.availableUpdate.collectAsState()
            val showUpdateDialog by viewModel.showUpdateDialog.collectAsState()
            val updateDownloadState by viewModel.updateDownloadState.collectAsState()
            if (showUpdateDialog && availableUpdate != null) {
                AppUpdateDialog(
                    config = availableUpdate!!,
                    downloadState = updateDownloadState,
                    onDownload = { viewModel.startUpdateDownload() },
                    onInstall = { viewModel.installDownloadedUpdate() },
                    onOpenBrowser = { viewModel.openUpdateUrlInBrowser() },
                    onDismiss = { viewModel.dismissUpdateDialog() }
                )
            }
        }
    }
}

private const val CRASH_PREFS = "linko_crash_prefs"
private const val CRASH_KEY = "last_crash_report"

private fun installCrashRecorder(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            val trace = buildString {
                append("${throwable.javaClass.name}: ${throwable.message}\n")
                throwable.stackTrace.take(18).forEach { append("  at $it\n") }
                throwable.cause?.let { cause ->
                    append("Caused by: ${cause.javaClass.name}: ${cause.message}\n")
                    cause.stackTrace.take(10).forEach { append("  at $it\n") }
                }
            }
            context.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(CRASH_KEY, trace)
                .commit()
        }
        previous?.uncaughtException(thread, throwable)
    }
}

private fun takeLastCrashReport(context: Context): String? {
    val prefs = context.getSharedPreferences(CRASH_PREFS, Context.MODE_PRIVATE)
    val report = prefs.getString(CRASH_KEY, null)
    if (!report.isNullOrBlank()) {
        prefs.edit().remove(CRASH_KEY).apply()
        return report
    }
    return null
}

@Composable
private fun StartupErrorScreen(
    title: String,
    details: String,
    onDismiss: (() -> Unit)?
) {
    val c = LinkoThemeTokens.colors
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = c.textPrimary
        )
        Text(
            text = "Screenshot or copy this message and share it so we can fix it immediately.",
            style = MaterialTheme.typography.bodySmall,
            color = c.textSecondary
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(c.surface)
                .padding(12.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = details,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = c.textPrimary
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("LINKO Error", details))
                    copied = true
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (copied) "Copied" else "Copy Error")
            }
            if (onDismiss != null) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Continue")
                }
            }
        }
    }
}
