package com.caresync.app.ui.patient

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caresync.app.data.LinkCode
import com.caresync.app.data.LinkCodeRepository
import kotlinx.coroutines.delay

/**
 * Patient screen that shows a one-time 6-digit code to share with a caregiver (CARE-31).
 * A new code is made when the screen opens. It counts down from 15 minutes, and once it
 * expires, a "Get a new code" button appears.
 *
 * @param onBack called when the user taps Back
 */
@Composable
fun LinkCaregiverScreen(onBack: () -> Unit) {
    var linkCode by remember { mutableStateOf<LinkCode?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableStateOf(0L) }

    // Asks the repository for a new code and updates the screen with the result
    fun newCode() {
        loading = true
        error = null
        LinkCodeRepository.createLinkCode { code, err ->
            loading = false
            linkCode = code
            error = err
            if (code != null) secondsLeft = 15 * 60L
        }
    }

    // Make the first code as soon as the screen opens
    LaunchedEffect(Unit) { newCode() }

    // Countdown: restarts every time a new code arrives, updates once per second
    LaunchedEffect(linkCode) {
        val expires = linkCode?.expiresAtMillis ?: return@LaunchedEffect
        while (true) {
            secondsLeft = ((expires - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
            if (secondsLeft == 0L) break
            delay(1000)
        }
    }

    val expired = linkCode != null && secondsLeft == 0L

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Link a Caregiver", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Share this code with your caregiver by phone or text. It works once.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )

        when {
            loading -> CircularProgressIndicator()

            error != null -> {
                Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 20.sp, textAlign = TextAlign.Center)
                Button(onClick = { newCode() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Try Again", fontSize = 20.sp)
                }
            }

            linkCode != null -> {
                // "482913" → "482 913" so it's easier to read aloud
                Text(
                    linkCode!!.code.chunked(3).joinToString(" "),
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                    color = if (expired) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onBackground
                )

                if (!expired) {
                    Text(
                        "Expires in %d:%02d".format(secondsLeft / 60, secondsLeft % 60),
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Text("This code has expired.", color = MaterialTheme.colorScheme.error, fontSize = 20.sp)
                    Button(onClick = { newCode() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                        Text("Get a New Code", fontSize = 20.sp)
                    }
                }
            }
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Back", fontSize = 20.sp)
        }
    }
}
