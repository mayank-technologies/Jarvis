package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.toArgb
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.assistant.screenshare.AriaScreenShareManager
import com.example.assistant.security.AntiTheftSirenManager
import com.example.assistant.security.SirenGuardState
import com.example.ui.AriaViewModel
import com.example.ui.components.AntiTheftAlertDialog
import com.example.ui.components.ArcBrandLogo
import com.example.ui.components.AriaWebViewDialog
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.QuickToolsScreen
import com.example.ui.screens.RemindersScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceHudScreen
import com.example.ui.theme.ArcTheme
import com.example.ui.theme.AriaTheme
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    private val viewModel: AriaViewModel by viewModels()

    /**
     * Native MediaProjection ActivityResultLauncher for screen capture system permission dialog.
     */
    lateinit var screenCaptureLauncher: ActivityResultLauncher<Intent>
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Register MediaProjection Screen Capture launcher
        screenCaptureLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                AriaScreenShareManager.startScreenShare(this, result.resultCode, result.data!!)
                Toast.makeText(this, "Screen sharing started with floating overlay", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Screen capture permission canceled", Toast.LENGTH_SHORT).show()
            }
        }

        // Initialize MethodChannel Bridge
        methodChannelBridge = MethodChannelBridge(this)

        // Initialize Notification Channel for scheduled reminders & weather
        com.example.notification.AriaNotificationScheduler.createNotificationChannel(this)

        // Initialize Battery Saver & Power Optimization Manager (<20% Auto Threshold)
        com.example.assistant.battery.AriaBatterySaverManager.init(this)

        // Schedule daily morning weather briefing notification at 8:00 AM
        com.example.notification.AriaNotificationScheduler.scheduleDailyMorningWeatherNotification(this, hourOfDay = 8, minute = 0)

        // Note: Runtime permissions (Notifications, Contacts, Calls, Mic, Location, Camera) are requested
        // exclusively via MandatoryPermissionsScreen or contextual rationale prompts with clear 1-line reasoning.

        enableEdgeToEdge()
        setContent {
            val isDarkTheme by viewModel.isDarkTheme.collectAsState()
            LaunchedEffect(isDarkTheme) {
                val barStyle = if (isDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }
            AriaTheme(darkTheme = isDarkTheme) {
                val isInitializing by viewModel.isInitializing.collectAsState()
                val isOnboardingComplete by viewModel.isOnboardingComplete.collectAsState()
                val isPermissionsGranted by viewModel.isPermissionsGranted.collectAsState()
                val userName by viewModel.userName.collectAsState()

                if (isInitializing) {
                    AriaSplashScreen()
                } else if (!isOnboardingComplete) {
                    OnboardingScreen(
                        onComplete = { name ->
                            viewModel.completeOnboarding(name)
                        }
                    )
                } else if (!isPermissionsGranted) {
                    com.example.ui.screens.MandatoryPermissionsScreen(
                        userName = userName,
                        onPermissionsCompleted = {
                            viewModel.completePermissionsSetup()
                        }
                    )
                } else {
                    AriaMainApp(viewModel = viewModel)
                }
            }
        }
    }

    companion object {
        var methodChannelBridge: MethodChannelBridge? = null
            private set
    }
}

/**
 * Native MethodChannel Bridge handler for managing Screen Sharing / MediaProjection requests.
 * Supports MethodChannel channel name "com.example.aria/screenshare".
 */
class MethodChannelBridge(private val activity: MainActivity) {

    companion object {
        const val CHANNEL_NAME = "com.example.aria/screenshare"
    }

