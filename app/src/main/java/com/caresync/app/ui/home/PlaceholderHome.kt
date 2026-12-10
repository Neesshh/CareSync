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
import com.caresync.app.services.AlarmItem
import com.caresync.app.services.AlarmScheduler

/**
 * TEMPORARY: stands in for the real Patient Home / Caregiver Dashboard.
 * When those screens are ready, replace the "home" line in CareSyncApp() (MainActivity.kt).
 *
 * @param onLinkCaregiver if not null, shows a "Link a Caregiver" button (patients only, CARE-31)
 */
@Composable
fun PlaceholderHome(
    title: String,
    onSignOut: () -> Unit,
    onLinkCaregiver: (() -> Unit)? = null,
    onEnterCode: (() -> Unit)? = null // ← ADD (caregivers only, CARE-32)
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Text("(Placeholder: real screen coming soon)", fontSize = 18.sp)

        // Sprint 2 permission guard (CARE-62)
        AlarmPermissionsBanner()
        // Patients only (CARE-31): opens the link code screen. Caregivers don't get this button.
        onLinkCaregiver?.let {
            Button(onClick = it, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Link a Caregiver", fontSize = 20.sp)
            }
        }
        // Caregivers only (CARE-32): opens the enter-code screen. Patients don't get this button.
        onEnterCode?.let {
            Button(onClick = it, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Enter Link Code", fontSize = 20.sp)
            }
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

        Button(onClick = onSignOut, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text("Sign Out", fontSize = 20.sp)
        }
    }
}