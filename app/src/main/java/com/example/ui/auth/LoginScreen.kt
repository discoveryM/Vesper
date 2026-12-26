package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import java.security.MessageDigest
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.VesperTheme
import com.example.ui.theme.VesperTokens
import com.example.ui.theme.hairlineBorder
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.android.gms.tasks.Task
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.vesperSessionDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "vesper_user_session")

@Immutable
data class UserProfile(
  val firstName: String,
  val email: String? = null,
  val profilePictureUri: String? = null,
  val isGuest: Boolean = false,
  val uid: String = "",
  val phoneNumber: String? = null,
) {
  val accountKey: String
    get() =
      when {
        isGuest -> "guest"
        uid.isNotBlank() -> uid.trim()
        !email.isNullOrBlank() -> email.trim().lowercase()
        else -> "guest"
      }
}

class UserSessionStore(private val context: Context) {
  private object Keys {
    val IS_SIGNED_IN = booleanPreferencesKey("is_signed_in")
    val FIRST_NAME = stringPreferencesKey("first_name")
    val EMAIL = stringPreferencesKey("email")
    val PROFILE_URI = stringPreferencesKey("profile_picture_uri")
    val IS_GUEST = booleanPreferencesKey("is_guest")
    val UID = stringPreferencesKey("uid")
    val PHONE_NUMBER = stringPreferencesKey("phone_number")
  }

  val userProfileFlow: Flow<UserProfile?> =
    context.vesperSessionDataStore.data.map { prefs ->
      if (prefs[Keys.IS_SIGNED_IN] != true) {
        null
      } else {
        val guest = prefs[Keys.IS_GUEST] == true
        UserProfile(
          firstName = prefs[Keys.FIRST_NAME].orEmpty().ifBlank { "Guest" },
          email = prefs[Keys.EMAIL],
          profilePictureUri = prefs[Keys.PROFILE_URI],
          isGuest = guest,
          uid = if (guest) "guest" else prefs[Keys.UID].orEmpty(),
          phoneNumber = prefs[Keys.PHONE_NUMBER],
        )
      }
    }

  suspend fun saveProfile(profile: UserProfile) {
    context.vesperSessionDataStore.edit { prefs ->
      prefs[Keys.IS_SIGNED_IN] = true
      prefs[Keys.FIRST_NAME] = profile.firstName
      if (profile.email != null) prefs[Keys.EMAIL] = profile.email else prefs.remove(Keys.EMAIL)
      if (profile.profilePictureUri != null) {
        prefs[Keys.PROFILE_URI] = profile.profilePictureUri
      } else {
        prefs.remove(Keys.PROFILE_URI)
      }
      prefs[Keys.IS_GUEST] = profile.isGuest
      if (profile.uid.isNotBlank()) prefs[Keys.UID] = profile.uid else prefs.remove(Keys.UID)
      if (profile.phoneNumber != null) prefs[Keys.PHONE_NUMBER] = profile.phoneNumber else prefs.remove(Keys.PHONE_NUMBER)
    }
  }

