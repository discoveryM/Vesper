package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.google.firebase.auth.FirebaseAuth
import com.example.overlay.EXTRA_VOICE_COMMAND
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.UserProfile
import com.example.ui.auth.UserSessionStore
import com.example.ui.home.HomeScreen
import com.example.ui.theme.VesperTheme
import com.example.ui.theme.VesperTokens
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.launch

private suspend fun FirebaseAuth.awaitCurrentUid(): String? =
  suspendCancellableCoroutine { continuation ->
    val listener =
      object : FirebaseAuth.AuthStateListener {
        override fun onAuthStateChanged(auth: FirebaseAuth) {
          if (continuation.isActive) {
            continuation.resume(auth.currentUser?.uid)
            auth.removeAuthStateListener(this)
          }
        }
      }
    addAuthStateListener(listener)
    continuation.invokeOnCancellation { removeAuthStateListener(listener) }
  }

class MainActivity : FragmentActivity() {

  private var pendingVoiceCommand by mutableStateOf<String?>(null)
  private var pendingAssistTrigger by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    extractVoiceCommand(intent)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      VesperTheme {
        VesperAppRoot(
          incomingVoiceCommand = pendingVoiceCommand,
          onConsumeVoiceCommand = { pendingVoiceCommand = null },
        )
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractVoiceCommand(intent)
  }

  private fun extractVoiceCommand(intent: Intent?) {
    val cmd = intent?.getStringExtra(EXTRA_VOICE_COMMAND)?.trim()
    if (!cmd.isNullOrEmpty()) {
      pendingVoiceCommand = cmd
      intent?.removeExtra(EXTRA_VOICE_COMMAND)
    }
  }
}

@Composable
private fun VesperAppRoot(
  incomingVoiceCommand: String?,
  onConsumeVoiceCommand: () -> Unit,
) {
  val context = LocalContext.current
  val sessionStore = remember(context) { UserSessionStore(context.applicationContext) }
  val userProfile by
    sessionStore.userProfileFlow.collectAsStateWithLifecycle(initialValue = null)
  val coroutineScope = rememberCoroutineScope()
  val tokens = VesperTokens.colors

  // Older Vesper versions stored a Google profile locally without a Firebase Auth session.
  // Require a matching Firebase UID before entering the account-backed app.
  LaunchedEffect(userProfile) {
    val profile = userProfile
    if (profile != null && !profile.isGuest) {
      val firebaseAuth = runCatching { FirebaseAuth.getInstance() }.getOrNull()
      // If Firebase config is absent, preserve the existing local session and its local history.
      // Once Firebase is configured, require the persisted profile to match the live Auth user.
      if (firebaseAuth != null && firebaseAuth.awaitCurrentUid() != profile.uid) {
        sessionStore.clearSession()
      }
    }
  }

  Box(
    modifier = Modifier.fillMaxSize().background(tokens.canvasBackground),
  ) {
    AnimatedContent(
      targetState = userProfile,
      transitionSpec = {
        fadeIn(tween(320, easing = FastOutSlowInEasing))
          .togetherWith(fadeOut(tween(220, easing = FastOutSlowInEasing)))
      },
      label = "vesper_auth_navigation",
    ) { activeProfile: UserProfile? ->
      if (activeProfile == null) {
        LoginScreen(
          onSignInSuccess = {
            // Session saved to DataStore; userProfileFlow automatically switches to HomeScreen.
          },
        )
      } else {
        HomeScreen(
          userProfile = activeProfile,
          incomingVoiceCommand = incomingVoiceCommand,
          onConsumeVoiceCommand = onConsumeVoiceCommand,
          onSignOut = {
            coroutineScope.launch {
              sessionStore.clearSession()
            }
          },
        )
      }
    }
  }
}
