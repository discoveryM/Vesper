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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.text.KeyboardOptions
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
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.SecureRandom
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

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
    runCatching {
      CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
    }
    runCatching { FirebaseAuth.getInstance().signOut() }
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
  var verificationCode by remember { mutableStateOf("") }
  var verificationId by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) { contentVisible = true }

  fun finishPhoneSignIn(user: FirebaseUser, verifiedPhone: String) {
    val profile = UserProfile(
      firstName = "User ••" + verifiedPhone.takeLast(4),
      email = user.email,
      isGuest = false,
      uid = user.uid,
      phoneNumber = user.phoneNumber ?: verifiedPhone,
    )
    coroutineScope.launch {
      sessionStore.saveProfile(profile)
      isAuthenticating = false
      onSignInSuccess(profile)
    }
  }

  fun sendPhoneVerificationCode() {
    if (isAuthenticating) return
    val normalizedPhone = phoneNumber.trim()
    if (!Regex("^\\+[1-9][0-9]{7,14}$").matches(normalizedPhone)) {
      errorMessage = "Enter your phone number with country code, for example +919876543210."
      return
    }
    val activity = context.findActivity()
    if (activity == null) {
      errorMessage = "Unable to start phone verification from this screen."
      return
    }
    errorMessage = null
    isAuthenticating = true
    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
      override fun onVerificationCompleted(credential: com.google.firebase.auth.PhoneAuthCredential) {
        FirebaseAuth.getInstance().signInWithCredential(credential).addOnCompleteListener { task ->
          val user = task.result?.user
          if (task.isSuccessful && user != null) finishPhoneSignIn(user, normalizedPhone)
          else {
            isAuthenticating = false
            errorMessage = task.exception?.localizedMessage ?: "Phone verification failed."
          }
        }
      }

      override fun onVerificationFailed(exception: Exception) {
        isAuthenticating = false
        errorMessage = exception.localizedMessage ?: "Could not send the verification code."
      }

      override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
        verificationId = id
        isAuthenticating = false
        errorMessage = "Verification code sent. Enter the SMS code below."
      }
    }
    val options = PhoneAuthOptions.newBuilder(FirebaseAuth.getInstance())
      .setPhoneNumber(normalizedPhone)
      .setTimeout(60L, TimeUnit.SECONDS)
      .setActivity(activity)
      .setCallbacks(callbacks)
      .build()
    PhoneAuthProvider.verifyPhoneNumber(options)
  }

  fun verifyPhoneVerificationCode() {
    if (isAuthenticating) return
    val id = verificationId
    val code = verificationCode.trim()
    if (id.isNullOrBlank() || code.length != 6 || !code.all(Char::isDigit)) {
      errorMessage = "Enter the 6-digit code sent to your phone."
      return
    }
    isAuthenticating = true
    errorMessage = null
    val credential = PhoneAuthProvider.getCredential(id, code)
    FirebaseAuth.getInstance().signInWithCredential(credential).addOnCompleteListener { task ->
      val user = task.result?.user
      if (task.isSuccessful && user != null) finishPhoneSignIn(user, phoneNumber.trim())
      else {
        isAuthenticating = false
        errorMessage = task.exception?.localizedMessage ?: "The verification code was not accepted."
      }
    }
  }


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
          } catch (e: NoCredentialException) {
            lastCredError = e
            Log.w(
              "Auth",
              "GetGoogleIdOption threw NoCredentialException for $clientId; falling back to GetSignInWithGoogleOption",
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
            } catch (e2: NoCredentialException) {
              lastCredError = e2
              Log.w(
                "Auth",
                "GetSignInWithGoogleOption also threw NoCredentialException for $clientId",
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
          val resolvedUid =
            extractGoogleSubFromIdToken(googleIdCredential.idToken)
              .ifBlank { googleIdCredential.id.trim().lowercase() }

          val profile =
            UserProfile(
              firstName = firstName,
              email = googleIdCredential.id,
              profilePictureUri = googleIdCredential.profilePictureUri?.toString(),
              isGuest = false,
              uid = resolvedUid,
            )
          sessionStore.saveProfile(profile)
          onSignInSuccess(profile)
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
      } finally {
        isAuthenticating = false
      }
    }
  }

  fun handleGuestSignIn() {
    if (isAuthenticating) return
    isAuthenticating = true
    coroutineScope.launch {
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
                Text(
                  text = message,
                  style = MaterialTheme.typography.bodySmall,
                  color = tokens.textSecondary,
                  textAlign = TextAlign.Center,
                )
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


        Spacer(modifier = Modifier.height(18.dp))

        OutlinedTextField(
          value = phoneNumber,
          onValueChange = { phoneNumber = it },
          enabled = !isAuthenticating && verificationId == null,
          singleLine = true,
          label = { Text("Phone number") },
          placeholder = { Text("+91 9876543210") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          modifier = Modifier.fillMaxWidth().testTag("phone_number_field"),
        )

        if (verificationId != null) {
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedTextField(
            value = verificationCode,
            onValueChange = { verificationCode = it.filter(Char::isDigit).take(6) },
            enabled = !isAuthenticating,
            singleLine = true,
            label = { Text("6-digit verification code") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("phone_otp_field"),
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
          onClick = { if (verificationId == null) sendPhoneVerificationCode() else verifyPhoneVerificationCode() },
          enabled = !isAuthenticating,
          shape = CircleShape,
          contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
          colors = ButtonDefaults.buttonColors(containerColor = tokens.elevatedSurface, contentColor = tokens.textPrimary),
          modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("phone_sign_in_button"),
        ) {
          if (isAuthenticating) {
            CircularProgressIndicator(color = tokens.textPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
          }
          Text(if (verificationId == null) "Continue with phone" else "Verify code", style = MaterialTheme.typography.labelLarge)
        }

        if (verificationId != null) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.minimumInteractiveComponentSize().clip(CircleShape)
              .clickable(enabled = !isAuthenticating, role = Role.Button) {
                verificationId = null
                verificationCode = ""
                errorMessage = null
              }.padding(horizontal = 16.dp, vertical = 8.dp),
          ) {
            Text("Change phone number", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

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
    buildConfigWebClientId.trim(),
    FALLBACK_USER_WEB_CLIENT_ID,
    defaultWebClientIdRes.trim(),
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

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0C)
@Composable
private fun LoginScreenPreview() {
  VesperTheme {
    LoginScreen(onSignInSuccess = {})
  }
}
