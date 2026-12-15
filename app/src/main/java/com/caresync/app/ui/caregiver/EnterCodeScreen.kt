package com.caresync.app.ui.caregiver

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caresync.app.data.LinkCodeRepository

/**
 * Caregiver screen for entering a patient's 6-digit link code (CARE-32).
 * A valid code sends a link request that the patient must approve.
 * Scrolls and moves above the keyboard so buttons stay reachable on small screens / large fonts.
 *
 * @param onBack called when the user taps Back / Done
 */
@SuppressLint("UnusedBoxWithConstraintsScope") // false alarm: maxHeight IS used (screenHeight)
@Composable
fun EnterCodeScreen(onBack: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }      // true after a successful request

    // imePadding = push content above the keyboard. BoxWithConstraints gives us the screen height
    // (maxHeight) so the Column can still center itself while being scrollable.
    BoxWithConstraints(modifier = Modifier.fillMaxSize().imePadding()) {
        val screenHeight = maxHeight            // ← NEW: grab the height here so it's clearly used
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screenHeight)   // ← CHANGED: maxHeight → screenHeight
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Link to a Patient", style = MaterialTheme.typography.headlineMedium)

            if (!sent) {
                Text(
                    "Enter the 6-digit code from the patient's CareSync app.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = { typed ->
                        code = typed.filter { it.isDigit() }.take(6)   // digits only, max 6
                        message = null                                  // clear old errors while typing
                    },
                    label = { Text("Link code") },
                    singleLine = true,
                    enabled = !loading,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 8.sp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (loading) {
                    CircularProgressIndicator()
                } else {
                    Button(
                        onClick = {
                            if (code.length != 6) {
                                message = "The code has 6 numbers."
                                isError = true
                            } else {
                                loading = true
                                message = null
                                LinkCodeRepository.redeemLinkCode(code) { ok, msg ->
                                    loading = false
                                    message = msg
                                    isError = !ok
                                    sent = ok
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(56.dp)
                    ) {
                        Text("Link", fontSize = 20.sp)
                    }
                }
            }

            // Success (normal color) or error (red) message
            message?.let {
                Text(
                    it,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    fontSize = 20.sp,
                    textAlign = TextAlign.Center
                )
            }

            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(if (sent) "Done" else "Back", fontSize = 20.sp)
            }
        }
    }
}