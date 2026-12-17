package com.caresync.app.ui.home

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.caresync.app.ui.patient.CaregiverRequestsButton
import com.caresync.app.data.model.Name
import com.caresync.app.services.AlarmItem
import com.caresync.app.services.AlarmScheduler
import com.caresync.app.services.AlarmSyncManager
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import com.caresync.app.data.local.CareSyncDatabase
import com.caresync.app.data.local.MedicationEntity
import com.caresync.app.data.local.ScheduleEntity
import com.caresync.app.data.local.SyncStatus

/**
 * TEMPORARY: stands in for the real Patient Home / Caregiver Dashboard.
 * When those screens are ready, replace the "home" line in CareSyncApp() (MainActivity.kt).
 *
 * @param onLinkCaregiver if not null, shows a "Link a Caregiver" button (patients only, CARE-31)
 */
@Composable
fun PlaceholderHome(
    name: Name = Name(),
    title: String,
    onSignOut: () -> Unit,
    onLinkCaregiver: (() -> Unit)? = null,
    onEnterCode: (() -> Unit)? = null, // caregivers only (CARE-32)
    onViewRequests: (() -> Unit)? = null // patients only (CARE-97)
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isPatient = onLinkCaregiver != null

    // Sprint 3 (CARE-82): automatically sync Firestore schedules to AlarmManager when a patient signs in.
    LaunchedEffect(isPatient) {
        if (isPatient) {
            AlarmSyncManager(context).syncForCurrentUser()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("(Placeholder: real screen coming soon)", fontSize = 18.sp)
        if (name.first == ""){
            Text("Hello")
        }
        else {
            Text("Hello ${name.first} ${name.last}") // example being used
        }
        // Sprint 2 permission guard (CARE-62)
        AlarmPermissionsBanner()
        // Patients only (CARE-31): opens the link code screen. Caregivers don't get this button.
        onLinkCaregiver?.let {
            Button(onClick = it, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Link a Caregiver", fontSize = 20.sp)
            }
        }

        // Patients only (CARE-97): see and answer caregiver requests. Shows a count when some are waiting.
        onViewRequests?.let { CaregiverRequestsButton(onClick = it) }

        // Caregivers only (CARE-32): opens the enter-code screen. Patients don't get this button.
        onEnterCode?.let {
            Button(onClick = it, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Enter Link Code", fontSize = 20.sp)
            }
        }

        // Sprint 3 (CARE-82): manual Firestore sync trigger for testing active sync, stale cancellation, and permission checks.
        if (isPatient) {
            Button(
                onClick = {
                    coroutineScope.launch {
                        val result = AlarmSyncManager(context).syncForCurrentUser()
                        val msg = if (result.skippedReason != null) {
                            "Sync skipped: ${result.skippedReason}"
                        } else {
                            "Synced: ${result.scheduledCount} scheduled, ${result.canceledCount} canceled"
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text("Sync Firestore Alarms", fontSize = 20.sp)
            }
        }

        // Sprint 3 (CARE-82): seeds a local Room recurring schedule (SYNCED so SyncWorker ignores it) and fires in 10s.
        Button(
            onClick = {
                coroutineScope.launch {
                    val patientId = FirebaseAuth.getInstance().currentUser?.uid ?: "local_test_patient"
                    val testMedId = "test_recurring_med_aspirin"
                    val testScheduleId = "test_recurring_sched_aspirin"

                    withContext(Dispatchers.IO) {
                        val db = CareSyncDatabase.getInstance(context)
                        db.medicationDao().upsert(
                            MedicationEntity(
                                medicationId = testMedId,
                                patientId = patientId,
                                name = "Low Dose Aspirin",
                                strength = "81 mg",
                                instructions = "Take one tablet by mouth",
                                quantityRemaining = 30.0,
                                quantityUnit = "tablet",
                                prescriber = "Dr. CareSync",
                                discardAfterMillis = null,
                                pillDescription = "Small round tablet",
                                status = "active",
                                discontinuedAtMillis = null,
                                syncStatus = SyncStatus.SYNCED
                            )
                        )
                        db.scheduleDao().upsert(
                            ScheduleEntity(
                                scheduleId = testScheduleId,
                                medicationId = testMedId,
                                patientId = patientId,
                                doseAmount = 1.0,
                                doseUnit = "tablet",
                                times = listOf("08:00", "20:00"),
                                daysOfWeek = emptyList(),
                                effectiveFromMillis = null,
                                effectiveUntilMillis = null,
                                syncStatus = SyncStatus.SYNCED
                            )
                        )
                    }

                    val scheduler = AlarmScheduler(context)
                    val scheduled = scheduler.schedule(
                        AlarmItem(
                            scheduleId = testScheduleId,
                            medicationName = "Low Dose Aspirin",
                            dosageText = "81 mg · Take one tablet by mouth",
                            triggerTimeMillis = System.currentTimeMillis() + 10_000L
                        )
                    )
                    val msg = if (scheduled) {
                        "Recurring test alarm set for 10 seconds!"
                    } else {
                        "Exact alarm permission missing in App Settings"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Test 10s Recurring Alarm", fontSize = 20.sp)
        }

        // Sprint 2 test trigger (CARE-56) — remove once real Patient/Caregiver screens replace PlaceholderHome
        Button(
            onClick = {
                val scheduler = AlarmScheduler(context)
                val scheduled = scheduler.schedule(
                    AlarmItem(
                        scheduleId = "test_aspirin_8am",
                        medicationName = "Low Dose Aspirin",
                        dosageText = "81 mg · Take one tablet by mouth",
                        triggerTimeMillis = System.currentTimeMillis() + 10_000L
                    )
                )
                val msg = if (scheduled) {
                    "Alarm set for 10 seconds!"
                } else {
                    "Exact alarm permission missing in App Settings"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Test 10s Alarm", fontSize = 20.sp)
        }
        // end of test button

        // Sprint 2 reboot test trigger (CARE-68): 2 minutes out so it survives a full device restart
        Button(
            onClick = {
                val scheduler = AlarmScheduler(context)
                val scheduled = scheduler.schedule(
                    AlarmItem(
                        scheduleId = "test_reboot_aspirin",
                        medicationName = "Low Dose Aspirin",
                        dosageText = "81 mg · Reboot persistence test dose",
                        triggerTimeMillis = System.currentTimeMillis() + 120_000L
                    )
                )
                val msg = if (scheduled) {
                    "Reboot test alarm set for 2 minutes!"
                } else {
                    "Exact alarm permission missing in App Settings"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Test 2m Reboot Alarm", fontSize = 20.sp)
        }
        // end of reboot test button

        Button(onClick = {
                // Sprint 3 (CARE-82): clear locally scheduled alarms before signing out.
                AlarmSyncManager(context).cancelAllLocalAlarms()
                onSignOut()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("Sign Out", fontSize = 20.sp)

        }
    }
}