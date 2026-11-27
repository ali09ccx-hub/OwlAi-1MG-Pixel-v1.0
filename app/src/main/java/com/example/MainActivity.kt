package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.firebase.attemptAutoSignIn
import com.example.firebase.configureAppCheck
import com.example.firebase.isGoogleSignInConfigured
import com.example.localization.StudioPreferences
import com.example.localization.StudioStrings
import com.example.localization.UserPreferencesRepository
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.OwlAiTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels
        configureAppCheck(this, intent)

        // STEP 2: Enable Edge-to-Edge display
        enableEdgeToEdge()

        setContent {
            OwlAiTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(context) { UserPreferencesRepository(context) }
    val prefs by prefsRepo.preferences.collectAsStateWithLifecycle(initialValue = StudioPreferences())

    val strings = remember(prefs.languageCode) {
        StudioStrings.resolve(prefs.languageCode)
    }
    val layoutDirection = if (strings.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val googleSignInReady = remember(context) { isGoogleSignInConfigured(context) }
    var currentUser by remember {
        mutableStateOf(if (googleSignInReady) runCatching { Firebase.auth.currentUser }.getOrNull() else null)
    }

    DisposableEffect(googleSignInReady) {
        if (!googleSignInReady) return@DisposableEffect onDispose {}
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(googleSignInReady) {
        if (googleSignInReady && currentUser == null) {
            val cm = CredentialManager.create(context)
            attemptAutoSignIn(
                context = context,
                credentialManager = cm,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        if (!googleSignInReady) {
            StudioScreen(
                currentUserId = "local_device_user",
                strings = strings,
                isLocalOnlyMode = true,
                onLanguageSelected = { code ->
                    scope.launch { prefsRepo.setLanguage(code) }
                }
            )
        } else {
            val user = currentUser
            if (user == null) {
                AuthScreen(
                    strings = strings,
                    selectedLanguageCode = prefs.languageCode,
                    onLanguageSelected = { code ->
                        scope.launch { prefsRepo.setLanguage(code) }
                    },
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                )
            } else {
                key(user.uid) {
                    StudioScreen(
                        currentUserId = user.uid,
                        strings = strings,
                        isLocalOnlyMode = false,
                        onLanguageSelected = { code ->
                            scope.launch { prefsRepo.setLanguage(code) }
                        }
                    )
                }
            }
        }
    }
}
