package com.caresync.app.ui.patient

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
import com.caresync.app.data.CareLinkRepository
import com.caresync.app.data.LinkRequest
import com.caresync.app.data.model.Name

/**
 * Patient screen listing caregiver link requests to approve or decline (CARE-97).
 * Approving asks for confirmation first, since it shares the patient's medication info.
 *
 * @param onBack called when the user taps Back
 */
@Composable
fun CaregiverRequestsScreen(onBack: () -> Unit) {
    var requests by remember { mutableStateOf<List<LinkRequest>?>(null) }  // null = still loading
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }              // request being saved
    var confirmApprove by remember { mutableStateOf<LinkRequest?>(null) } // shows the "are you sure?" box

    fun load() {
        error = null
        requests = null
        CareLinkRepository.getPendingRequests { list, err ->
            requests = list ?: emptyList()
            error = err
        }
    }

    // Removes an answered request from the list so it disappears from the screen
    fun removeFromList(req: LinkRequest) {
        requests = requests?.filter { it.linkId != req.linkId }
    }

    LaunchedEffect(Unit) { load() }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Caregiver Requests", style = MaterialTheme.typography.headlineMedium)

        when {
            error != null -> {
                Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 20.sp, textAlign = TextAlign.Center)
                Button(onClick = { load() }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Try Again", fontSize = 20.sp)
                }
            }

            requests == null -> CircularProgressIndicator()

            requests!!.isEmpty() -> Text(
                "No requests right now.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )

            else -> requests!!.forEach { req ->
                RequestCard(
                    request = req,
                    busy = busyId == req.linkId,
                    onApprove = { confirmApprove = req },   // ask first, approve in the dialog
                    onDecline = {
                        busyId = req.linkId
                        CareLinkRepository.decline(req.linkId) { ok ->
                            busyId = null
                            if (ok) {
                                message = "You declined ${fullName(req.caregiverName)}'s request."
                                removeFromList(req)
                            } else {
                                message = "Couldn't decline. Please try again."
                            }
                        }
                    }
                )
            }
        }

        message?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 20.sp, textAlign = TextAlign.Center)
        }

        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Back", fontSize = 20.sp)
        }
    }

    // "Are you sure?" box before sharing medication info
    confirmApprove?.let { req ->
        AlertDialog(
            onDismissRequest = { confirmApprove = null },
            title = { Text("Approve ${fullName(req.caregiverName)}?") },
            text = { Text("They will be able to see your medications and reminders. You can remove them later.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmApprove = null
                    busyId = req.linkId
                    CareLinkRepository.approve(req.linkId) { ok ->
                        busyId = null
                        if (ok) {
                            message = "${fullName(req.caregiverName)} is now your caregiver."
                            removeFromList(req)
                        } else {
                            message = "Couldn't approve. Please try again."
                        }
                    }
                }) { Text("Approve", fontSize = 18.sp) }
            },
            dismissButton = {
                TextButton(onClick = { confirmApprove = null }) { Text("Cancel", fontSize = 18.sp) }
            }
        )
    }
}

/** One request: who it's from, plus Approve / Decline buttons. */
@Composable
private fun RequestCard(request: LinkRequest, busy: Boolean, onApprove: () -> Unit, onDecline: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(fullName(request.caregiverName), style = MaterialTheme.typography.titleLarge)
            Text(request.caregiverEmail, style = MaterialTheme.typography.bodyMedium)  // helps the patient confirm who it is
            Text("Wants to be your caregiver.", style = MaterialTheme.typography.bodyLarge)

            if (busy) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            } else {
                Button(onClick = onApprove, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Approve", fontSize = 20.sp)
                }
                OutlinedButton(onClick = onDecline, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Decline", fontSize = 20.sp)
                }
            }
        }
    }
}

/**
 * Button for Patient Home (CARE-97). Loads how many requests are waiting and shows the count,
 * e.g. "Caregiver Requests (1 new)". Self-contained so it can move to the real Patient Home later.
 */
@Composable
fun CaregiverRequestsButton(onClick: () -> Unit) {
    var count by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        CareLinkRepository.getPendingRequests { list, _ -> count = list?.size ?: 0 }
    }
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().height(56.dp)) {
        Text(if (count > 0) "Caregiver Requests ($count new)" else "Caregiver Requests", fontSize = 20.sp)
    }
}

/** {first: "John", middle: "Test", last: "Doe"} → "John Doe" */
private fun fullName(name: Name): String =
    listOf(name.first, name.last)
        .filter { !it.isNullOrBlank() }
        .joinToString(" ")
        .ifBlank { "A caregiver" }