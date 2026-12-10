package com.caresync.app.ui.caregiver

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Caregiver enters the 6-digit code from the patient's app (CARE-32).
 * UI only for now: the actual linking gets connected after the CARE-75 security rules are done.
 */
@Composable
fun EnterCodeScreen(onBack: () -> Unit) {
    var code by remember { mutableStateOf("") }            // what the caregiver has typed
    var message by remember { mutableStateOf<String?>(null) } // error or status shown under the box

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Link to a Patient", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Enter the 6-digit code from the patient's CareSync app.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )

        OutlinedTextField(
            value = code,
            // keep only numbers, max 6, and clear old messages when they type
            onValueChange = { input ->
                code = input.filter { it.isDigit() }.take(6)
                message = null
            },
            label = { Text("Link code") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium.copy(
                textAlign = TextAlign.Center,
                letterSpacing = 8.sp                    // spreads the digits out so they're easy to read
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), // number pad
            modifier = Modifier.fillMaxWidth()
        )

        message?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyLarge)
        }

        Button(
            onClick = {
                message = if (code.length != 6) {
                    "The code has 6 numbers."
                } else {
                    "Linking isn't connected yet (coming in CARE-75)."
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Link", style = MaterialTheme.typography.bodyLarge)
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Back", style = MaterialTheme.typography.bodyLarge)
        }
    }
}