  suspend fun clearSession() {
    runCatching { FirebaseAuth.getInstance().signOut() }
    runCatching {
      CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
    context.vesperSessionDataStore.edit { it.clear() }
  }
}

@Composable
fun LoginScreen(
  onSignInSuccess: (UserProfile) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tokens = VesperTokens.colors
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val sessionStore = remember(context) { UserSessionStore(context.applicationContext) }

  val clipboardManager = LocalClipboardManager.current
  val packageSha1 = remember(context) { getPackageSigningSha1(context) }

  var isAuthenticating by remember { mutableStateOf(false) }
  var errorMessage by remember { mutableStateOf<String?>(null) }
  var showSha1CopyAction by remember { mutableStateOf(false) }
  var sha1Copied by remember { mutableStateOf(false) }
  var contentVisible by remember { mutableStateOf(false) }
  var phoneNumber by remember { mutableStateOf("") }
  var otpCode by remember { mutableStateOf("") }
  var phoneVerificationId by remember { mutableStateOf<String?>(null) }

  suspend fun saveFirebaseUser(firebaseUser: FirebaseUser, fallbackPhone: String? = null) {
    val displayName = firebaseUser.displayName?.trim().orEmpty()
    val firstName = displayName.substringBefore(" ").ifBlank { "Friend" }
    val profile = UserProfile(
      firstName = firstName,
      email = firebaseUser.email,
      profilePictureUri = firebaseUser.photoUrl?.toString(),
      isGuest = false,
      uid = firebaseUser.uid,
      phoneNumber = firebaseUser.phoneNumber ?: fallbackPhone,
    )
    sessionStore.saveProfile(profile)
    onSignInSuccess(profile)
  }

  LaunchedEffect(Unit) { contentVisible = true }

  fun handleGoogleSignIn() {
    if (isAuthenticating) return
    errorMessage = null
    showSha1CopyAction = false
    sha1Copied = false

    val webClientResId =
      context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    val defaultClientId =
      if (webClientResId != 0) context.getString(webClientResId) else ""
    val candidateClientIds =
      resolveCandidateWebClientIds(
        buildConfigWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID,
        defaultWebClientIdRes = defaultClientId,
      )

    if (candidateClientIds.isEmpty()) {
      errorMessage = context.getString(R.string.login_web_client_id_hint)
      return
    }
    val activity = context.findActivity()
    if (activity == null) {
      errorMessage = "Unable to open Google Sign-In from current context."
      return
    }

    isAuthenticating = true
    coroutineScope.launch {
      var activeClientId = candidateClientIds.first()
      try {
        val credentialManager = CredentialManager.create(activity)
        val nonce = generateSecureRandomNonce()

        var result: androidx.credentials.GetCredentialResponse? = null
        var lastCredError: GetCredentialException? = null

        for (clientId in candidateClientIds) {
          activeClientId = clientId
          val googleIdOption =
            buildGoogleIdOption(
              serverClientId = clientId,
              nonce = nonce,
            )
          val idRequest =
            GetCredentialRequest.Builder()
              .addCredentialOption(googleIdOption)
              .build()

          Log.d(
            "Auth",
            "Requesting Google ID credential via GetGoogleIdOption (filterByAuthorizedAccounts=false, serverClientId=$clientId, package=${context.packageName})",
          )

          try {
            result = credentialManager.getCredential(context = activity, request = idRequest)
            break
          } catch (e: GetCredentialException) {
            if (!isRetryableGoogleCredentialError(e)) throw e
            lastCredError = e
            Log.w(
              "Auth",
              "GetGoogleIdOption failed for $clientId (${e::class.java.simpleName}: ${e.errorMessage ?: e.message}); falling back to GetSignInWithGoogleOption",
              e,
            )
            val signInButtonOption =
              GetSignInWithGoogleOption.Builder(clientId)
                .setNonce(nonce)
                .build()
            val explicitRequest =
              GetCredentialRequest.Builder()
                .addCredentialOption(signInButtonOption)
                .build()
            try {
              result = credentialManager.getCredential(context = activity, request = explicitRequest)
              break
            } catch (e2: GetCredentialException) {
              if (!isRetryableGoogleCredentialError(e2)) throw e2
              lastCredError = e2
              Log.w(
                "Auth",
                "GetSignInWithGoogleOption also failed for $clientId (${e2::class.java.simpleName}: ${e2.errorMessage ?: e2.message})",
                e2,
              )
            }
          }
        }

        val finalResult = result ?: throw (lastCredError ?: NoCredentialException("No credentials available"))
        val credential = finalResult.credential
        if (
          credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
          val googleIdCredential = GoogleIdTokenCredential.createFrom(credential.data)
          val firstName =
            googleIdCredential.givenName?.takeIf { it.isNotBlank() }
              ?: googleIdCredential.displayName
                ?.trim()
                ?.substringBefore(" ")
                ?.takeIf { it.isNotBlank() }
              ?: "Friend"
          val firebaseCredential = GoogleAuthProvider.getCredential(googleIdCredential.idToken, null)
          val firebaseUser =
            FirebaseAuth.getInstance().signInWithCredential(firebaseCredential).awaitResult().user
              ?: error("Firebase authenticated successfully but returned no user profile.")
          saveFirebaseUser(firebaseUser)
        } else {
          val unexpected = "Unsupported credential type returned: ${credential.type}"
          Log.e("Auth", unexpected)
          errorMessage = unexpected
        }
      } catch (e: GoogleIdTokenParsingException) {
        Log.e("Auth", "Google ID token parsing failed: ${e.message}", e)
        errorMessage = "GoogleIdTokenParsingException: ${e.localizedMessage ?: e.message ?: "Unable to parse Google ID token."}"
      } catch (e: GetCredentialException) {
        val exceptionName = e::class.java.simpleName
        val errorDetail =
          e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
            ?: e.message?.takeIf { it.isNotBlank() }
            ?: e.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "No error details returned by Credential Manager"
        val causeDetail =
          e.cause?.let { cause ->
            "${cause::class.java.simpleName}: ${cause.message ?: "unknown cause"}"
          }
        Log.e(
          "Auth",
          "GetCredentialException [$exceptionName] type=${e.type} message=$errorDetail cause=$causeDetail package=${context.packageName} sha1=${packageSha1 ?: "unknown"} serverClientId=$activeClientId",
          e,
        )
        showSha1CopyAction = packageSha1 != null
        errorMessage =
          formatCredentialExceptionMessage(
            exception = e,
            packageName = context.packageName,
            packageSha1 = packageSha1,
            serverClientId = activeClientId,
          )
      } catch (e: Exception) {
        Log.e("Auth", "Google sign-in/Firebase exchange failed: ${e.message}", e)
        errorMessage = "Google sign-in failed: ${e.localizedMessage ?: e.message ?: "Unknown Firebase Authentication error."}"
      } finally {
        isAuthenticating = false
      }
    }
  }

  fun sendPhoneVerificationCode() {
    if (isAuthenticating) return
    val normalizedPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
    if (!normalizedPhone.matches(Regex("^\\+[1-9][0-9]{7,14}$"))) {
      errorMessage = "Enter your phone number with country code, e.g. +919876543210."
      return
    }
    val activity = context.findActivity()
    if (activity == null) {
      errorMessage = "Unable to start phone verification from this screen."
      return
    }
    isAuthenticating = true
    errorMessage = null
    phoneVerificationId = null
    otpCode = ""
    try {
      val auth = FirebaseAuth.getInstance()
      val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
          coroutineScope.launch {
            try {
              val user = auth.signInWithCredential(credential).awaitResult().user
                ?: error("Phone verification succeeded but no Firebase user was returned.")
              saveFirebaseUser(user, normalizedPhone)
            } catch (e: Exception) {
              Log.e("Auth", "Automatic phone verification sign-in failed: ${e.message}", e)
              errorMessage = "Phone sign-in failed: ${e.localizedMessage ?: e.message}"
            } finally {
              isAuthenticating = false
            }
          }
        }

        override fun onVerificationFailed(e: FirebaseException) {
          Log.e("Auth", "Phone verification failed: ${e.message}", e)
          errorMessage = "Phone verification failed: ${e.localizedMessage ?: e.message ?: "Check the number and Firebase Phone provider settings."}"
          isAuthenticating = false
        }

        override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
          phoneVerificationId = verificationId
          isAuthenticating = false
          errorMessage = "Verification code sent. Enter the 6-digit code."
        }
      }
      val options = PhoneAuthOptions.newBuilder(auth)
        .setPhoneNumber(normalizedPhone)
        .setTimeout(60L, TimeUnit.SECONDS)
        .setActivity(activity)
        .setCallbacks(callbacks)
        .build()
      PhoneAuthProvider.verifyPhoneNumber(options)
    } catch (e: Exception) {
      Log.e("Auth", "Unable to start Firebase phone authentication: ${e.message}", e)
      errorMessage = "Phone sign-in is unavailable: ${e.localizedMessage ?: e.message ?: "Firebase is not configured."}"
      isAuthenticating = false
    }
  }

  fun verifyPhoneCode() {
    if (isAuthenticating) return
    val verificationId = phoneVerificationId ?: return
    val code = otpCode.trim()
    if (!code.matches(Regex("^[0-9]{6}$"))) {
      errorMessage = "Enter the 6-digit verification code."
      return
    }
    isAuthenticating = true
    errorMessage = null
    coroutineScope.launch {
      try {
        val credential = PhoneAuthProvider.getCredential(verificationId, code)
        val user = FirebaseAuth.getInstance().signInWithCredential(credential).awaitResult().user
          ?: error("Phone verification succeeded but no Firebase user was returned.")
        saveFirebaseUser(user, phoneNumber.trim())
      } catch (e: Exception) {
        Log.e("Auth", "Phone OTP sign-in failed: ${e.message}", e)
        errorMessage = "Phone verification failed: ${e.localizedMessage ?: e.message ?: "The code may be incorrect or expired."}"
      } finally {
        isAuthenticating = false
      }
    }
  }

  fun handleGuestSignIn() {
    if (isAuthenticating) return
    isAuthenticating = true
    coroutineScope.launch {
      runCatching { FirebaseAuth.getInstance().signOut() }
      val guestProfile = UserProfile(firstName = "Guest", email = null, isGuest = true, uid = "guest")
      sessionStore.saveProfile(guestProfile)
      isAuthenticating = false
      onSignInSuccess(guestProfile)
    }
  }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(tokens.canvasBackground)
        .background(
          Brush.radialGradient(
            colors =
              listOf(
                tokens.accentSilverBlue.copy(alpha = 0.06f),
                Color.Transparent,
              ),
            radius = 900f,
          ),
        )
        .statusBarsPadding()
        .navigationBarsPadding()
        .padding(horizontal = 24.dp),
    contentAlignment = Alignment.Center,
  ) {
    AnimatedVisibility(
      visible = contentVisible,
      enter =
        fadeIn(tween(420, easing = FastOutSlowInEasing)) +
          slideInVertically(
            animationSpec = spring(stiffness = Spring.StiffnessLow),
            initialOffsetY = { 24 },
          ),
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().widthIn(max = 380.dp),
      ) {
        Spacer(modifier = Modifier.weight(1f))

        // Clean geometric monochrome Vesper emblem
        VesperMonochromeEmblem()

        Spacer(modifier = Modifier.height(28.dp))

        Text(
          text = stringResource(R.string.login_title),
          style = MaterialTheme.typography.displaySmall,
          color = tokens.textPrimary,
          modifier = Modifier.testTag("login_title"),
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = stringResource(R.string.login_subtitle),
          style = MaterialTheme.typography.bodyLarge,
          color = tokens.textSecondary,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("login_subtitle"),
        )

        Spacer(modifier = Modifier.weight(1.15f))

        // Inline subtle feedback pill when needed
        AnimatedVisibility(
          visible = errorMessage != null,
          enter = fadeIn(tween(180)),
          exit = fadeOut(tween(150)),
        ) {
          errorMessage?.let { message ->
            Surface(
              color = tokens.elevatedSurface,
              shape = RoundedCornerShape(14.dp),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(bottom = 16.dp)
                  .hairlineBorder(RoundedCornerShape(14.dp), tokens.capsuleBorder)
                  .testTag("login_error_banner"),
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              ) {
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .heightIn(max = 155.dp)
                      .verticalScroll(rememberScrollState()),
                ) {
                  Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                  )
                }
                if (showSha1CopyAction && packageSha1 != null) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                      Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(tokens.userBubble)
                        .hairlineBorder(CircleShape, tokens.capsuleBorder)
                        .clickable(role = Role.Button) {
                          clipboardManager.setText(AnnotatedString(packageSha1))
                          sha1Copied = true
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("copy_sha1_button"),
                  ) {
                    Text(
                      text =
                        if (sha1Copied) stringResource(R.string.login_sha1_copied)
                        else stringResource(R.string.login_copy_sha1),
                      style = MaterialTheme.typography.labelMedium,
                      color = tokens.accentSilverBlue,
                    )
                  }
                }
              }
            }
          }
        }

        // Sleek Pill-Shaped "Continue with Google" Button (#F5F5F7 fill, #0A0A0C text)
        Button(
          onClick = ::handleGoogleSignIn,
          enabled = !isAuthenticating,
          shape = CircleShape,
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = tokens.textPrimary,
              contentColor = tokens.canvasBackground,
              disabledContainerColor = tokens.textPrimary.copy(alpha = 0.72f),
              disabledContentColor = tokens.canvasBackground,
            ),
          elevation = null,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 54.dp)
              .testTag("google_sign_in_button"),
        ) {
          if (isAuthenticating) {
            CircularProgressIndicator(
              color = tokens.canvasBackground,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = stringResource(R.string.login_signing_in),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          } else {
            GoogleGVectorIcon(modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text = stringResource(R.string.login_continue_google),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
          value = phoneNumber,
          onValueChange = { phoneNumber = it; phoneVerificationId = null; otpCode = "" },
          modifier = Modifier.fillMaxWidth().testTag("phone_number_input"),
          enabled = !isAuthenticating,
          singleLine = true,
          label = { Text(stringResource(R.string.login_phone_number)) },
          placeholder = { Text("+919876543210") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          shape = RoundedCornerShape(16.dp),
        )

        if (phoneVerificationId != null) {
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = otpCode,
            onValueChange = { otpCode = it.filter(Char::isDigit).take(6) },
            modifier = Modifier.fillMaxWidth().testTag("phone_otp_input"),
            enabled = !isAuthenticating,
            singleLine = true,
            label = { Text(stringResource(R.string.login_otp_code)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            shape = RoundedCornerShape(16.dp),
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
          onClick = { if (phoneVerificationId == null) sendPhoneVerificationCode() else verifyPhoneCode() },
          enabled = !isAuthenticating && phoneNumber.isNotBlank() && (phoneVerificationId == null || otpCode.length == 6),
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("phone_auth_button"),
          shape = CircleShape,
          colors = ButtonDefaults.buttonColors(
            containerColor = tokens.elevatedSurface,
            contentColor = tokens.textPrimary,
          ),
        ) {
          if (isAuthenticating) {
            CircularProgressIndicator(color = tokens.textPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
          }
          Text(
            text = stringResource(if (phoneVerificationId == null) R.string.login_send_code else R.string.login_verify_code),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        if (phoneVerificationId != null) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.minimumInteractiveComponentSize().clickable(enabled = !isAuthenticating, role = Role.Button) {
              phoneVerificationId = null
              otpCode = ""
              errorMessage = null
            }.padding(horizontal = 16.dp, vertical = 6.dp),
          ) {
            Text("Change phone number", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Secondary subtle text link: "Continue as Guest"
        Box(
          contentAlignment = Alignment.Center,
          modifier =
            Modifier
              .minimumInteractiveComponentSize()
              .clip(CircleShape)
              .clickable(enabled = !isAuthenticating, role = Role.Button) { handleGuestSignIn() }
              .padding(horizontal = 20.dp, vertical = 12.dp)
              .testTag("guest_sign_in_button"),
        ) {
          Text(
            text = stringResource(R.string.login_continue_guest),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.textSecondary,
          )
        }

        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}

@Composable
private fun VesperMonochromeEmblem() {
  val tokens = VesperTokens.colors
  val shape = RoundedCornerShape(22.dp)
  Box(
    contentAlignment = Alignment.Center,
    modifier =
      Modifier
        .size(68.dp)
        .clip(shape)
        .background(tokens.elevatedSurface)
        .hairlineBorder(shape = shape, color = tokens.capsuleBorder),
  ) {
    Canvas(modifier = Modifier.size(30.dp)) {
      val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
      // Outer crisp ring
      drawCircle(
        color = tokens.textPrimary.copy(alpha = 0.22f),
        radius = size.minDimension * 0.45f,
        style = Stroke(width = 1.2.dp.toPx()),
      )
      // Minimalist geometric V-aperture
      val path =
        Path().apply {
          moveTo(size.width * 0.22f, size.height * 0.28f)
          lineTo(size.width * 0.50f, size.height * 0.76f)
          lineTo(size.width * 0.78f, size.height * 0.28f)
        }
      drawPath(path = path, color = tokens.textPrimary, style = stroke)
      // Subtle silver-blue focus node
      drawCircle(
        color = tokens.accentSilverBlue,
        radius = 2.4.dp.toPx(),
        center = Offset(size.width * 0.50f, size.height * 0.28f),
      )
    }
  }
}

@Composable
private fun GoogleGVectorIcon(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val strokeWidth = size.minDimension * 0.20f
    val inset = strokeWidth / 2f
    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
    val topLeft = Offset(inset, inset)
    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Butt)

    // Blue right/bottom-right segment + crossbar
    drawArc(
      color = Color(0xFF4285F4),
      startAngle = -10f,
      sweepAngle = 55f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = stroke,
    )
    // Green bottom segment
    drawArc(
      color = Color(0xFF34A853),
      startAngle = 45f,
      sweepAngle = 95f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = stroke,
    )
    // Yellow left segment
    drawArc(
      color = Color(0xFFFBBC05),
      startAngle = 140f,
      sweepAngle = 80f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = stroke,
    )
    // Red top segment
    drawArc(
      color = Color(0xFFEA4335),
      startAngle = 220f,
      sweepAngle = 100f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = stroke,
    )
    // Horizontal bar of the 'G'
    val centerY = size.height * 0.5f
    drawLine(
      color = Color(0xFF4285F4),
      start = Offset(size.width * 0.50f, centerY),
      end = Offset(size.width * 0.96f, centerY),
      strokeWidth = strokeWidth,
      cap = StrokeCap.Butt,
    )
  }
}

private const val FALLBACK_USER_WEB_CLIENT_ID =
  "276840083192-n4hertreb9tssoaso75iu3d0nhgqlmuq.apps.googleusercontent.com"

private fun String.isValidWebClientId(): Boolean {
  val trimmed = trim()
  return trimmed.isNotBlank() &&
    !trimmed.startsWith("YOUR_", ignoreCase = true) &&
    !trimmed.endsWith("_DEFAULT_VALUE", ignoreCase = true)
}

internal fun resolveCandidateWebClientIds(
  buildConfigWebClientId: String,
  defaultWebClientIdRes: String,
): List<String> =
  listOf(
    // The generated resource belongs to the Firebase project bundled with this APK.
    // Prefer it over a separately configured secret that could belong to another project.
    defaultWebClientIdRes.trim(),
    buildConfigWebClientId.trim(),
    FALLBACK_USER_WEB_CLIENT_ID,
  )
    .filter { it.isValidWebClientId() }
    .distinct()

internal fun resolveGoogleWebClientId(
  buildConfigWebClientId: String,
  defaultWebClientIdRes: String,
): String =
  resolveCandidateWebClientIds(
    buildConfigWebClientId = buildConfigWebClientId,
    defaultWebClientIdRes = defaultWebClientIdRes,
  ).firstOrNull() ?: FALLBACK_USER_WEB_CLIENT_ID

internal fun buildGoogleIdOption(
  serverClientId: String,
  nonce: String,
): GetGoogleIdOption =
  GetGoogleIdOption.Builder()
    .setFilterByAuthorizedAccounts(false)
    .setServerClientId(serverClientId)
    .setAutoSelectEnabled(false)
    .setNonce(nonce)
    .build()

internal fun formatCredentialExceptionMessage(
  exception: GetCredentialException,
  packageName: String,
  packageSha1: String?,
  serverClientId: String,
): String {
  val exceptionName = exception::class.java.simpleName
  val exactDetail =
    exception.errorMessage?.toString()?.takeIf { it.isNotBlank() }
      ?: exception.message?.takeIf { it.isNotBlank() }
      ?: exception.localizedMessage?.takeIf { it.isNotBlank() }
      ?: "No detailed error message returned"
  val causeDetail =
    exception.cause?.let { cause ->
      "${cause::class.java.simpleName}: ${cause.message ?: "unknown cause"}"
    }
  return buildString {
    append("$exceptionName (${exception.type}): $exactDetail")
    if (causeDetail != null) {
      append("\nCause: $causeDetail")
    }
    when (exception) {
      is GetCredentialCancellationException -> {
        append("\nCheck that Web Client ID ($serverClientId) is a Web Application OAuth client (not Android client) and Android OAuth SHA-1 matches $packageName")
        if (packageSha1 != null) append(" ($packageSha1)")
        append(".")
      }
      is NoCredentialException -> {
        append("\nNo eligible Google account found. Verify a Google account is signed in on this device and SHA-1 matches $packageName")
        if (packageSha1 != null) append(" ($packageSha1)")
        append(".")
      }
    }
  }
}

internal fun isRetryableGoogleCredentialError(exception: GetCredentialException): Boolean {
  if (exception is NoCredentialException) return true
  if (exception !is GetCredentialCancellationException) return false
  val combined =
    listOfNotNull(
      exception.errorMessage?.toString(),
      exception.message,
      exception.cause?.message,
    ).joinToString(" ").lowercase()
  return combined.contains("[16]") ||
    combined.contains("reauth failed") ||
    combined.contains("account reauth") ||
    combined.contains("[10]") ||
    combined.contains("developer") ||
    combined.contains("caller not whitelisted") ||
    combined.contains("cannot find") ||
    combined.contains("no credential")
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

private fun generateSecureRandomNonce(byteLength: Int = 32): String {
  val randomBytes = ByteArray(byteLength)
  SecureRandom().nextBytes(randomBytes)
  return Base64.encodeToString(randomBytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
}

private fun extractGoogleSubFromIdToken(idToken: String): String {
  return runCatching {
    val parts = idToken.split('.')
    if (parts.size < 2) return@runCatching ""
    val payloadBytes = Base64.decode(parts[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    val payloadJson = org.json.JSONObject(String(payloadBytes, Charsets.UTF_8))
    payloadJson.optString("sub").trim()
  }.getOrDefault("")
}

@Suppress("DEPRECATION")
private fun getPackageSigningSha1(context: Context): String? {
  return runCatching {
    val pkgInfo =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.GET_SIGNING_CERTIFICATES,
        )
      } else {
        context.packageManager.getPackageInfo(
          context.packageName,
          PackageManager.GET_SIGNATURES,
        )
      }
    val sigBytes =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
      } else {
        pkgInfo.signatures?.firstOrNull()?.toByteArray()
      } ?: return null
    val digest = MessageDigest.getInstance("SHA-1").digest(sigBytes)
    digest.joinToString(":") { byte -> "%02X".format(byte) }
  }.getOrNull()
}

private suspend fun <T> Task<T>.awaitResult(): T =
  suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { value -> if (continuation.isActive) continuation.resume(value) }
      .addOnFailureListener { error -> if (continuation.isActive) continuation.resumeWithException(error) }
  }

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
private fun LoginScreenPreview() {
  VesperTheme {
    LoginScreen(onSignInSuccess = {})
  }
}
