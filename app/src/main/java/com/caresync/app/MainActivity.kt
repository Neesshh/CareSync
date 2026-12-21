package com.caresync.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.caresync.app.data.AuthRepository
import com.caresync.app.data.OfflineSyncRepository
import com.caresync.app.data.ProfileCheck
import com.caresync.app.data.SignOutManager
import com.caresync.app.data.UserRepository
import com.caresync.app.data.UserRole
import com.caresync.app.data.model.Name
import com.caresync.app.services.AlarmNotificationHelper
import com.caresync.app.ui.auth.FinishProfileScreen
import com.caresync.app.ui.auth.LoginScreen
import com.caresync.app.ui.auth.ProfileLoadErrorScreen
import com.caresync.app.ui.auth.SignUpScreen
import com.caresync.app.ui.caregiver.CaregiverView
import com.caresync.app.ui.caregiver.EnterCodeScreen
import com.caresync.app.ui.home.NotificationPermissionPrompt
import com.caresync.app.ui.home.PlaceholderHome
import com.caresync.app.ui.patient.CaregiverRequestsScreen
import com.caresync.app.ui.patient.LinkCaregiverScreen
import com.caresync.app.ui.patient.ReminderAlertData
import com.caresync.app.ui.patient.ReminderAlertScreen
import com.caresync.app.ui.theme.CareSyncTheme
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch


/** App entry point. Sets the theme and shows CareSyncApp(), which handles which screen is visible. */
class MainActivity : ComponentActivity() {
    // CARE-83: holds deep-linked reminder alert payload across cold and warm starts
    private var pendingReminder by mutableStateOf<ReminderAlertData?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        pendingReminder = extractReminderAlert(intent)

        setContent {
            CareSyncTheme {
                // innerPadding keeps content away from the status bar and navigation bar
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Box(modifier = Modifier.padding(innerPadding)) {
                        NotificationPermissionPrompt()
                        CareSyncApp(
                            pendingReminder = pendingReminder,
                            onReminderHandled = {
                                pendingReminder = null
                                clearReminderExtras(intent)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractReminderAlert(intent)?.let { alertData ->
            pendingReminder = alertData
        }
    }

    private fun extractReminderAlert(launchIntent: Intent?): ReminderAlertData? {
        if (launchIntent == null) return null
        val isReminderLaunch = launchIntent.getBooleanExtra(
            AlarmNotificationHelper.EXTRA_OPEN_REMINDER_ALERT,
            false
        ) || launchIntent.action == AlarmNotificationHelper.ACTION_OPEN_REMINDER_ALERT
        if (!isReminderLaunch) return null

        val scheduleId = launchIntent.getStringExtra(AlarmNotificationHelper.EXTRA_SCHEDULE_ID)
            ?: return null
        val medicationName = launchIntent.getStringExtra(AlarmNotificationHelper.EXTRA_MEDICATION_NAME)
            ?: "Medication"
        val dosageText = launchIntent.getStringExtra(AlarmNotificationHelper.EXTRA_DOSAGE_TEXT)
            ?: "Take as directed"
        val scheduledTimeMillis = launchIntent.getLongExtra(
            AlarmNotificationHelper.EXTRA_SCHEDULED_TIME_MILLIS,
            System.currentTimeMillis()
        )

        return ReminderAlertData(
            scheduleId = scheduleId,
            medicationName = medicationName,
            dosageText = dosageText,
            scheduledTimeMillis = scheduledTimeMillis
        )
    }

    private fun clearReminderExtras(launchIntent: Intent?) {
        if (launchIntent == null) return
        launchIntent.action = null
        launchIntent.removeExtra(AlarmNotificationHelper.EXTRA_OPEN_REMINDER_ALERT)
        launchIntent.removeExtra(AlarmNotificationHelper.EXTRA_SCHEDULE_ID)
        launchIntent.removeExtra(AlarmNotificationHelper.EXTRA_MEDICATION_NAME)
        launchIntent.removeExtra(AlarmNotificationHelper.EXTRA_DOSAGE_TEXT)
        launchIntent.removeExtra(AlarmNotificationHelper.EXTRA_SCHEDULED_TIME_MILLIS)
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
fun CareSyncApp(
    pendingReminder: ReminderAlertData? = null,
    onReminderHandled: () -> Unit = {}
) {
    // Start on Home if already logged in, otherwise Login
    var screen by remember {
        mutableStateOf(
            when {
                pendingReminder != null -> "reminderAlert"
                AuthRepository.isSignedIn() -> "home"
                else -> "login"
            }
        )
    }
    var role by remember { mutableStateOf<UserRole?>(null) }          // null = don't know yet
    var roleChecked by remember { mutableStateOf(false) }             // true once we've asked Firestore
    //TODO: figure out if this is the best place to store the selected user

    var name by remember { mutableStateOf<Name?>(null) }

    val context = LocalContext.current
    val scope =
        rememberCoroutineScope()   // lets us run the sign-out cleanup without freezing the screen

    // CARE-83: handle warm-start notification taps delivered through onNewIntent()
    LaunchedEffect(pendingReminder) {
        if (pendingReminder != null) {
            screen = "reminderAlert"
        }
    }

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
                // CARE-100: Catch-up sync for any leftover PENDING_SYNC rows on startup or sign-in
                OfflineSyncRepository.getInstance(context).enqueuePendingSyncIfNeeded()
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
                UserRepository.getName { savedName ->
                    name = savedName
                }
            }

            when(role) {
                UserRole.CAREGIVER -> {
                    val user = FirebaseAuth.getInstance().currentUser?.uid
                    if(user != null) CaregiverView(user, onSignOut = signOut)
                }

                UserRole.PATIENT -> {
                    PlaceholderHome(
                        name = name ?: Name(),
                        title = when {
                            role == UserRole.PATIENT -> "Patient Home"
                            role == UserRole.CAREGIVER -> "Caregiver Dashboard"
                            !roleChecked -> "Loading..."
                            else -> "Home (no profile found)"
                        },
                        onSignOut = signOut,
                        // CARE-31: only patients get the "Link a Caregiver" button
                        onLinkCaregiver = if (role == UserRole.PATIENT) {
                            { screen = "linkCode" }
                        } else null,
                        // CARE-32: only caregivers get the "Enter Link Code" button
                        onEnterCode = if (role == UserRole.CAREGIVER) {
                            { screen = "enterCode" }
                        } else null,
                        // CARE-97: only patients get the "Caregiver Requests" button
                        onViewRequests = if (role == UserRole.PATIENT) {
                            { screen = "caregiverRequests" }
                        } else null
                    )
                }

                null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                        )
                    }

                }
            }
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

        // CARE-83: patient confirms or skips a medication dose from a tapped reminder notification
        "reminderAlert" -> {
            val alertData = pendingReminder
            if (alertData != null) {
                ReminderAlertScreen(
                    alertData = alertData,
                    onDismiss = {
                        onReminderHandled()
                        screen = if (AuthRepository.isSignedIn()) "home" else "login"
                    }
                )
            } else {
                LaunchedEffect(Unit) {
                    screen = if (AuthRepository.isSignedIn()) "home" else "login"
                }
            }
        }
    }
}
