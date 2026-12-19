package com.caresync.app.ui.patient

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caresync.app.data.OfflineSyncRepository
import com.caresync.app.data.local.CareSyncDatabase
import com.caresync.app.data.model.DoseLog
import com.caresync.app.services.AlarmNotificationHelper
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.widget.Toast
import com.caresync.app.services.AlarmItem
import com.caresync.app.services.AlarmScheduler
import com.caresync.app.services.AlarmSnoozeHelper
import com.caresync.app.services.AlarmStorage

private const val TAG = "ReminderAlertScreen"
private const val STATUS_PATIENT_REPORTED = "patient_reported"
private const val STATUS_SKIPPED = "skipped"

// Payload extracted from a medication reminder notification intent (CARE-83).
data class ReminderAlertData(
    val scheduleId: String,
    val medicationName: String,
    val dosageText: String,
    val scheduledTimeMillis: Long
)

private sealed class DoseSaveOutcome {
    data class Saved(val logId: String) : DoseSaveOutcome()
    data object WrongAccount : DoseSaveOutcome()
}
/**
 * High contrast, senior friendly medication reminder alert screen (CARE-83).
 * Lets a patient confirm they took or skipped a scheduled dose and records a DoseLog entry.
 */
@Composable
fun ReminderAlertScreen(
    alertData: ReminderAlertData,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var offlineNotice by remember { mutableStateOf<String?>(null) }

    val formattedTime = remember(alertData.scheduledTimeMillis) {
        formatScheduledTime(alertData.scheduledTimeMillis)
    }

    fun submitResponse(status: String) {
        if (isSaving) return

        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser == null) {
            Log.w(TAG, "Cannot record dose for scheduleId=${alertData.scheduleId}: user not signed in.")
            errorMessage = "You must be signed in to record a dose. Please sign in and try again."
            return
        }

        isSaving = true
        errorMessage = null
        offlineNotice = null

        scope.launch {
            val appContext = context.applicationContext
            val online = isNetworkAvailable(appContext)
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val database = CareSyncDatabase.getInstance(appContext)
                    val scheduleEntity = database.scheduleDao().getById(alertData.scheduleId)

                    // Guard against logging a stale reminder under a different signed-in account
                    if (scheduleEntity == null || scheduleEntity.patientId != currentUser.uid) {
                        Log.w(
                            TAG,
                            "Skipping DoseLog save for scheduleId=${alertData.scheduleId}: " +
                                    "schedule not found or belongs to another user."
                        )
                        AlarmNotificationHelper.cancelReminderNotification(
                            context = appContext,
                            scheduleId = alertData.scheduleId
                        )
                        return@withContext DoseSaveOutcome.WrongAccount
                    }

                    val doseLog = DoseLog(
                        logId = buildDoseLogId(alertData.scheduleId, alertData.scheduledTimeMillis),
                        patientId = currentUser.uid,
                        medicationId = scheduleEntity.medicationId,
                        scheduleId = alertData.scheduleId,
                        scheduledAt = Timestamp(Date(alertData.scheduledTimeMillis)),
                        status = status,
                        reportedAt = Timestamp.now(),
                        undoneAt = null,
                        doseAmount = scheduleEntity.doseAmount,
                        doseUnit = scheduleEntity.doseUnit,
                        recordedOffline = !online,
                        missedAlertSent = false
                    )

                    OfflineSyncRepository.getInstance(appContext).recordDoseOfflineFirst(
                        doseLog = doseLog,
                        isOnline = online
                    )

                    AlarmNotificationHelper.cancelReminderNotification(
                        context = appContext,
                        scheduleId = alertData.scheduleId
                    )

                    DoseSaveOutcome.Saved(doseLog.logId)
                }
            }

            isSaving = false

            result.onSuccess { outcome ->
                when (outcome) {
                    DoseSaveOutcome.WrongAccount -> {
                        errorMessage =
                            "This reminder does not belong to the currently signed-in account."
                    }
                    is DoseSaveOutcome.Saved -> {
                        Log.i(
                            TAG,
                            "Recorded DoseLog logId=${outcome.logId}, status=$status, " +
                                    "online=$online, scheduleId=${alertData.scheduleId}"
                        )
                        if (online) {
                            onDismiss()
                        } else {
                            offlineNotice =
                                "You appear to be offline. Your response was saved on this device and will sync automatically once your connection returns."
                        }
                    }
                }
            }.onFailure { e ->
                Log.e(TAG, "Failed to record dose for scheduleId=${alertData.scheduleId}", e)
                errorMessage = "Couldn't save your dose response. Please try again."
            }
        }
    }
    fun snoozeReminder() {
        if (isSaving) return

        errorMessage = null
        offlineNotice = null

        val appContext = context.applicationContext
        val scheduler = AlarmScheduler(appContext)
        if (!scheduler.canScheduleExactAlarms()) {
            Log.w(
                TAG,
                "Exact alarm permission revoked; cannot snooze scheduleId=${alertData.scheduleId}."
            )
            errorMessage =
                "Exact alarm permission is turned off. Enable Alarms & Reminders in settings to snooze, or tap Mark as Taken or Skip Dose."
            return
        }

        val snoozeKey = try {
            AlarmSnoozeHelper.buildSnoozeKey(alertData.scheduleId)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Cannot build snooze key for invalid scheduleId='${alertData.scheduleId}'.", e)
            errorMessage = "Couldn't snooze this reminder. Please mark it as taken or skipped."
            return
        }

        val snoozeTriggerMillis = AlarmSnoozeHelper.computeSnoozeTriggerMillis(
            nowMillis = System.currentTimeMillis()
        )
        val snoozeItem = AlarmItem(
            scheduleId = snoozeKey,
            medicationName = alertData.medicationName,
            dosageText = alertData.dosageText,
            triggerTimeMillis = snoozeTriggerMillis,
            originalScheduledTimeMillis = alertData.scheduledTimeMillis
        )

        val scheduled = scheduler.schedule(snoozeItem)
        if (!scheduled) {
            Log.w(
                TAG,
                "AlarmScheduler failed to schedule snooze for key=$snoozeKey " +
                        "(originalScheduleId=${alertData.scheduleId})."
            )
            errorMessage =
                "Couldn't schedule a 15-minute snooze. Check your Alarms & Reminders permission and try again."
            return
        }

        AlarmNotificationHelper.cancelReminderNotification(
            context = appContext,
            scheduleId = alertData.scheduleId
        )

        val storedKeys = AlarmStorage(appContext).getAll().map { it.scheduleId }
        val snoozeTimeLabel = formatScheduledTime(snoozeTriggerMillis)
        Log.i(
            TAG,
            "Snoozed reminder for 15 minutes: snoozeKey=$snoozeKey, " +
                    "originalScheduleId=${alertData.scheduleId}, triggerAt=$snoozeTriggerMillis ($snoozeTimeLabel), " +
                    "storedKeys=$storedKeys"
        )

        Toast.makeText(
            appContext,
            "Reminder snoozed for 15 minutes (until $snoozeTimeLabel).",
            Toast.LENGTH_LONG
        ).show()

        onDismiss()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "MEDICATION REMINDER",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = alertData.medicationName,
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = alertData.dosageText,
                        fontSize = 22.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Scheduled for $formattedTime",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.secondary,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (isSaving) {
                CircularProgressIndicator()
            } else if (offlineNotice != null) {
                Text(
                    text = offlineNotice!!,
                    color = MaterialTheme.colorScheme.secondary,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                ) {
                    Text(
                        text = "Return Home",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = { submitResponse(STATUS_PATIENT_REPORTED) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "Mark as Taken",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { snoozeReminder() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Text(
                        text = "Snooze 15 Min",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = { submitResponse(STATUS_SKIPPED) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary)
                ) {
                    Text(
                        text = "Skip Dose",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Text(
                        text = "Close for Now",
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            errorMessage?.let { msg ->
                Text(
                    text = msg,
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

internal fun buildDoseLogId(scheduleId: String, scheduledTimeMillis: Long): String {
    val safeScheduleId = scheduleId.replace("/", "_").ifBlank { "unknown_schedule" }
    return "${safeScheduleId}_${scheduledTimeMillis}"
}

internal fun formatScheduledTime(scheduledTimeMillis: Long): String {
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(Date(scheduledTimeMillis))
}

private fun isNetworkAvailable(context: Context): Boolean {
    return try {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    } catch (e: SecurityException) {
        Log.w(TAG, "Missing ACCESS_NETWORK_STATE permission; assuming offline.", e)
        false
    }
}