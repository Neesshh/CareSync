package com.caresync.app

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.caresync.app.data.SignOutManager
import kotlinx.coroutines.launch
import com.caresync.app.ui.patient.CaregiverRequestsScreen
import com.caresync.app.ui.caregiver.EnterCodeScreen
import com.caresync.app.ui.home.NotificationPermissionPrompt
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.caresync.app.data.AuthRepository
import com.caresync.app.data.ProfileCheck
import com.caresync.app.data.UserRepository
import com.caresync.app.data.UserRole
import com.caresync.app.data.model.Name
import com.caresync.app.ui.auth.FinishProfileScreen
import com.caresync.app.ui.auth.LoginScreen
import com.caresync.app.ui.auth.ProfileLoadErrorScreen
import com.caresync.app.ui.auth.SignUpScreen
import com.caresync.app.ui.home.PlaceholderHome
import com.caresync.app.ui.patient.LinkCaregiverScreen
import com.caresync.app.ui.theme.CareSyncTheme

/** App entry point. Sets the theme and shows CareSyncApp(), which handles which screen is visible. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CareSyncTheme {
                // innerPadding keeps content away from the status bar and navigation bar
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        NotificationPermissionPrompt()
                        CareSyncApp()
                    }
                }
            }
        }
    }
}

/**
 * App navigation. `screen` holds the name of the current screen; changing it switches screens.
 *
 * To add a screen:
 * 1. Create a @Composable in your own package with callbacks for navigation (onBack, onSaved, etc.)
 * 2. Add a line to the `when (screen)` block below: "yourScreen" -> YourScreen(onBack = { screen = "home" })
 * 3. Navigate to it from another screen by setting screen = "yourScreen"
 * Only ADD lines here; don't reformat others' code (avoids merge conflicts).
 */
@Composable
fun CareSyncApp() {
    // Start on Home if already logged in, otherwise Login
    var screen by remember { mutableStateOf(if (AuthRepository.isSignedIn()) "home" else "login") }
    var role by remember { mutableStateOf<UserRole?>(null) }          // null = don't know yet
    var roleChecked by remember { mutableStateOf(false) }             // true once we've asked Firestore
    var name by remember { mutableStateOf<Name?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()   // lets us run the sign-out cleanup without freezing the screen

    // CARE-91: wipe this phone's CareSync data, then sign out.
    // CARE-95: one shared version so every screen with a Sign Out button does the same cleanup.
    val signOut: () -> Unit = {
        scope.launch {
            SignOutManager.signOut(context)
            name = null
            role = null
            roleChecked = false
            screen = "login"
        }
    }

    when (screen) {
        "login" -> LoginScreen(
            onLoggedIn = { screen = "home" },
            onGoToSignUp = { screen = "signup" }
        )

        "signup" -> SignUpScreen(
            onSignedUp = { chosenRole -> role = chosenRole; screen = "home" },
            onGoToLogin = { screen = "login" }
        )

        "home" -> {
            // Runs when Home appears. If we don't know the role yet (user just logged in,
            // or reopened the app), check their profile. roleChecked lets us show "Loading..."
            // instead of the wrong screen while we wait.
            LaunchedEffect(Unit) {
                if (role == null) {
                    // CARE-95: tells "no profile" apart from "couldn't check" (offline)
                    UserRepository.checkProfile { result ->
                        when (result) {
                            is ProfileCheck.Found -> role = result.role
                            ProfileCheck.Missing -> screen = "finishProfile"
                            ProfileCheck.Failed -> screen = "profileError"
                        }
                        roleChecked = true
                    }
                } else {
                    roleChecked = true
                }
                UserRepository.getName{ savedName ->
                    name = savedName
                }
            }
            PlaceholderHome(
                name =  name ?: Name(),
                title = when {
                    role == UserRole.PATIENT -> "Patient Home"
                    role == UserRole.CAREGIVER -> "Caregiver Dashboard"
                    !roleChecked -> "Loading..."
                    else -> "Home (no profile found)"
                },
                onSignOut = signOut,
                // CARE-31: only patients get the "Link a Caregiver" button
                onLinkCaregiver = if (role == UserRole.PATIENT) { { screen = "linkCode" } } else null,
                // CARE-32: only caregivers get the "Enter Link Code" button
                onEnterCode = if (role == UserRole.CAREGIVER) { { screen = "enterCode" } } else null,
                // CARE-97: only patients get the "Caregiver Requests" button
                onViewRequests = if (role == UserRole.PATIENT) { { screen = "caregiverRequests" } } else null
            )
        }

        // CARE-31: patient shares a one-time code with their caregiver
        "linkCode" -> LinkCaregiverScreen(onBack = { screen = "home" })

        // CARE-32: caregiver types the patient's code to link
        "enterCode" -> EnterCodeScreen(onBack = { screen = "home" })

        // CARE-97: patient approves or declines caregiver requests
        "caregiverRequests" -> CaregiverRequestsScreen(onBack = { screen = "home" })

        // CARE-95: signed in but no profile → collect name + role, then go home
        "finishProfile" -> FinishProfileScreen(
            onFinished = { chosenRole -> role = chosenRole; screen = "home" },
            onSignOut = signOut
        )

        // CARE-95: couldn't check the profile (offline / error) → retry instead of guessing
        "profileError" -> ProfileLoadErrorScreen(
            onRetry = { roleChecked = false; screen = "home" },
            onSignOut = signOut
        )
    }
}