    fun handleMethodCall(
        method: String,
        arguments: Map<String, Any>? = null,
        resultCallback: ((Any?) -> Unit)? = null
    ) {
        when (method) {
            "startScreenShare", "requestScreenShare" -> {
                if (!AriaScreenShareManager.isOverlayPermissionGranted(activity)) {
                    AriaScreenShareManager.openOverlayPermissionSettings(activity)
                    resultCallback?.invoke(mapOf("status" to "overlay_permission_required"))
                } else {
                    val captureIntent = AriaScreenShareManager.getScreenCaptureIntent(activity)
                    activity.screenCaptureLauncher.launch(captureIntent)
                    resultCallback?.invoke(mapOf("status" to "permission_dialog_triggered"))
                }
            }
            "stopScreenShare" -> {
                AriaScreenShareManager.stopScreenShare(activity)
                resultCallback?.invoke(mapOf("status" to "stopped"))
            }
            "isSharingActive" -> {
                resultCallback?.invoke(AriaScreenShareManager.isSharingActive.value)
            }
            "isOverlayPermissionGranted" -> {
                resultCallback?.invoke(AriaScreenShareManager.isOverlayPermissionGranted(activity))
            }
            "openOverlaySettings" -> {
                AriaScreenShareManager.openOverlayPermissionSettings(activity)
                resultCallback?.invoke(true)
            }
            else -> {
                resultCallback?.invoke(mapOf("error" to "Method $method not implemented"))
            }
        }
    }
}

@Composable
fun AriaSplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpace),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {
            ArcBrandLogo(
                size = 132.dp,
                animatePulse = true,
                showAmbientGlow = true,
                modifier = Modifier.testTag("splash_arc_logo")
            )
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = "ARC",
                color = ElectricCyan,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 7.sp
            )
            Spacer(modifier = Modifier.height(14.dp))
            CircularProgressIndicator(
                color = CyberCyan,
                strokeWidth = 2.5.dp
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "SYSTEM INITIALIZING...",
                color = TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.sp
            )
        }
    }
}

@Composable
fun AriaMainApp(viewModel: AriaViewModel) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) }
    val activeWebUrl by viewModel.activeWebUrl.collectAsState()
    val guardState by AntiTheftSirenManager.guardState.collectAsState()
    val triggerReason by AntiTheftSirenManager.triggerReason.collectAsState()

    BackHandler(enabled = selectedTab != 0) {
        selectedTab = 0
    }

    activeWebUrl?.let { url ->
        com.example.assistant.SmartAppOpener.launchExternalBrowser(context, url)
        viewModel.closeWebBrowser()
    }

    if (guardState == SirenGuardState.TRIGGERED) {
        AntiTheftAlertDialog(
            reason = triggerReason ?: "Unauthorized phone movement or charger unplug detected!",
            onDisarmClick = {
                AntiTheftSirenManager.disarmSecurity(context)
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar(
                containerColor = ArcTheme.colors.elevatedContainer,
                contentColor = CyberCyan,
                tonalElevation = if (ArcTheme.colors.isDark) 12.dp else 4.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Voice HUD",
                            tint = if (selectedTab == 0) CyberCyan else TextSecondary
                        )
                    },
                    label = {
                        Text(
                            text = "A.I. CORE",
                            fontSize = 10.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 0) CyberCyan else TextSecondary,
                            letterSpacing = 1.sp
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = CyberCyan.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("nav_voice_hud")
                )

                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Reminders",
                            tint = if (selectedTab == 1) CyberCyan else TextSecondary
                        )
                    },
                    label = {
                        Text(
                            text = "TASKS",
                            fontSize = 10.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 1) CyberCyan else TextSecondary,
                            letterSpacing = 1.sp
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = CyberCyan.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("nav_reminders")
                )

                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Widgets,
                            contentDescription = "Quick Tools",
                            tint = if (selectedTab == 2) CyberCyan else TextSecondary
                        )
                    },
                    label = {
                        Text(
                            text = "TOOLS",
                            fontSize = 10.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 2) CyberCyan else TextSecondary,
                            letterSpacing = 1.sp
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = CyberCyan.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("nav_quick_tools")
                )

                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = if (selectedTab == 3) CyberCyan else TextSecondary
                        )
                    },
                    label = {
                        Text(
                            text = "SETTINGS",
                            fontSize = 10.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 3) CyberCyan else TextSecondary,
                            letterSpacing = 1.sp
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        indicatorColor = CyberCyan.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.testTag("nav_settings")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(DeepSpace)
        ) {
            when (selectedTab) {
                0 -> VoiceHudScreen(viewModel = viewModel)
                1 -> RemindersScreen(viewModel = viewModel)
                2 -> QuickToolsScreen(viewModel = viewModel)
                3 -> SettingsScreen(viewModel = viewModel)
            }
        }
    }
}
