package uz.vohid.send.android

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import android.Manifest
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import uz.vohid.send.ui.*

class MainActivity : ComponentActivity() {
    private val controller get() = (application as App).controller
    private var requested by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Uch tugmali panel qorong'i rejimda och rangli parda bilan qolmasin
        window.isNavigationBarContrastEnforced = false
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        setContent {
            GlassTheme(controller.theme) {
                var page by rememberSaveable { mutableStateOf("home") }
                LaunchedEffect(requested) { requested?.let { page = it; requested = null } }
                SystemBars()
                // Rejim yoqiq bo'lsa "Orqaga" ilovani yopmaydi, fonga o'tkazadi
                BackHandler(enabled = app.web.running) { moveTaskToBack(true) }
                if (controller.intro) IntroScreen(controller::finishIntro) else {
                    // iOS kabi: ichkariga o'ngdan kiradi, orqaga chapdan qaytadi
                    AnimatedContent(page, transitionSpec = {
                        val side = if (depth(targetState) >= depth(initialState)) 1 else -1
                        slideInHorizontally(tween(280)) { it * side } togetherWith slideOutHorizontally(tween(280)) { -it * side }
                    }, label = "page") { shown ->
                        when (shown) {
                            "settings" -> SettingsScreen(app, { page = "home" }) { page = "help" }
                            "help" -> HelpScreen(app) { page = "settings" }
                            "received" -> FilesScreen(controller, sent = false) { page = "home" }
                            "sent" -> FilesScreen(controller, sent = true) { page = "home" }
                            else -> Screen(controller, app.web, { page = "settings" }) { page = it }
                        }
                    }
                }
                Approval(app.web)
            }
        }
        if (savedInstanceState == null) {
            show(intent)
            share(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        show(intent)
        share(intent)
    }

    /** Bildirishnomadan kelganda kerakli ekranni ochadi. */
    private fun show(intent: Intent) {
        if (intent.getStringExtra("page") == "received") requested = "received"
    }

    @Suppress("DEPRECATION")
    private fun share(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> return
        }
        // Ulashishdan kirilganda ham bildirishnomalar ko'rinsin
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        if (uris.isNotEmpty()) sendUris(uris)
        else intent.getStringExtra(Intent.EXTRA_TEXT)?.let(app::deliverText)
    }
}

private fun depth(page: String) = when (page) {
    "home" -> 0
    "help" -> 2
    else -> 1
}

@Composable
private fun SystemBars() {
    val view = LocalView.current
    val dark = isDark()
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}
