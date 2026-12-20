package com.caresync.app.ui.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caresync.app.data.UserRepository
import com.caresync.app.data.UserRole
import com.google.firebase.auth.FirebaseAuth

/**
 * Shown when someone is signed in but has no profile (CARE-95), e.g. sign-up created the login
 * but the app closed before the profile saved. Collects name + role and saves the missing profile.
 *
 * @param onFinished called with the chosen role after the profile saves
 * @param onSignOut called if they'd rather sign out
 */
@Composable
fun FinishProfileScreen(onFinished: (UserRole) -> Unit, onSignOut: () -> Unit) {
    val email = remember { FirebaseAuth.getInstance().currentUser?.email ?: "" }
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf<UserRole?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Finish Setting Up", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Your account was created, but a few details are missing. Add them to continue.",
            style = MaterialTheme.typography.bodyMedium
        )
        if (email.isNotBlank()) {
            Text("Signed in as $email", style = MaterialTheme.typography.bodyMedium)
        }

        OutlinedTextField(
            value = name, onValueChange = { name = it },
            label = { Text("Full name", style = MaterialTheme.typography.labelSmall) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        )

        Text("I am a:", style = MaterialTheme.typography.bodyMedium)
        RoleOption("Patient", role == UserRole.PATIENT) { role = UserRole.PATIENT }
        RoleOption("Caregiver", role == UserRole.CAREGIVER) { role = UserRole.CAREGIVER }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 18.sp) }

        Button(
            onClick = {
                val chosenRole = role
                error = when {
                    name.isBlank() -> "Please enter your name."
                    chosenRole == null -> "Please choose Patient or Caregiver."
                    else -> null
                }
                if (error == null && chosenRole != null) {
                    loading = true
                    // Same save as sign-up, so the profile matches the Security Rules exactly
                    UserRepository.createProfile(name, email, chosenRole) { saveError ->
                        loading = false
                        if (saveError == null) onFinished(chosenRole) else error = saveError
                    }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text(if (loading) "Saving..." else "Continue", style = MaterialTheme.typography.bodyMedium)
        }

        TextButton(onClick = onSignOut, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
            Text("Sign out", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Shown when we couldn't check for a profile (offline or an error), so we never send someone
 * who's just offline to the setup screen by mistake (CARE-95).
 */
@Composable
fun ProfileLoadErrorScreen(onRetry: () -> Unit, onSignOut: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Couldn't Load Your Account", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "Check your internet connection and try again.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Try Again", fontSize = 20.sp)
        }
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Sign Out", fontSize = 20.sp)
        }
    }
}