package com.caresync.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.caresync.app.data.AuthRepository
import com.caresync.app.ui.theme.CareSyncTheme

/**
 * Login screen: email + password.
 * The role isn't known at login. CareSyncApp() reads it from Firestore after.
 *
 * @param onLoggedIn called after a successful login
 * @param onGoToSignUp called when the user taps "New here? Create an account"
 */
@Composable
fun LoginScreen(
    onLoggedIn: () -> Unit,
    onGoToSignUp: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
    ) {
        Text("CareSync", style= MaterialTheme.typography.headlineLarge)
        Text("Log in to continue", style=MaterialTheme.typography.bodyMedium)

        OutlinedTextField(
            value = email, onValueChange = { email = it },
            label = { Text("Email", style=MaterialTheme.typography.labelSmall) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            label = { Text("Password", style=MaterialTheme.typography.labelSmall) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style=MaterialTheme.typography.labelSmall) }

        Button(
            onClick = {
                // Quick check before calling Firebase
                if (email.isBlank() || password.isBlank()) {
                    error = "Please enter your email and password."
                } else {
                    error = null
                    loading = true
                    AuthRepository.signIn(email, password) { result ->
                        loading = false
                        if (result == null) onLoggedIn() else error = result
                    }
                }
            },
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text(if (loading) "Logging in..." else "Log In", style= MaterialTheme.typography.bodyMedium)
        }

        TextButton(onClick = onGoToSignUp, modifier = Modifier.fillMaxWidth()) {
            Text("New here? Create an account", style=MaterialTheme.typography.bodyMedium)
        }
    }
}


@Preview(showBackground = true, name="New")
@Composable
fun LoginScreenPreview()
{
    CareSyncTheme() {
        LoginScreen(onLoggedIn = {}, onGoToSignUp = {})
    }
}